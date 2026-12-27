import subprocess
import unittest
from pathlib import Path


class ShiftContractTest(unittest.TestCase):
    def test_workshop_and_inspection(self):
        root = Path(__file__).resolve().parents[2]
        subprocess.run(['node', 'scripts/tests/shift_contract.js'], cwd=root, check=True)
