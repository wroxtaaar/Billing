"""Prepare the Capacitor-generated Android project for in-app APK updates.

Run from the repo root after `npx cap add android`:
    python3 Android/patch_manifest.py android

- Adds the REQUEST_INSTALL_PACKAGES permission (needed to launch the installer).
- Verifies the FileProvider that Capacitor generates exposes the app cache dir,
  where AppUpdatePlugin stores the downloaded APK (adds it if missing).
"""
import re
import sys
from pathlib import Path

root = Path(sys.argv[1] if len(sys.argv) > 1 else "android")
manifest = root / "app/src/main/AndroidManifest.xml"
text = manifest.read_text()

perm = '<uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES" />'
if "REQUEST_INSTALL_PACKAGES" not in text:
    if "<application" not in text:
        raise SystemExit("AndroidManifest.xml has no <application> element")
    text = text.replace("<application", perm + "\n    <application", 1)
    manifest.write_text(text)
    print("Added REQUEST_INSTALL_PACKAGES permission")

if ".fileprovider" not in text or "@xml/file_paths" not in text:
    raise SystemExit("Expected Capacitor FileProvider (${applicationId}.fileprovider -> @xml/file_paths) in the manifest")

paths = root / "app/src/main/res/xml/file_paths.xml"
if not paths.exists():
    raise SystemExit("Expected res/xml/file_paths.xml was not generated")
ptext = paths.read_text()
if "<cache-path" not in ptext:
    ptext = re.sub(r"</paths>", '    <cache-path name="app_updates" path="." />\n</paths>', ptext, count=1)
    paths.write_text(ptext)
    print("Added cache-path to file_paths.xml")
print("Manifest ready for in-app updates")
