#!/usr/bin/env python3
"""Verify official, pinned OpenCV Android bytes in the project cache before a build."""
import argparse
from datetime import datetime
import hashlib
import json
from pathlib import Path
import shutil
import struct
import urllib.request
import xml.etree.ElementTree as ET
import zipfile

ROOT=Path(__file__).resolve().parents[1]


def sha(path):
    with path.open('rb') as stream:return hashlib.file_digest(stream,'sha256').hexdigest()


def prepare(cache_only=False, *, allow_network=True):
    allow_network = allow_network and not cache_only
    lock={}
    for line in (ROOT/'tools/opencv.lock.properties').read_text(encoding='utf-8').splitlines():
        if line and not line.startswith('#'):key,value=line.split('=',1);lock[key]=value
    root=ROOT/'.local-tools/opencv';root.mkdir(parents=True,exist_ok=True)
    receipt=dict(checked=datetime.now().astimezone().isoformat(),version=lock['version'],license='Apache-2.0 (OpenCV; bundled third-party notices also apply)',files=[])
    for kind,suffix in [('pom','.pom'),('license','-LICENSE.txt'),('aar','.aar')]:
        path=root/('opencv-'+lock['version']+suffix);url=lock[kind+'.url']
        if not url.startswith(('https://repo.maven.apache.org/maven2/org/opencv/opencv/','https://raw.githubusercontent.com/opencv/opencv/')):raise ValueError('Unexpected OpenCV source')
        if not path.exists():
            pending=path.with_suffix(path.suffix+'.download')
            if pending.exists():raise ValueError('Incomplete download retained; inspect before retry: '+str(pending))
            if not allow_network:raise ValueError('Cache-only OpenCV artifact missing: '+path.name)
            with urllib.request.urlopen(url,timeout=60) as source,pending.open('xb') as target:
                shutil.copyfileobj(source,target,1024*1024)
            if sha(pending)!=lock[kind+'.sha256']:raise ValueError('OpenCV checksum mismatch; download retained, never used')
            pending.rename(path)
        actual=sha(path)
        if actual!=lock[kind+'.sha256']:raise ValueError('OpenCV cache checksum mismatch; refusing build')
        receipt['files'].append(dict(kind=kind,url=url,path=path.relative_to(ROOT).as_posix(),sha256=actual,bytes=path.stat().st_size))
        if kind=='pom':
            p=ET.parse(path);ns={'m':'http://maven.apache.org/POM/4.0.0'}
            if p.findtext('m:groupId',namespaces=ns)!='org.opencv' or p.findtext('m:artifactId',namespaces=ns)!='opencv' or p.findtext('m:version',namespaces=ns)!=lock['version'] or p.findtext('m:licenses/m:license/m:name',namespaces=ns)!='Apache-2.0':raise ValueError('OpenCV identity/license does not match review')
        if kind=='license' and b'Apache License' not in path.read_bytes():raise ValueError('Missing OpenCV license text')
    with zipfile.ZipFile(root/('opencv-'+lock['version']+'.aar')) as bundle:
        names=bundle.namelist()
        if 'classes.jar' not in names or not any(n.startswith('jni/arm64-v8a/') for n in names) or not any(n.startswith('jni/x86_64/') for n in names):raise ValueError('Required Android OpenCV ABIs missing')
        receipt['bundled_notice_paths']=[n for n in names if any(token in n.lower() for token in ('license','notice','copyright'))]
        native=[]
        for name in names:
            if not name.startswith(('jni/arm64-v8a/','jni/x86_64/')) or not name.endswith('.so'):continue
            data=bundle.read(name)
            if data[:5]!=b'\x7fELF\x02' or data[5]!=1:raise ValueError('Unexpected native ELF format')
            phoff=struct.unpack_from('<Q',data,32)[0];size,count=struct.unpack_from('<HH',data,54);loads=[]
            for i in range(count):
                at=phoff+i*size
                if struct.unpack_from('<I',data,at)[0]==1:
                    offset,virtual=struct.unpack_from('<QQ',data,at+8);alignment=struct.unpack_from('<Q',data,at+48)[0]
                    loads.append(alignment>=16384 and (offset-virtual)%16384==0)
            compatible=bool(loads) and all(loads)
            if not compatible:raise ValueError('Native OpenCV load segments do not support 16KiB pages')
            native.append(dict(path=name,load_segments=len(loads),elf_16k_alignment=compatible))
        receipt['native_elf_checks']=native
    if not cache_only:
        target=ROOT/'app/src/main/assets/licenses'/('OpenCV-'+lock['version']+'-LICENSE.txt');target.parent.mkdir(parents=True,exist_ok=True)
        if target.exists() and sha(target)!=lock['license.sha256']:raise ValueError('Committed OpenCV license changed')
        if not target.exists():shutil.copyfile(root/('opencv-'+lock['version']+'-LICENSE.txt'),target)
        notices=[]
        for item in json.loads((ROOT/'tools/opencv-notices.lock.json').read_text(encoding='utf-8')):
            name=item['file_name'];url=item['url']
            sdk_notice=item.get('kind')=='sdk-notice'
            approved_sdk=sdk_notice and url=='https://github.com/opencv/opencv/releases/download/4.14.0/opencv-4.14.0-android-sdk.zip' and item.get('archive_sha256')=='e8cfaf2e51f2e2127a6ede91718d1ef7587f8b6e62db922816e7c33a1f1116a7' and item.get('member','').startswith('OpenCV-android-sdk/sdk/etc/licenses/')
            if Path(name).name!=name or not (approved_sdk or not sdk_notice and url.startswith(('https://raw.githubusercontent.com/opencv/opencv/4.14.0/3rdparty/','https://raw.githubusercontent.com/llvm/llvm-project/llvmorg-18.1.8/libcxx/'))):raise ValueError('Unexpected bundled notice source')
            cached=root/'notices'/name;cached.parent.mkdir(exist_ok=True)
            asset=target.parent/'OpenCV-upstream'/name;asset.parent.mkdir(exist_ok=True)
            # A fresh checkout already carries reviewed notice bytes; avoid downloading an SDK for text files.
            if not cached.exists() and asset.exists() and sha(asset)==item['sha256']:shutil.copyfile(asset,cached)
            if not cached.exists():
                if sdk_notice:raise ValueError('Pinned SDK notice missing; restore reviewed repository asset')
                if not allow_network:raise ValueError('Cache-only OpenCV notice missing: '+name)
                data=urllib.request.urlopen(url,timeout=30).read()
                if hashlib.sha256(data).hexdigest()!=item['sha256']:raise ValueError('Bundled notice SHA mismatch')
                cached.write_bytes(data)
            if sha(cached)!=item['sha256']:raise ValueError('Bundled notice cache SHA mismatch')
            if asset.exists() and sha(asset)!=item['sha256']:raise ValueError('Bundled notice asset changed')
            if not asset.exists():shutil.copyfile(cached,asset)
            notices.append(dict(source=url,asset=asset.relative_to(ROOT).as_posix(),sha256=item['sha256']))
        receipt['upstream_notice_assets']=notices
    return receipt


if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__);parser.add_argument('--cache-only',action='store_true');parser.add_argument('--output')
    args=parser.parse_args();receipt=prepare(args.cache_only)
    if args.output:
        path=(ROOT/args.output).resolve()
        if not path.is_relative_to(ROOT/'evidence') or path.exists():raise ValueError('Output must be a new project evidence file')
        path.parent.mkdir(parents=True,exist_ok=True)
        with path.open('x',encoding='utf-8') as stream:json.dump(receipt,stream,indent=2)
    print(json.dumps(receipt,indent=2))
