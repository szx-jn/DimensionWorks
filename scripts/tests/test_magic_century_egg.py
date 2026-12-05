from __future__ import annotations

import json
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
RECIPE_DIR = ROOT / "kubejs" / "data" / "dimensionworks" / "recipe" / "magic_century_egg"


class MagicCenturyEggContractTest(unittest.TestCase):
    def test_transcendent_rarity_is_shared_without_replacing_existing_rarities(self) -> None:
        module = ROOT / "mods/dimensionworks-transfer/src/main"
        extensions = json.loads((module / "resources/META-INF/enumextensions.json").read_text(encoding="utf-8"))
        self.assertEqual([entry["name"] for entry in extensions["entries"]], [
            "DIMENSIONWORKS_TRANSFER_ELASTIC",
            "DIMENSIONWORKS_TRANSFER_BLOCK",
            "DIMENSIONWORKS_TRANSFER_ADVANCED",
            "DIMENSIONWORKS_TRANSFER_TRANSCENDENT",
        ])
        items = (module / "java/dev/szx/dimensionworks/transfer/elastic/PackagerItems.java").read_text(encoding="utf-8")
        self.assertIn('Rarity.valueOf("DIMENSIONWORKS_TRANSFER_TRANSCENDENT")', items)
        self.assertIn(".rarity(TRANSCENDENT), PackagerProfiles.PURPLE", items)
        translations = module / "resources/assets/dimensionworks_transfer/lang"
        self.assertEqual(json.loads((translations / "zh_cn.json").read_text(encoding="utf-8"))[
            "rarity.dimensionworks_transfer.transcendent"], "超越级")
        self.assertEqual(json.loads((translations / "en_us.json").read_text(encoding="utf-8"))[
            "rarity.dimensionworks_transfer.transcendent"], "Transcendent")

    def test_sequenced_assembly_is_split_into_short_loops(self) -> None:
        recipes = [
            json.loads(path.read_text(encoding="utf-8"))
            for path in sorted(RECIPE_DIR.glob("*.json"))
        ]

        self.assertEqual(len(recipes), 10)
        self.assertFalse((RECIPE_DIR / "sequenced_assembly.json").exists())
        for recipe in recipes:
            if recipe["type"] == "create:sequenced_assembly":
                self.assertLessEqual(len(recipe["sequence"]), 7)

        by_result = {
            recipe["results"][0]["id"]: recipe
            for recipe in recipes
            if "results" in recipe
        }
        smelting = next(recipe for recipe in recipes if recipe["type"] == "minecraft:smelting")
        self.assertEqual(by_result["kubejs:century_egg_pressed"]["loops"], 8)
        self.assertEqual(by_result["kubejs:century_egg_vanilla_enriched"]["loops"], 1)
        self.assertEqual(by_result["kubejs:century_egg_industrial_enriched"]["loops"], 1)
        self.assertEqual(by_result["kubejs:century_egg_ae_enriched"]["loops"], 1)
        self.assertEqual(by_result["kubejs:century_egg_eco_enriched"]["loops"], 1)
        self.assertEqual(by_result["kubejs:century_egg_eco_components_enriched"]["loops"], 1)
        self.assertEqual(by_result["kubejs:magic_century_egg"]["loops"], 8)
        self.assertEqual(by_result["kubejs:century_egg_washed"]["type"], "create:splashing")
        self.assertEqual(smelting["result"], {"id": "kubejs:century_egg_smelted"})
        self.assertEqual(by_result["kubejs:century_egg_mixture"]["type"], "create:mixing")

        vanilla = by_result["kubejs:century_egg_vanilla_enriched"]
        vanilla_inputs = {
            step["ingredients"][1]["item"] for step in vanilla["sequence"]
        }
        self.assertEqual(vanilla_inputs, {
            "minecraft:golden_apple",
            "minecraft:ender_pearl",
            "minecraft:diamond",
        })

        industrial = by_result["kubejs:century_egg_industrial_enriched"]
        industrial_inputs = {
            step["ingredients"][1]["item"] for step in industrial["sequence"]
        }
        self.assertEqual(industrial_inputs, {
            "ae2:engineering_processor",
            "ae2:cell_component_256k",
            "mekanism:pellet_polonium",
            "mekanism:ultimate_control_circuit",
            "mekanism:alloy_atomic",
            "create:precision_mechanism",
        })

        ae_inputs = {
            step["ingredients"][1]["item"]
            for step in by_result["kubejs:century_egg_ae_enriched"]["sequence"]
        }
        self.assertEqual(ae_inputs, {
            "ae2:cell_component_1k",
            "ae2omnicells:omni_cell_component_1k",
            "ae2omnicells:complex_omni_cell_component_1k",
            "ae2omnicells:quantum_omni_cell_component_1k",
            "ae2:fluix_crystal",
            "ae2:charged_certus_quartz_crystal",
            "ae2:certus_quartz_crystal",
        })

        eco_inputs = {
            step["ingredients"][1]["item"]
            for step in by_result["kubejs:century_egg_eco_enriched"]["sequence"]
        }
        self.assertEqual(eco_inputs, {
            "neoecoae:energized_crystal",
            "neoecoae:energized_fluix_crystal",
            "neoecoae:crystal_ingot",
            "neoecoae:crystal_matrix",
            "neoecoae:energized_superconductive_ingot",
            "neoecoae:superconducting_processor",
            "neoecoae:eco_cell_component_16m",
        })

        eco_component_inputs = {
            step["ingredients"][1]["item"]
            for step in by_result["kubejs:century_egg_eco_components_enriched"]["sequence"]
        }
        self.assertEqual(eco_component_inputs, {
            "neoecoae:eco_cell_component_64m",
            "neoecoae:eco_cell_component_256m",
            "neoecoae:eco_computation_cell_l4",
            "neoecoae:eco_computation_cell_l6",
            "neoecoae:eco_computation_cell_l9",
            "neoecoae:eco_complex_omni_cell_housing",
            "neoecoae:eco_quantum_omni_cell_housing",
        })

    def test_original_century_egg_is_removed_and_hidden(self) -> None:
        server = (ROOT / "kubejs" / "server_scripts" / "magic_century_egg.js").read_text(encoding="utf-8")
        startup = (ROOT / "kubejs" / "startup_scripts" / "magic_century_egg.js").read_text(encoding="utf-8")
        client = (ROOT / "kubejs" / "client_scripts" / "magic_century_egg.js").read_text(encoding="utf-8")

        self.assertIn("output: DW_ORIGINAL_CENTURY_EGG_ID", server)
        self.assertIn("kaleidoscope_chinesefood:century_egg_congee", server)
        self.assertIn("dwPurgeOriginalCenturyEgg", server)
        self.assertIn("event.remove('kaleidoscope_chinesefood:century_egg')", startup)
        self.assertIn("event.remove('kaleidoscope_chinesefood:century_egg')", client)

    def test_magic_egg_uses_stable_food_definition_and_rarity(self) -> None:
        startup = (ROOT / "kubejs" / "startup_scripts" / "magic_century_egg.js").read_text(encoding="utf-8")
        server = (ROOT / "kubejs" / "server_scripts" / "magic_century_egg.js").read_text(encoding="utf-8")

        self.assertNotIn(".name(", startup)
        self.assertNotIn(".hunger(99999)", startup)
        self.assertIn(".rarity($DWMagicEggRarity)", startup)
        self.assertIn("DIMENSIONWORKS_TRANSFER_TRANSCENDENT", startup)
        self.assertIn(".nutrition(20)", startup)
        self.assertNotIn(".effect(", startup)
        self.assertNotIn(".eaten(", startup)
        gui = (ROOT / "mods/dimensionworks-magic-egg/src/main/java/dev/szx/dimensionworks/magicegg/MagicEggSelection.java").read_text(encoding="utf-8")
        session = (ROOT / "mods/dimensionworks-magic-egg/src/main/java/dev/szx/dimensionworks/magicegg/SelectionSession.java").read_text(encoding="utf-8")
        screen = (ROOT / "mods/dimensionworks-magic-egg/src/main/java/dev/szx/dimensionworks/magicegg/client/MagicEggScreen.java").read_text(encoding="utf-8")
        self.assertIn("effect.getCategory()", gui)
        self.assertIn("$DWMagicEggSelection.open(player, data)", server)
        self.assertIn("ItemEvents.foodEaten(DW_MAGIC_EGG_ID", server)
        self.assertIn("DURATION_TICKS = 20 * 60 * 30", gui)
        self.assertIn("MAX_LEVEL = 255", session)
        self.assertIn("MagicEggNetwork.prepare(token, confirmed)", screen)
        self.assertIn("MagicEggNetwork.release(token)", screen)
        self.assertIn("Animation.INJECTION", screen)

    def test_gui_and_item_tooltips_match_thirty_minute_duration(self) -> None:
        expected = {
            "zh_cn": {
                "gui": {"subtitle": "30 分钟", "confirm": "30 分钟", "duration": "30 分钟"},
                "item": {"1": "30 分钟", "2": "30 分钟"},
            },
            "en_us": {
                "gui": {"subtitle": "30 minutes", "confirm": "30 min", "duration": "30 minutes"},
                "item": {"1": "30 minutes", "2": "30-minute"},
            },
        }
        for locale, labels in expected.items():
            gui = json.loads((
                ROOT / "mods/dimensionworks-magic-egg/src/main/resources/assets"
                / "dimensionworks_magic_egg/lang" / f"{locale}.json"
            ).read_text(encoding="utf-8"))
            item = json.loads((ROOT / "kubejs/assets/kubejs/lang" / f"{locale}.json")
                              .read_text(encoding="utf-8"))
            for suffix, duration in labels["gui"].items():
                self.assertIn(duration, gui[f"gui.dimensionworks_magic_egg.{suffix}"], locale)
            for suffix, duration in labels["item"].items():
                self.assertIn(duration, item[f"item.kubejs.magic_century_egg.tooltip.{suffix}"], locale)

    def test_eating_again_triggers_death_immediately(self) -> None:
        startup = (ROOT / "kubejs" / "startup_scripts" / "magic_century_egg.js").read_text(encoding="utf-8")
        server = (ROOT / "kubejs" / "server_scripts" / "magic_century_egg.js").read_text(encoding="utf-8")

        self.assertNotIn("DW_MAGIC_EGG_PENDING", startup)
        self.assertNotIn("DW_MAGIC_EGG_DEADLINE", startup)
        self.assertIn("if (data.getBoolean(DW_MAGIC_EGG_PENDING))", server)
        self.assertIn("dwStartMagicEggFireworks(player.level(), player.x, player.y, player.z)", server)
        self.assertIn("player.setHealth(0)", server)
        self.assertIn("player.die(player.damageSources().genericKill())", server)
        self.assertIn("data.putLong(DW_MAGIC_EGG_DEADLINE, player.tickCount)", server)
        self.assertIn("if (player.tickCount < data.getLong(DW_MAGIC_EGG_DEADLINE)) return", server)
        self.assertNotIn("player.age", server)
        self.assertNotIn("DW_MAGIC_EGG_DAMAGE", server)
        finish = server.split("function dwFinishMagicEggDeath(player) {", 1)[1].split("\n}", 1)[0]
        self.assertLess(finish.index("dwClearMagicEggCountdown(player)"), finish.index("player.setHealth(0)"))

    def test_magic_egg_countdown_resets_on_server_restart_and_death(self) -> None:
        server = (ROOT / "kubejs" / "server_scripts" / "magic_century_egg.js").read_text(encoding="utf-8")

        self.assertIn("const DW_MAGIC_EGG_SERVER_SESSION = $DWMagicEggUUID.randomUUID().toString()", server)
        self.assertIn("function dwResetMagicEggCountdownForServerSession(player)", server)
        self.assertIn("PlayerEvents.loggedIn(event => {", server)
        self.assertIn("dwResetMagicEggCountdownForServerSession(event.player)", server)
        self.assertIn("PlayerEvents.cloned(event => {", server)
        self.assertIn("if (event.getKeepData()) return", server)
        self.assertIn("dwClearMagicEggCountdown(event.getOldPlayer())", server)
        self.assertIn("dwClearMagicEggCountdown(event.getPlayer())", server)


if __name__ == "__main__":
    unittest.main()
