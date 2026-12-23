"""Adapt the pinned AdvantageScope Lite package to the Coder app origin."""

import json
from pathlib import Path
import sys
from kitbot_parts import split

root = Path(sys.argv[1])
version = sys.argv[2].removeprefix("v")
index_page = root / "index.html"
index_page.write_text(
    index_page.read_text().replace(
        '<script type="module" src="bundles/main.js">',
        f'<script src="practice.js" data-version="{version}"></script>\n'
        '    <script type="module" src="bundles/main.js">',
    )
)
hub = root / "bundles/hub.js"
source = hub.read_text()
# The NT client runs in scope/www/hub.html. Keep both NT4 connections
# under the same authenticated prefix, including Coder path-based apps.
changes = {
    "`http://`+this.serverAddr+`:`+e.toString()": "new URL('../../api/nt-ready',location.href)",
    "parseInt(e.url.split(`:`)[2].split(`/`)[0])": "5810",
    "`ws://`+this.serverAddr+`:`+this.activeServerPort.toString()+`/nt/`+this.appName": "new URL('../../nt/AdvantageScopeLite',location.href).href.replace(/^http/,'ws')",
}
for old, new in changes.items():
    if source.count(old) != 1:
        sys.exit(f"Review AdvantageScope NT4 changes: {old}")
    source = source.replace(old, new)
hub.write_text(source)
page = root / "www/hub.html"
policy = page.read_text()
old_policy = "connect-src ws: http: file: blob:"
if policy.count(old_policy) != 2:
    sys.exit("Review AdvantageScope hub content security policy")
page.write_text(policy.replace(old_policy, "connect-src 'self' blob:"))
assets = root / "bundledAssets"
split(assets / "Robot_2026FRCKitBotV2")
for model in [
    "Field3d_2026FRCFieldV2/model.glb",
    "Field3d_2026FRCFieldV2/model_0.glb",
    "Robot_2026FRCKitBotV2/model.glb",
]:
    if not (assets / model).is_file():
        sys.exit(f"Missing practice model {model}")
index = {
    p.relative_to(assets).as_posix(): json.loads(p.read_text())
    if p.name == "config.json"
    else None
    for p in assets.rglob("*")
    if p.is_file()
}
(root / "assets.json").write_text(json.dumps(index))
