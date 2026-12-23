"""Resolve published 2027 beta pairs. Never run code from downloaded assets."""

import hashlib
import io
import json
import os
import re
import urllib.request
import zipfile
from pathlib import Path

lock = Path("wasm/seasons/2027.env")
pins = dict(line.split("=", 1) for line in lock.read_text().splitlines())


def api(repo, path):
    req = urllib.request.Request(f"https://api.github.com/repos/{repo}/{path}")
    if token := os.environ.get("GH_TOKEN"):
        req.add_header("Authorization", f"Bearer {token}")
    with urllib.request.urlopen(req, timeout=45) as response:
        return json.load(response)


def beta(repo, year):
    releases = api(repo, "releases?per_page=50")
    return max(
        (
            r
            for r in releases
            if not r["draft"]
            and r["prerelease"]
            and re.fullmatch(rf"v{year}\.[0-9.-]+beta[0-9.-]*", r["tag_name"])
        ),
        key=lambda r: r["published_at"],
    )


def digest(release, name):
    (asset,) = [a for a in release["assets"] if a["name"] == name]
    if not re.fullmatch(r"sha256:[a-f0-9]{64}", asset["digest"]):
        raise ValueError(f"No published SHA-256 for {name}")
    return asset["digest"][7:]


def numbers(tag):
    return tuple(map(int, re.findall(r"\d+", tag)))


def update():
    repo = "wpilibsuite/allwpilib"
    tag = beta(repo, 2027)["tag_name"]
    commit = api(repo, f"commits/{tag}")["sha"]
    ext = beta("wpilibsuite/vscode-wpilib", 2027)
    version = ext["tag_name"][1:]
    file = f"vscode-wpilib-{version}.vsix"
    checksum = digest(ext, file)
    url = f"https://github.com/wpilibsuite/vscode-wpilib/releases/download/v{version}/{file}"
    with urllib.request.urlopen(url, timeout=90) as response:
        data = response.read()
    if hashlib.sha256(data).hexdigest() != checksum:
        raise ValueError("VSIX checksum mismatch")
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        rio = archive.read("extension/resources/gradle/version.txt").decode().strip()
    if tag != "v" + rio:
        raise ValueError(f"Extension requires GradleRIO {rio}, latest release is {tag}")
    scope = beta("Mechanical-Advantage/AdvantageScope", 27)
    viewer = scope["tag_name"]
    viewer_hash = digest(scope, f"advantagescope-lite-{viewer}.ipk")
    for name, key, value, checksum_key, sha in [
        ("WPILib", "ALLWPILIB_TAG", tag, "ALLWPILIB_COMMIT", commit),
        ("VSIX", "VSIX_VERSION", version, "VSIX_SHA256", checksum),
        ("AdvantageScope", "SCOPE_VERSION", viewer, "SCOPE_SHA256", viewer_hash),
    ]:
        if numbers(value) < numbers(pins[key]):
            raise ValueError(
                f"Refusing to downgrade {name} from {pins[key]} to {value}"
            )
        if pins[key] == value and pins[checksum_key] != sha:
            raise ValueError(f"{name} changed without a new version")
        pins[key], pins[checksum_key] = value, sha
        print(name, value)
    pins["WPILIB_VERSION"] = rio
    lock.write_text("".join(f"{k}={v}\n" for k, v in pins.items()))


if __name__ == "__main__":
    update()
