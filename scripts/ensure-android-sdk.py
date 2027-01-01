#!/usr/bin/env python3
"""Locate SDK 35 or download the exact Linux SDK packages from Google's official repository."""
import hashlib
import os
from pathlib import Path
import shutil
import stat
import tempfile
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
import zipfile

BASE = "https://dl.google.com/android/repository/"
def fetch(url, destination):
    with urllib.request.urlopen(url, timeout=90) as response:
        if urllib.parse.urlparse(response.geturl()).hostname != "dl.google.com":
            raise RuntimeError("Unexpected SDK download host")
        with open(destination, "wb") as file:
            shutil.copyfileobj(response, file)

def valid(root):
    return ((root / "platforms/android-35/android.jar").is_file() and
            all((root / "build-tools/35.0.0" / f).is_file()
                for f in ("aapt", "d8", "zipalign", "apksigner")))

candidates = [Path(os.environ[name]) for name in ("ANDROID_HOME", "ANDROID_SDK_ROOT") if os.environ.get(name)]
candidates.append(Path("/usr/local/lib/android/sdk"))
for root in candidates:
    if valid(root):
        print(root)
        break
else:
    root = Path(os.environ.get("RUNNER_TEMP", tempfile.gettempdir())) / "mysync-sdk35"
    root.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory() as work:
        work = Path(work)
        manifest = work / "repository.xml"
        fetch(BASE + "repository2-1.xml", manifest)
        xml = ET.parse(manifest).getroot()
        for element in xml.iter():
            element.tag = element.tag.rsplit("}", 1)[-1]
        for package in ("platforms;android-35", "build-tools;35.0.0"):
            remote = next(e for e in xml.findall(".//remotePackage") if e.get("path") == package)
            archives = remote.findall("./archives/archive")
            archive = next(a for a in archives if a.findtext("host-os") in (None, "linux"))
            complete = archive.find("complete")
            name = complete.findtext("url")
            if "/" in name or "\\" in name:
                raise RuntimeError("Invalid archive URL")
            expected = complete.find("checksum")
            algo = expected.get("type", "sha1")
            if algo not in ("sha1", "sha256", "sha512"):
                raise RuntimeError("Unknown checksum type")
            zipped = work / name
            fetch(BASE + name, zipped)
            h = hashlib.new(algo)
            with zipped.open("rb") as file:
                for chunk in iter(lambda: file.read(1048576), b""):
                    h.update(chunk)
            if h.hexdigest() != expected.text.strip() or zipped.stat().st_size != int(complete.findtext("size")):
                raise RuntimeError("SDK archive failed integrity check")
            dest = root.joinpath(*package.split(";"))
            dest.mkdir(parents=True, exist_ok=True)
            with zipfile.ZipFile(zipped) as z:
                for info in z.infolist():
                    parts = Path(info.filename).parts
                    if not parts or ".." in parts or parts[0] == "/" or stat.S_ISLNK(info.external_attr >> 16):
                        raise RuntimeError("Unsafe SDK archive entry")
                    if len(parts) == 1:
                        continue
                    target = dest.joinpath(*parts[1:])
                    if info.is_dir():
                        target.mkdir(parents=True, exist_ok=True)
                    else:
                        target.parent.mkdir(parents=True, exist_ok=True)
                        with z.open(info) as a, target.open("wb") as b:
                            shutil.copyfileobj(a, b)
                        target.chmod(0o755 if (info.external_attr >> 16) & 0o111 else 0o644)
            if package.startswith("build-tools"):
                for f in ("aapt", "d8", "zipalign", "apksigner"):
                    (dest / f).chmod(0o755)
    if not valid(root):
        raise RuntimeError("SDK installation is incomplete")
    print(root)
