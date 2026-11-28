#!/usr/bin/env python3
"""Offline import of reviewed external JPEG references, never CameraX evidence.

Header validation is not image decoding or detector evaluation. No network access,
training approval, human annotation approval, or physical validation is provided.
"""
import argparse
from datetime import datetime, timezone
import hashlib
import html
import json
from pathlib import Path
import re
import stat
import struct
from urllib.parse import urlparse
import uuid

ROOT = Path(__file__).resolve().parents[1]
MAX_IMAGE = 25 * 1024 * 1024
LICENSES = {
    'CC-BY-SA-4.0': ('CC BY-SA 4.0', 'https://creativecommons.org/licenses/by-sa/4.0/'),
    'CC-BY-2.5': ('CC BY 2.5', 'https://creativecommons.org/licenses/by/2.5/'),
    'CC-BY-2.0': ('CC BY 2.0', 'https://creativecommons.org/licenses/by/2.0/'),
}
FLICKR_FIELDS = set('id title page_url author license_id license_url download_url sha256 '
                    'bytes width height visual_review publisher photo_id rendition'.split())
SOURCE_FIELDS = set('id title page_url page_revision_id author license_id license_url '
                    'download_url published_sha1 sha256 bytes width height visual_review'.split())
MANIFEST_FIELDS = set('schema kind reference_id imported_at_utc source_kind source '
    'source_evidence_sha256 image_file image_sha256 image_bytes width height '
    'coordinate_space pixel_transform annotation_status training_permitted '
    'physical_validation_proof attribution_sha256'.split())


def require(ok, message):
    if not ok:
        raise ValueError(message)


def unique_object(pairs):
    result = {}
    for key, value in pairs:
        require(key not in result, 'Duplicate JSON key')
        result[key] = value
    return result


def decode(data):
    def reject(value):
        raise ValueError('Non-finite JSON number: '+value)
    return json.loads(data, object_pairs_hook=unique_object, parse_constant=reject)


def fields(value, expected):
    require(type(value) is dict and set(value) == set(expected), 'Unknown or missing fields')


def project_path(value):
    path = Path(value).absolute()
    require(path.resolve().is_relative_to(ROOT), 'Path must stay inside this project')
    # Python 3.11 has st_file_attributes; Path.is_junction requires 3.12+.
    for p in (path, *path.parents):
        try:
            info = p.lstat()
        except FileNotFoundError:
            continue
        require(not stat.S_ISLNK(info.st_mode)
                and not (getattr(info,'st_file_attributes',0)
                         & getattr(stat,'FILE_ATTRIBUTE_REPARSE_POINT',0x400)),
                'Linked paths are not accepted')
    return path


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def read(path, limit):
    path = project_path(path)
    require(path.is_file() and path.stat().st_size <= limit, 'File missing or too large')
    return path.read_bytes()


def positive_int(value):
    return type(value) is int and value > 0


def digest(value, size):
    return type(value) is str and re.fullmatch('[0-9a-f]{'+str(size)+'}', value) is not None


def source_url(value, host, prefix):
    require(type(value) is str, 'Invalid source URL')
    u = urlparse(value)
    require(u.scheme == 'https' and u.hostname == host and u.netloc == host
            and u.path.startswith(prefix) and not u.query and not u.fragment,
            'Untrusted source URL')


def validate_flickr_source(source, evidence):
    fields(source, FLICKR_FIELDS)
    require(type(source['id']) is str and re.fullmatch('[a-z0-9-]{1,80}',source['id']), 'Invalid source ID')
    require(source['publisher'] == 'flickr-oembed' and source['rendition'] == 'provider-published-jpeg',
            'Unsupported publisher/rendition')
    require(type(source['photo_id']) is str and re.fullmatch('[0-9]{1,30}',source['photo_id']), 'Invalid photo identity')
    for key in ('author','title'):
        require(type(source[key]) is str and 0 < len(source[key]) <= 200
                and not any(c in source[key] for c in '\r\n<>[]'), 'Invalid attribution text')
    require(source['license_id'] == 'CC-BY-2.0'
            and source['license_url'] == LICENSES['CC-BY-2.0'][1], 'Unsupported Flickr license')
    source_url(source['page_url'],'www.flickr.com','/photos/')
    require(re.fullmatch(r'/photos/[A-Za-z0-9_@-]+/'+source['photo_id']+'/',urlparse(source['page_url']).path),
            'Photo page identity mismatch')
    source_url(source['download_url'],'live.staticflickr.com','/')
    require(re.fullmatch(r'/[0-9]+/'+source['photo_id']+r'_[0-9a-f]+_[a-z]\.jpg',urlparse(source['download_url']).path),
            'CDN photo identity mismatch')
    require(digest(source['sha256'],64) and all(positive_int(source[k]) for k in ('bytes','width','height'))
            and source['bytes'] <= MAX_IMAGE and source['width']*source['height'] <= 64_000_000,
            'Invalid image bounds/hash')
    require(source['visual_review'] == 'AGENT_PERSON_FREE_OBSERVED', 'Missing agent visual review')
    require(evidence['type'] == 'photo' and evidence['version'] == '1.0'
            and evidence['provider_name'] == 'Flickr' and evidence['provider_url'] == 'https://www.flickr.com/',
            'Untrusted provider evidence')
    require(all(evidence[a] == source[b] for a,b in [('title','title'),('author_name','author'),
                ('web_page','page_url'),('url','download_url'),('width','width'),('height','height'),
                ('license_url','license_url')]) and evidence['license'] == 'CC BY 2.0',
            'Flickr source/license/credit mismatch')


def validate_source(source, evidence, version=1):
    if version == 2:
        return validate_flickr_source(source,evidence)
    fields(source, SOURCE_FIELDS)
    require(type(source['id']) is str and re.fullmatch('[a-z0-9-]{1,80}', source['id']), 'Invalid source ID')
    require(type(source['title']) is str and source['title'].startswith('File:'), 'Invalid source title')
    require(positive_int(source['page_revision_id']), 'Invalid page revision')
    author = source['author']
    require(type(author) is str and 0 < len(author) <= 200
            and not any(c in author for c in '\r\n<>[]'), 'Invalid author credit')
    require(source['license_id'] in ('CC-BY-SA-4.0','CC-BY-2.5'), 'Unsupported reference license')
    name, license_url = LICENSES[source['license_id']]
    require(source['license_url'] == license_url, 'License URL mismatch')
    source_url(source['page_url'], 'commons.wikimedia.org', '/wiki/File:')
    source_url(source['download_url'], 'upload.wikimedia.org', '/wikipedia/commons/')
    require(digest(source['sha256'], 64) and digest(source['published_sha1'], 40), 'Invalid source hashes')
    require(all(positive_int(source[k]) for k in ('bytes', 'width', 'height'))
            and source['bytes'] <= MAX_IMAGE and source['width']*source['height'] <= 64_000_000,
            'Invalid image bounds')
    require(source['visual_review'] == 'AGENT_PERSON_FREE_OBSERVED',
            'Missing agent visual review; never assert human validation')
    pages = evidence.get('query', {}).get('pages', [])
    pages = [p for p in pages if p.get('title') == source['title']]
    require(len(pages) == 1, 'Source evidence page missing or duplicated')
    page = pages[0]
    require(page['revisions'][0]['revid'] == source['page_revision_id'], 'Source revision mismatch')
    info = page['imageinfo'][0]
    require(info['url'].split('?')[0] == source['download_url']
            and info['descriptionurl'] == source['page_url'], 'Source URLs do not match evidence')
    require(all(info[a] == source[b] for a,b in
                [('sha1','published_sha1'),('size','bytes'),('width','width'),('height','height')]),
            'Source image metadata mismatch')
    meta = info['extmetadata']
    credit = html.unescape(re.sub('<[^>]*>', '', meta['Artist']['value']))
    require(credit == author and meta['LicenseShortName']['value'] == name
            and meta['LicenseUrl']['value'].rstrip('/')+'/' == license_url,
            'License/author credit does not match source evidence')
    require('Own work' in meta['Credit']['value'] and meta['Restrictions']['value'] == '',
            'Unsupported source rights claim')


def jpeg_dimensions(data):
    """Check bounded JPEG markers and stored raster size; do not decode pixels."""
    require(len(data) <= MAX_IMAGE and data[:2] == b'\xff\xd8'
            and data[-2:] == b'\xff\xd9', 'Invalid or incomplete JPEG')
    offset = 2
    dimensions = None
    while offset+4 <= len(data):
        require(data[offset] == 0xff, 'Invalid JPEG marker')
        while offset < len(data) and data[offset] == 0xff:
            offset += 1
        require(offset+3 <= len(data), 'Truncated JPEG marker')
        marker = data[offset]
        offset += 1
        length = struct.unpack('>H', data[offset:offset+2])[0]
        require(length >= 2 and offset+length <= len(data), 'Truncated JPEG segment')
        payload = data[offset+2:offset+length]
        offset += length
        if marker in (0xc0, 0xc2):
            require(dimensions is None and len(payload) >= 6 and payload[0] == 8,
                    'Invalid JPEG frame')
            height,width = struct.unpack('>HH', payload[1:5])
            channels = payload[5]
            require(channels in (1,3) and len(payload) == 6+3*channels
                    and 0 < width <= 32768 and 0 < height <= 32768
                    and width*height <= 64_000_000, 'Unsupported JPEG dimensions/components')
            dimensions = (width,height)
        elif marker == 0xda:
            require(dimensions is not None and len(payload) >= 6, 'Missing JPEG frame/scan')
            return dimensions
        else:
            require(marker in (0xc4,0xdb,0xdd,0xfe,*range(0xe0,0xf0)),
                    'Unsupported JPEG marker')
    raise ValueError('Missing JPEG scan')


def attribution(source):
    if source.get('publisher') == 'flickr-oembed':
        return ('# External board reference\n\n'+source['title']+'\n\nPhotograph: '+source['author']+
                '.\n\nSource: '+source['page_url']+'\n\nLicense: '+source['license_id']+
                ' ('+source['license_url']+').\n\nChanges: none to the downloaded provider-published rendition. '
                'This is not a camera-original file. No endorsement implied.\n'
                'Attribution and applicable license conditions remain required for further adaptations.\n').encode('utf-8')
    return ('# External board reference\n\n'+source['title']+'\n\n'
            'Photograph: '+source['author']+'.\n\nSource: '+source['page_url']+
            '\n\nDescription revision: '+str(source['page_revision_id'])+
            '\n\nLicense: '+source['license_id']+' ('+source['license_url']+').\n\n'
            'Changes: none; original JPEG bytes retained. No endorsement implied.\n'
            'Any later adaptations require their own change notice and applicable license.\n').encode('utf-8')


def load_catalog(path):
    path = project_path(path)
    catalog = decode(read(path, 1_000_000))
    fields(catalog, 'schema kind source_evidence_file source_evidence_sha256 sources'.split())
    require(type(catalog['schema']) is int and catalog['schema'] in (1,2)
            and catalog['kind'] == 'board-reference-catalog', 'Unsupported catalog schema')
    require(catalog['source_evidence_file'] == 'source-evidence.json', 'Unsafe evidence path')
    evidence_bytes = read(path.parent/'source-evidence.json', 1_000_000)
    require(hashlib.sha256(evidence_bytes).hexdigest() == catalog['source_evidence_sha256'],
            'Source evidence integrity mismatch')
    evidence = decode(evidence_bytes)
    require(type(catalog['sources']) is list and catalog['sources'], 'Empty reference catalog')
    sources = {}
    for source in catalog['sources']:
        validate_source(source, evidence,catalog['schema'])
        require(source['id'] not in sources, 'Duplicate reference source')
        sources[source['id']] = source
    return sources, evidence_bytes


def check_image(data, source):
    require(len(data) == source['bytes'], 'Image byte count mismatch')
    require(hashlib.sha256(data).hexdigest() == source['sha256'], 'Image SHA256 mismatch')
    if 'published_sha1' in source:
        require(hashlib.sha1(data).hexdigest() == source['published_sha1'], 'Published image SHA1 mismatch')
    require(jpeg_dimensions(data) == (source['width'],source['height']), 'JPEG dimensions mismatch')


def validate_reference(directory):
    directory = project_path(directory)
    require(directory.is_dir(), 'Reference directory missing')
    entries = list(directory.iterdir())
    require({p.name for p in entries} == {'manifest.json','original.jpg','source-evidence.json','ATTRIBUTION.md'},
            'Reference must contain exactly four files')
    require(all(project_path(p).is_file() for p in entries), 'Reference files must be regular')
    m = decode(read(directory/'manifest.json',64_000))
    fields(m, MANIFEST_FIELDS)
    require(type(m['schema']) is int and m['schema'] in (1,2)
            and m['kind'] == 'external-board-reference', 'Unsupported reference schema')
    require(type(m['reference_id']) is str and str(uuid.UUID(m['reference_id'])) == m['reference_id'],
            'Invalid reference ID')
    when = datetime.fromisoformat(m['imported_at_utc'])
    require(when.utcoffset() == timezone.utc.utcoffset(when), 'Import time must be UTC')
    require(m['source_kind'] == 'external-reference-photo'
            and m['coordinate_space'] == 'jpeg-storage-edge-unrotated'
            and m['pixel_transform'] == ('none-original-jpeg' if m['schema']==1 else 'none-published-rendition-jpeg'),
            'Cannot impersonate camera evidence')
    require(m['annotation_status'] == 'UNLABELLED' and m['training_permitted'] is False
            and m['physical_validation_proof'] is False, 'Reference cannot authorize training/validation')
    require(m['image_file'] == 'original.jpg', 'Unsafe image path')
    evidence_bytes = read(directory/'source-evidence.json',1_000_000)
    require(hashlib.sha256(evidence_bytes).hexdigest() == m['source_evidence_sha256'],
            'Source evidence integrity mismatch')
    source = m['source']
    validate_source(source,decode(evidence_bytes),m['schema'])
    require(all(type(m[k]) is int and m[k] == source[k] for k in ('width','height'))
            and type(m['image_bytes']) is int and m['image_bytes'] == source['bytes']
            and m['image_sha256'] == source['sha256'], 'Manifest image metadata mismatch')
    check_image(read(directory/'original.jpg',MAX_IMAGE),source)
    credit = read(directory/'ATTRIBUTION.md',16_000)
    require(credit == attribution(source) and hashlib.sha256(credit).hexdigest() == m['attribution_sha256'],
            'Attribution integrity mismatch')
    return dict(reference_id=m['reference_id'], source_id=source['id'],
        source_kind=m['source_kind'], image_sha256=m['image_sha256'], header_integrity='PASS',
        image_decode_verified=False, training_permitted=False, physical_validation_proof=False)


def import_reference(catalog_path, source_id, image, output):
    output = project_path(output)
    require(not output.exists(), 'Output already exists')
    sources,evidence = load_catalog(catalog_path)
    require(source_id in sources, 'Unknown reference source')
    source = sources[source_id]
    data = read(image,MAX_IMAGE)
    check_image(data,source)
    credit = attribution(source)
    version=2 if source.get('publisher') == 'flickr-oembed' else 1
    manifest = dict(schema=version,kind='external-board-reference',reference_id=str(uuid.uuid4()),
        imported_at_utc=datetime.now(timezone.utc).isoformat(),source_kind='external-reference-photo',
        source=source,source_evidence_sha256=hashlib.sha256(evidence).hexdigest(),image_file='original.jpg',
        image_sha256=source['sha256'],image_bytes=len(data),width=source['width'],height=source['height'],
        coordinate_space='jpeg-storage-edge-unrotated',
        pixel_transform='none-original-jpeg' if version==1 else 'none-published-rendition-jpeg',
        annotation_status='UNLABELLED',training_permitted=False,physical_validation_proof=False,
        attribution_sha256=hashlib.sha256(credit).hexdigest())
    output.mkdir(parents=True,exist_ok=False)
    # No existing directory is reused or deleted. Manifest is the last publication marker.
    for name,payload in [('original.jpg',data),('source-evidence.json',evidence),('ATTRIBUTION.md',credit),
                         ('manifest.json',(json.dumps(manifest,indent=2,ensure_ascii=False)+'\n').encode('utf-8'))]:
        with (output/name).open('xb') as stream:
            stream.write(payload)
    return dict(directory=str(output),**validate_reference(output))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest='operation',required=True)
    imp = commands.add_parser('import')
    for name in ('catalog','source-id','image','output'):
        imp.add_argument('--'+name,required=True)
    commands.add_parser('validate').add_argument('--input',required=True)
    args = parser.parse_args()
    try:
        report = (import_reference(args.catalog,args.source_id,args.image,args.output)
                  if args.operation == 'import' else validate_reference(args.input))
        print(json.dumps(report,indent=2,ensure_ascii=False))
        return 0
    except (ValueError,KeyError,TypeError,AttributeError,OSError) as error:
        print(json.dumps(dict(result='FAIL',error=str(error),training_permitted=False,
                              physical_validation_proof=False),indent=2))
        return 1


if __name__ == '__main__':
    raise SystemExit(main())
