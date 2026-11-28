"""Patch the generated Capacitor Android project: native BLE plugin, permissions,
version name, and signing with the repo's own app key (so updates install over each other)."""
import re, pathlib, shutil

root = pathlib.Path(__file__).resolve().parent.parent
app = root / 'android' / 'app'
pkg = app / 'src' / 'main' / 'java' / 'com' / 'arkus1972' / 'flow8control'
pkg.mkdir(parents=True, exist_ok=True)
for f in ('FlowBlePlugin.java', 'MainActivity.java', 'Recorder.java', 'UsbAudio.java'):
    shutil.copy(root / 'android-src' / f, pkg / f)

# app icon (adaptive + legacy) and splash screen, drawn from icon.svg
shutil.copytree(root / 'android-src' / 'res', app / 'src' / 'main' / 'res', dirs_exist_ok=True)

man = app / 'src' / 'main' / 'AndroidManifest.xml'
m = man.read_text()
perms = '''
    <uses-permission android:name="android.permission.BLUETOOTH" android:maxSdkVersion="30" />
    <uses-permission android:name="android.permission.BLUETOOTH_ADMIN" android:maxSdkVersion="30" />
    <uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" android:maxSdkVersion="30" />
    <uses-permission android:name="android.permission.BLUETOOTH_SCAN" android:usesPermissionFlags="neverForLocation" />
    <uses-permission android:name="android.permission.BLUETOOTH_CONNECT" />
    <uses-permission android:name="android.permission.VIBRATE" />
    <uses-permission android:name="android.permission.RECORD_AUDIO" />
    <uses-feature android:name="android.hardware.bluetooth_le" android:required="true" />
    <uses-feature android:name="android.software.midi" android:required="false" />
'''
if 'RECORD_AUDIO' not in m:
    m = m.replace('<application', perms + '\n    <application', 1)
# keep the screen on and lock nothing: a mixer remote is used on stage
man.write_text(m)

ver = re.search(r"APP_VERSION = '([^']*)'", (root / 'app.js').read_text()).group(1)
parts = [int(x) for x in ver.split('.')] + [0, 0]
code = parts[0] * 10000 + parts[1] * 100 + parts[2]
g = app / 'build.gradle'
t = g.read_text()
t = re.sub(r'versionCode \d+', f'versionCode {max(code, 1)}', t)
t = re.sub(r'versionName "[^"]*"', f'versionName "{ver}"', t)
if 'signingConfigs' not in t:
    t = t.replace('    buildTypes {', '''    signingConfigs {
        release {
            storeFile file("../../android-src/flow8-app.keystore")
            storePassword "flow8control"
            keyAlias "flow8"
            keyPassword "flow8control"
        }
    }
    buildTypes {''', 1)
    t = re.sub(r'(release \{\n\s*minifyEnabled false)', r'\1\n            signingConfig signingConfigs.release', t, count=1)
# native USB audio reader (android-src/cpp): pick the NDK and CMake the build machine already has
import os
sdk = os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT') or ''
def newest(sub):
    d = pathlib.Path(sdk) / sub
    vs = sorted((p.name for p in d.iterdir() if p.is_dir() and p.name[0].isdigit()), key=lambda v: [int(x) for x in re.findall(r'\d+', v)]) if d.is_dir() else []
    return vs[-1] if vs else None
ndk, cmk = newest('ndk'), newest('cmake')
print('ndk', ndk, 'cmake', cmk)
if 'externalNativeBuild' not in t:
    nb = '    externalNativeBuild {\n        cmake {\n            path file("../../android-src/cpp/CMakeLists.txt")\n' + (f'            version "{cmk}"\n' if cmk else '') + '        }\n    }\n'
    if ndk: nb += f'    ndkVersion "{ndk}"\n'
    t = t.replace('    buildTypes {', nb + '    buildTypes {', 1)
g.write_text(t)
print('patched', ver, code)
print(t[t.find('signingConfigs'):t.find('signingConfigs') + 600])
