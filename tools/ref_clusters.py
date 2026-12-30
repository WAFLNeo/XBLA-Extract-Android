#!/usr/bin/env python3
"""Prints the reference cluster offsets used to validate the Java port."""
import os
import sys

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "reference"))
import stfs_extract  # noqa: E402

for offset in (0x1000, 0x2000):
    for cluster in (0, 1, 169, 170, 171, 28899, 28900, 49130, 100000, 5000000):
        print(offset, cluster, stfs_extract.get_cluster(cluster, offset))
