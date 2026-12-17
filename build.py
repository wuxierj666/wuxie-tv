#!/usr/bin/env python3
"""Small standalone release builder. Uses official SDK platforms and D8, no Gradle daemon."""
import hashlib, io, os, secrets, shutil, struct, subprocess, sys, urllib.request, zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent
os.chdir(ROOT)
TOOLS = Path('.tools')
OUT = Path('build')
MAIN = Path('app/src/main')
for p in [TOOLS, OUT, OUT/'classes', OUT/'check', OUT/'dex', OUT/'generated']:
    p.mkdir(parents=True, exist_ok=True)

def run(*cmd):
    subprocess.run([str(v) for v in cmd], check=True)

def tools():
    sdk=os.environ.get('ANDROID_SDK_ROOT',os.environ.get('ANDROID_HOME',''))
    for version, name, sha in [(37,'platform-37.0_r02','ed8ebf7f8822a4de5686d427f237d2fa30ff7410'),
                               (33,'platform-33-ext3_r03','394bc86d8d3452aa4d419b67743025a6fb2cd9d0'),
                               (14,'android-14_r04','d4f1d8fbca25225b5f0e7a0adf0d39c3d6e60b3c')]:
        dest=TOOLS/('android-%d.jar'%version)
        if dest.exists(): continue
        local=Path(sdk)/'platforms'/('android-%d'%version)/'android.jar'
        if sdk and local.is_file(): shutil.copyfile(local,dest); continue
        print('Downloading Android platform', version, flush=True)
        with urllib.request.urlopen('https://dl.google.com/android/repository/'+name+'.zip',timeout=120) as response: data=response.read()
        if hashlib.sha1(data).hexdigest()!=sha: raise RuntimeError('Unexpected SDK checksum')
        with zipfile.ZipFile(io.BytesIO(data)) as archive:
            dest.write_bytes(archive.read(next(n for n in archive.namelist() if n.endswith('/android.jar'))))
    r8=TOOLS/'r8.jar'
    if not r8.is_file():
        with urllib.request.urlopen('https://dl.google.com/dl/android/maven2/com/android/tools/r8/8.3.37/r8-8.3.37.jar',timeout=120) as response: data=response.read()
        if hashlib.sha256(data).hexdigest()!='59753e70a74f918389cc87f1b7d66b5c0862932559167425708ded159e3de439':
            raise RuntimeError('Unexpected D8 checksum')
        r8.write_bytes(data)

def compiler():
    return ['javac'] if shutil.which('javac') else ['java','-XX:ActiveProcessorCount=4','-m','jdk.compiler/com.sun.tools.javac.Main']

def compile_app():
    tools()
    run('aapt2','compile','--dir',MAIN/'res','-o',OUT/'resources.zip')
    # The aapt2 bundled by Ubuntu arm64 reads Android 13 resource tables. Java compiles against SDK 37.
    run('aapt2','link','-I',TOOLS/'android-33.jar','-A',MAIN/'assets','-o',OUT/'base.apk','--manifest',MAIN/'AndroidManifest.xml','--java',OUT/'generated',OUT/'resources.zip')
    args=compiler()+['-source','8','-target','8','-Xlint:-options','-encoding','UTF-8']
    sources=sorted((MAIN/'java').rglob('*.java'))+sorted((OUT/'generated').rglob('R.java'))
    run(*args,'-cp',TOOLS/'android-37.jar','-d',OUT/'classes',*sources)
    run(*args,'-cp',os.pathsep.join(['.tools/android-14.jar','build/classes']),'-d',OUT/'check',*(s for s in sources if s.name!='Platform.java'))
    with zipfile.ZipFile(OUT/'classes.jar','w') as jar:
        for cls in sorted((OUT/'classes').rglob('*.class')): jar.write(cls,cls.relative_to(OUT/'classes'))
    run('java','-XX:ActiveProcessorCount=4','-Xmx512m','-cp',TOOLS/'r8.jar','com.android.tools.r8.D8','--min-api',14,'--release','--lib',TOOLS/'android-37.jar','--output',OUT/'dex',OUT/'classes.jar')

def package():
    with zipfile.ZipFile(OUT/'base.apk') as base, zipfile.ZipFile(OUT/'unsigned.apk','w') as archive:
        for name in base.namelist()+['classes.dex']:
            data=(OUT/'dex'/name).read_bytes() if name=='classes.dex' else base.read(name)
            info=zipfile.ZipInfo(name)
            info.compress_type=zipfile.ZIP_DEFLATED if name in ('AndroidManifest.xml','classes.dex') else zipfile.ZIP_STORED
            if info.compress_type==zipfile.ZIP_STORED:
                shift=(-(archive.fp.tell()+30+len(name.encode('utf-8'))))%4
                if shift: info.extra=struct.pack('<HH',0xaaaa,shift)+b'\0'*shift
            archive.writestr(info,data)
    private=ROOT/'.signing'
    private.mkdir(mode=0o700,exist_ok=True)
    keystore=private/'wxllq.p12'; secret=private/'password'
    if not keystore.exists():
        if not secret.exists():
            with secret.open('x') as f: f.write(secrets.token_urlsafe(36)+'\n')
            secret.chmod(0o600)
        run('keytool','-genkeypair','-storetype','PKCS12','-keystore',keystore,'-alias','wxllq','-keyalg','RSA','-keysize','3072','-validity','10000','-storepass:file',secret,'-dname','CN=WuXie TV Browser, O=WXLLQ')
    apk=OUT/'WuXie-TV-1.0.7.apk'
    run('apksigner','sign','--ks',keystore,'--ks-key-alias','wxllq','--ks-pass','file:'+str(secret),'--min-sdk-version',14,'--v1-signing-enabled','true','--v2-signing-enabled','true','--v3-signing-enabled','true','--v4-signing-enabled','false','--out',apk,OUT/'unsigned.apk')
    run('apksigner','verify','--verbose','--min-sdk-version',14,'--max-sdk-version',37,apk)
    with zipfile.ZipFile(apk) as z, apk.open('rb') as f:
        assert z.testzip() is None and z.read('classes.dex')[:8]==b'dex\n035\0'
        assert z.getinfo('resources.arsc').compress_type==zipfile.ZIP_STORED
        for i in z.infolist():
            if i.compress_type==zipfile.ZIP_STORED:
                f.seek(i.header_offset+26); n,e=struct.unpack('<HH',f.read(4)); assert f.tell()+n+e == (f.tell()+n+e)//4*4
    print('Signed:',apk,apk.stat().st_size,'bytes',hashlib.sha256(apk.read_bytes()).hexdigest())

if __name__=='__main__':
    if '--package-only' not in sys.argv: compile_app()
    package()
