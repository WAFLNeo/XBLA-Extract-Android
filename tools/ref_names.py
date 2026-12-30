#!/usr/bin/env python3
"""Prints the game names the reference implementation reports, one per line."""
import os
import sys

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "reference"))
import stfs_extract  # noqa: E402

for path in sys.argv[1:]:
    print(stfs_extract.read_game_name(path))
