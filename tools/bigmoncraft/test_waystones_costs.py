import importlib.util
from pathlib import Path
import unittest

spec = importlib.util.spec_from_file_location("waystones_costs", Path(__file__).with_name("waystones_costs.py"))
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)


class WaystonesCostsTest(unittest.TestCase):
    def test_preserves_other_settings_and_removes_free_exceptions(self):
        original = '''[teleports]
enableCosts = true
warpRequirements = [
    "[target_is_global] multiply_xp_cost(0)",
    "max_xp_cost(27)",
]
[worldGen]
chunksBetweenWildWaystones = 25
'''
        updated = module.prepare(original)
        self.assertIn("scaled_add_level_cost(distance, 0.01)", updated)
        self.assertIn("max_level_cost(30)", updated)
        self.assertNotIn("multiply_xp_cost(0)", updated)
        self.assertIn("chunksBetweenWildWaystones = 25", updated)

    def test_refuses_disabled_costs_and_ambiguous_files(self):
        with self.assertRaises(ValueError):
            module.prepare('[teleports]\nenableCosts = false\nwarpRequirements = [\n]\n')
        with self.assertRaises(ValueError):
            module.prepare('[teleports]\nenableCosts = true\n')


if __name__ == "__main__":
    unittest.main()
