import hashlib
import io
import unittest
import zipfile
from unittest.mock import patch

import update


class Releases(unittest.TestCase):
    def test_only_published_beta(self):
        releases = [
            dict(tag_name=name, published_at=date, draft=draft, prerelease=True)
            for date, (name, draft) in enumerate(
                [
                    ("v2027.1-1.0-beta", False),
                    ("v2027.1-1.1-beta", False),
                    ("v2027.1-1.2-beta", True),
                    ("v2028.0.0-beta-1", False),
                    ("v2027.1.1-rc-1", False),
                ]
            )
        ]
        with patch.object(update, "api", return_value=releases):
            self.assertEqual(update.beta("wpilib", 2027), releases[1])

    def test_pairing_and_integrity(self):
        archive = io.BytesIO()
        version = update.pins["WPILIB_VERSION"]
        with zipfile.ZipFile(archive, "w") as vsix:
            vsix.writestr("extension/resources/gradle/version.txt", version)
        data = archive.getvalue()
        digest = hashlib.sha256(data).hexdigest()
        tag = "v" + update.pins["VSIX_VERSION"]
        extension = {
            "tag_name": tag,
            "assets": [
                {
                    "name": f"vscode-wpilib-{tag[1:]}.vsix",
                    "digest": "sha256:" + digest,
                }
            ],
        }
        scope = update.pins["SCOPE_VERSION"]
        viewer = {
            "tag_name": scope,
            "assets": [
                {
                    "name": f"advantagescope-lite-{scope}.ipk",
                    "digest": "sha256:" + update.pins["SCOPE_SHA256"],
                }
            ],
        }
        for release, binary, expected in [
            ("v" + version, data + b"changed", "checksum mismatch"),
            ("v2027.9.9-beta", data, "requires GradleRIO"),
            ("v" + version, data, "changed without a new version"),
        ]:
            with (
                self.subTest(expected),
                patch.object(
                    update,
                    "beta",
                    side_effect=[{"tag_name": release}, extension, viewer],
                ),
                patch.object(update, "api", return_value={"sha": "a" * 40}),
                patch.object(
                    update.urllib.request, "urlopen", return_value=io.BytesIO(binary)
                ),
                patch.object(update, "lock") as lock,
            ):
                with self.assertRaisesRegex(ValueError, expected):
                    update.update()
                lock.write_text.assert_not_called()


if __name__ == "__main__":
    unittest.main()
