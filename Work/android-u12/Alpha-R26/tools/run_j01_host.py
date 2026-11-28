"""Build and execute the isolated Kotlin/SQLite J01 reconstruction with local tools.
This runner does not install dependencies or execute on Android.
"""
import hashlib, os, shutil, subprocess, sys, tempfile
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
JSON_JAR=ROOT/'.local-tools/j01-wsl/json-java/org-json.jar'
JSON_SHA256='978fcdec5345a37f07d310a1fe3966665c5f97df3c5e8602f5501a40cb77c692'

def main():
    if os.name!='posix' or not all(shutil.which(program) for program in ('kotlinc', 'java', 'jar')):
        print('BLOCKED: POSIX directory fsync and local Kotlin/JDK tools required',file=sys.stderr);return 2
    if not JSON_JAR.is_file() or hashlib.sha256(JSON_JAR.read_bytes()).hexdigest() != JSON_SHA256:
        print('BLOCKED: verified JSON-java reference JAR required for the product codec', file=sys.stderr);return 2
    with tempfile.TemporaryDirectory(prefix='neo-j01-') as d:
        jar=Path(d)/'j01.jar'
        runtime=Path(d)/JSON_JAR.name
        shutil.copyfile(JSON_JAR, runtime)
        if hashlib.sha256(runtime.read_bytes()).hexdigest() != JSON_SHA256:
            raise RuntimeError('Copied JSON reference differs')
        sources=[
            ROOT/'engine/src/main/kotlin/de/dartvision/neo/domain/DartsCore.kt',
            ROOT/'app/src/main/java/de/dartvision/neo/GameCodec.kt',
            ROOT/'tools/DurablePendingHost.kt',
            ROOT/'tools/RunDurablePendingHost.kt',
        ]
        compiler=subprocess.run(['kotlinc','-version'],timeout=15)
        if compiler.returncode:return compiler.returncode
        build=subprocess.run(['kotlinc',*[str(p) for p in sources],'-classpath',str(runtime),'-jvm-target','17','-include-runtime','-d',str(jar)],timeout=120)
        if build.returncode:return build.returncode
        manifest=Path(d)/'classpath.mf'
        manifest.write_text(f'Class-Path: {runtime.name}\n',encoding='ascii')
        packaging=subprocess.run(['jar','--update','--file',str(jar),'--manifest',str(manifest)],timeout=30)
        if packaging.returncode:return packaging.returncode
        print(f'J01 host JAR SHA-256: {hashlib.sha256(jar.read_bytes()).hexdigest()}', flush=True)
        env=dict(os.environ,J01_HOST_JAR=str(jar),PYTHONDONTWRITEBYTECODE='1')
        return subprocess.run([sys.executable,'-m','unittest','discover','-s','tools','-p','test_j01_pending_recovery.py','-v'],cwd=ROOT,env=env,timeout=120).returncode
if __name__=='__main__':raise SystemExit(main())
