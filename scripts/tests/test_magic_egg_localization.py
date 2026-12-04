from __future__ import annotations

import json
import sys
import tempfile
import unittest
from pathlib import Path
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "scripts"))

import check_localization  # noqa: E402


class MagicEggLocalizationTest(unittest.TestCase):
    def test_installed_optional_effects_are_checked(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            mods = root / "instance" / "mods"
            mods.mkdir(parents=True)
            with ZipFile(mods / "runiclib.jar", "w") as archive:
                archive.writestr(
                    "assets/runiclib/lang/en_us.json",
                    json.dumps(
                        {
                            "effect.runiclib.adrenaline": "Adrenaline",
                            "effect.runiclib.adrenaline.description": "Moves faster.",
                        }
                    ),
                )

            override = root / "localization"
            override.mkdir()
            (override / "optional-namespaces.json").write_text(
                '["runiclib"]', encoding="utf-8"
            )
            report = check_localization.build_report(mods.parent, override)
            self.assertEqual(
                report.missing_language_keys,
                [
                    ("runiclib", "effect.runiclib.adrenaline"),
                    ("runiclib", "effect.runiclib.adrenaline.description"),
                ],
            )

            language = override / "assets/runiclib/lang"
            language.mkdir(parents=True)
            (language / "zh_cn.json").write_text(
                json.dumps(
                    {
                        "effect.runiclib.adrenaline": "肾上腺素",
                        "effect.runiclib.adrenaline.description": "移动速度更快。",
                    },
                    ensure_ascii=False,
                ),
                encoding="utf-8",
            )
            report = check_localization.build_report(mods.parent, override)
            self.assertEqual(report.missing_language_keys, [])
            self.assertEqual(report.unknown_override_keys, [])

    def test_installed_magic_egg_effects_have_chinese_names(self) -> None:
        expected_counts = {
            "runiclib": 24,
            "culturaldelights": 2,
            "farmersrespite": 2,
        }
        for namespace, expected_count in expected_counts.items():
            path = (
                ROOT
                / "mods/dimensionworks-localization/assets"
                / namespace
                / "lang/zh_cn.json"
            )
            values = json.loads(path.read_text(encoding="utf-8"))
            names = {
                key: value
                for key, value in values.items()
                if key.startswith(f"effect.{namespace}.")
                and not key.endswith(".description")
            }
            self.assertEqual(len(names), expected_count, namespace)
            self.assertTrue(
                all(any("\u3400" <= character <= "\u9fff" for character in value)
                    for value in names.values()),
                namespace,
            )


if __name__ == "__main__":
    unittest.main()
