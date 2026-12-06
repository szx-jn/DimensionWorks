from __future__ import annotations

import hashlib
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import package_mrpack
import pack_manifest


class ClientPackOverridesTest(unittest.TestCase):
    def test_pack_uses_repo_layout_instead_of_instance_customizations(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            repo = root / "repo"
            instance = root / "instance"
            official_title = "config/fancymenu/customization/title_screen_layout.txt"
            official_loading = "config/drippyloadingscreen/options.txt"
            official_blur = "config/ModernUI/client.toml"
            other_config = "config/example.cfg"
            extra_layout = "config/fancymenu/customization/local_layout.txt"
            files = {
                repo: {
                    "mods.json": '{"minecraft":{"version":"1.21.1","loader":"neoforge"},"mods":[]}',
                    "shaderpacks.json": '{"shaderpacks":[]}',
                    official_title: "official title",
                    official_loading: "official loading",
                    official_blur: "official blur",
                    other_config: "repo default",
                },
                instance: {
                    official_title: "stale title",
                    official_loading: "stale loading",
                    official_blur: "local blur",
                    other_config: "instance override",
                    extra_layout: "local custom layout",
                },
            }
            for base, contents in files.items():
                for relative, text in contents.items():
                    path = base / relative
                    path.parent.mkdir(parents=True, exist_ok=True)
                    path.write_text(text, encoding="utf-8")

            output = root / "pack.mrpack"
            manifest_output = root / "pack.tsv"
            with (
                patch.object(package_mrpack, "ROOT", repo),
                patch.object(package_mrpack, "MANIFEST", repo / "mods.json"),
                patch.object(package_mrpack, "SHADER_MANIFEST", repo / "shaderpacks.json"),
            ):
                package_mrpack.build_pack("0.4.1", output, root, instance, manifest_output)

            manifest = pack_manifest.parse_manifest(manifest_output.read_bytes(), expected_kind="client")
            digests = {entry.path: entry.value for entry in manifest.entries}
            with zipfile.ZipFile(output) as pack:
                for relative in (official_title, official_loading, official_blur):
                    expected = files[repo][relative].encode()
                    self.assertEqual(pack.read(f"overrides/{relative}"), expected)
                    self.assertEqual(digests[relative], hashlib.sha256(expected).hexdigest())
                self.assertEqual(pack.read(f"overrides/{other_config}"), b"instance override")
                self.assertNotIn(f"overrides/{extra_layout}", pack.namelist())
                self.assertNotIn(extra_layout, digests)
