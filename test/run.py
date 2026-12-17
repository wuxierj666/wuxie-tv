#!/usr/bin/env python3
"""Run Android interaction tests in an isolated JVM, with real view layouts and a shadow WebView."""
import sys, os, subprocess, urllib.request, hashlib, zipfile, shutil
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parent.parent))
from build import compiler,run,ROOT,TOOLS,OUT

deps=TOOLS/'test-deps'
if not (deps/'robolectric-4.18.1.jar').exists():
    mvn = shutil.which('mvn') or TOOLS/'apache-maven-3.9.9/bin/mvn'
    run(mvn,'-B','-ntp','-Dmaven.repo.local='+str(ROOT/TOOLS/'m2'),'-f','test/pom.xml','org.apache.maven.plugins:maven-dependency-plugin:3.8.1:copy-dependencies','-DoutputDirectory='+str(ROOT/deps))
for path in deps.glob('*.aar'):
    if not path.with_suffix('.jar').is_file(): path.with_suffix('.jar').write_bytes(zipfile.ZipFile(path).read('classes.jar'))
for version in ['17-robolectric-16653203','7.1.0_r7-robolectric-r1']:
    name='android-all-'+version+'.jar'
    if (TOOLS/name).exists():continue
    url='https://repo.maven.apache.org/maven2/org/robolectric/android-all/'+version+'/'+name
    data=urllib.request.urlopen(url,timeout=120).read()
    if urllib.request.urlopen(url+'.sha1',timeout=15).read().decode().split()[0]!=hashlib.sha1(data).hexdigest():raise RuntimeError('Framework checksum mismatch')
    (TOOLS/name).write_bytes(data)
if '--recompile' in sys.argv:
    run(*compiler(),'-source','8','-target','8','-encoding','UTF-8','-Xlint:-options','-cp',TOOLS/'android-37.jar','-d',OUT/'classes',*sorted(Path('app/src/main/java').rglob('*.java')),*sorted((OUT/'generated').rglob('R.java')))
(OUT/'tests/com/android/tools').mkdir(parents=True,exist_ok=True)
(OUT/'tests/com/android/tools/test_config.properties').write_text('android_merged_manifest='+str(ROOT/'app/src/main/AndroidManifest.xml')+'\nandroid_resource_apk='+str(ROOT/'build/base.apk')+'\nandroid_custom_package=cn.wxllq.tv\n')
cp=os.pathsep.join(['build/classes','.tools/android-all-17-robolectric-16653203.jar']+[str(p) for p in sorted(deps.glob('*.jar'))])
run(*compiler(),'-proc:none','-encoding','UTF-8','-cp',cp,'-d',OUT/'tests',*sorted(Path('test').glob('*.java')))
tests=['cn.wxllq.tv.'+t.stem for t in sorted(Path('test').glob('*Test.java'))]
run('java','-XX:ActiveProcessorCount=4','-Xmx1024m','-Drobolectric.offline=true','-Drobolectric.usePreinstrumentedJars=false','-Drobolectric.dependency.dir='+str(ROOT/TOOLS),'-Drobolectric.graphicsMode=NATIVE','-cp','build/tests'+os.pathsep+cp,'org.junit.runner.JUnitCore',*tests)
