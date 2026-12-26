"""Stage the verified release and its feed together for the public branch."""
from pathlib import Path
import hashlib
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

root=Path(__file__).resolve().parent
tools=Path(sys.argv[1])
apk=Path(sys.argv[2])
app=ET.parse(root/'AndroidManifest.xml').getroot()
attr='{http://schemas.android.com/apk/res/android}'
code=int(app.attrib[attr+'versionCode'])
name=app.attrib[attr+'versionName']
pkg='com.dongwon.sleeptimeline'
cert='2407b969c0119a6a43f1d1fc95b37f7cdc9529ddff9de71a8a13f74e3d4b3dc7'
info=subprocess.check_output([tools/'apksigner','verify','--print-certs',apk],text=True)
if re.findall(r'certificate SHA-256 digest: ([a-f0-9]+)',info)!=[cert]:
    sys.exit('기존 dayreport와 서명이 달라 업데이트 파일을 만들지 않았습니다.')
badging=subprocess.check_output([tools/'aapt','dump','badging',apk],text=True)
if not re.fullmatch(r'[0-9]+[.][0-9]+[.][0-9]+',name) or not badging.startswith(
    f"package: name='{pkg}' versionCode='{code}' versionName='{name}'"):
    sys.exit('APK 패키지명과 버전이 일치하지 않습니다.')
binary=apk.read_bytes()
if not 0<len(binary)<=32*1024*1024:
    sys.exit('APK 크기를 확인해 주세요.')
digest=hashlib.sha256(binary).hexdigest()
out=root/'updates'
out.mkdir(exist_ok=True)
feed=out/'latest.properties'
if feed.exists():
    current=dict(line.split('=',1) for line in feed.read_text().splitlines() if '=' in line)
    if int(current['versionCode'])>code:
        sys.exit('현재 배포 버전보다 이전 버전입니다.')
    if int(current['versionCode'])==code and current['sha256']!=digest:
        sys.exit('같은 버전의 배포 파일을 바꾸려면 먼저 버전을 올려 주세요.')
(out/f'dayreport-{code}.apk').write_bytes(binary)
feed.write_text(f'versionCode={code}\nversionName={name}\nbytes={len(binary)}\nsha256={digest}\n',encoding='ascii')
print('업데이트 파일 준비 완료',name,code)
