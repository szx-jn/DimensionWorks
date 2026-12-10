from __future__ import annotations

import sys
import unittest
from pathlib import Path
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "scripts"))

import package_mrpack  # noqa: E402
import pack_version  # noqa: E402


class ClientPackCliTest(unittest.TestCase):
    def test_default_output_is_inside_repository_dist_directory(self) -> None:
        version = pack_version.PackVersion(0, 4, 13)
        with (
            patch.object(sys, "argv", ["package_mrpack.py"]),
            patch.object(package_mrpack.pack_version, "resolve_version", return_value=version),
            patch.object(package_mrpack.pack_hook, "run_all", return_value=(True, "checks ok")),
            patch.object(package_mrpack, "build_pack", return_value="pack built") as build_pack,
            patch.object(package_mrpack.pack_version, "write_current_version"),
        ):
            package_mrpack.main()

        self.assertEqual(
            build_pack.call_args.args[1],
            ROOT / "dist" / "DimensionWorks-0.4.13.mrpack",
        )


if __name__ == "__main__":
    unittest.main()
