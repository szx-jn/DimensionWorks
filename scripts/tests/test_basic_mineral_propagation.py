from __future__ import annotations

import json
import re
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SCRIPT = ROOT / "kubejs/server_scripts/basic_mineral_propagation.js"
LANG = ROOT / "kubejs/assets/kubejs/lang/zh_cn.json"

EXPECTED_ITEMS = (
    "minecraft:raw_iron",
    "create:raw_zinc",
    "minecraft:raw_gold",
    "minecraft:lapis_lazuli",
    "minecraft:quartz",
    "minecraft:amethyst_shard",
    "mekanism:raw_tin",
    "mekanism:raw_lead",
    "mekanism:raw_osmium",
    "mekanism:fluorite_gem",
)


def load_mineral_lines() -> tuple[str, list[dict[str, object]]]:
    source = SCRIPT.read_text(encoding="utf-8")
    match = re.search(
        r"const BASIC_MINERAL_LINES = (\[.*?^\])\n",
        source,
        flags=re.MULTILINE | re.DOTALL,
    )
    if match is None:
        raise AssertionError("BASIC_MINERAL_LINES JSON-compatible declaration was not found")
    return source, json.loads(match.group(1))


class BasicMineralPropagationTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.source, cls.lines = load_mineral_lines()

    def test_target_list_is_complete_and_unique(self) -> None:
        items = tuple(line["item"] for line in self.lines)
        self.assertEqual(items, EXPECTED_ITEMS)
        self.assertEqual(len(items), len(set(items)))
        self.assertEqual(len(self.lines), 10)
        self.assertNotIn("mineral_residue", self.source)

    def test_every_target_has_two_base_routes_and_only_three_have_wet_sorting(self) -> None:
        suffixes = ("mechanical_growth", "mekanism_combining")
        for line in self.lines:
            with self.subTest(item=line["item"]):
                self.assertRegex(line["path"], r"^[a-z0-9_]+$")
                if line["item"] == "minecraft:raw_iron":
                    self.assertEqual(line["pressingInput"], "mekanism:dust_iron")
                    self.assertEqual(line["mekanismCarrierCount"], 2)
                    self.assertEqual(line["mekanismCarrier"], "mekanism:dust_iron")
                    self.assertNotIn("compactingInputs", line)
                else:
                    self.assertTrue(line["compactingInputs"])
                    self.assertIn(line["mekanismCarrier"], ("kubejs:ore_binder", "kubejs:basalt_grit", "kubejs:growth_salt"))
                    self.assertNotIn(line["item"], line["compactingInputs"])
                self.assertTrue(line["mekanismCarrier"])
                self.assertGreater(int(line["mekanismCarrierCount"]), 0)
        for suffix in suffixes:
            self.assertIn("recipePath + '" + suffix + "'", self.source)
        self.assertNotIn("residue_recovery", self.source)
        self.assertEqual({line["path"]: line["magnetic"] for line in self.lines if "magnetic" in line},
                         {"zinc": 7, "tin": 7, "osmium": 5})

    def test_mekanism_combiner_uses_counted_kubejs_integration_inputs(self) -> None:
        self.assertIn("event.recipes.mekanism.combining(", self.source)
        self.assertIn("'2x ' + item", self.source)
        self.assertIn("mineral.mekanismCarrierCount + 'x ' + mineral.mekanismCarrier", self.source)
        self.assertNotIn("event.custom(JsonIO.of({", self.source)
        self.assertIn("BASIC_MINERAL_RECIPES_REGISTERED", self.source)
        self.assertIn("recipePath + 'magnetic_sorting'", self.source)
        self.assertIn("iron/dust_from_raw_iron", self.source)
        self.assertIn("event.recipes.create.pressing(", self.source)
        self.assertIn("mineral.pressingInput", self.source)
        self.assertIn("'kubejs:iron_concentrate'", self.source)

    def test_high_value_targets_use_separate_supply_routes(self) -> None:
        items = {line["item"] for line in self.lines}
        supply = SCRIPT.with_name("industrial_supply.js").read_text(encoding="utf-8")
        for item in (
            "minecraft:diamond",
            "minecraft:emerald",
            "minecraft:ancient_debris",
            "mekanism:raw_uranium",
        ):
            self.assertNotIn(item, items)
            self.assertRegex(supply, rf"(?:fire|heat)\('[^']+', '(?:\d+x )?{item}'")

    def test_mekanism_raw_item_ids_are_used_as_targets(self) -> None:
        items = {line["item"] for line in self.lines}
        for item in (
            "mekanism:raw_tin",
            "mekanism:raw_lead",
            "mekanism:raw_osmium",
            "mekanism:fluorite_gem",
        ):
            self.assertIn(item, items)
        self.assertNotIn("mekanism:raw_uranium", items)

    def test_residue_item_and_localization_are_removed(self) -> None:
        lang = json.loads(LANG.read_text(encoding="utf-8"))
        self.assertFalse(any("mineral_residue" in key for key in lang))
        self.assertNotIn("mineral_residue", self.source)


if __name__ == "__main__":
    unittest.main()
