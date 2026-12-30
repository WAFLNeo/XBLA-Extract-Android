#!/usr/bin/env python3
"""Removes junk files and empty folders, mirroring the desktop tool's post-extract cleanup."""
import os
import sys

JUNK = {"Thumbs.db", ".DS_Store", "desktop.ini", "ehthumbs.db"}

for root in sys.argv[1:]:
    for current, dirs, files in os.walk(root, topdown=False):
        for name in files:
            if name in JUNK:
                os.remove(os.path.join(current, name))
        for name in dirs:
            path = os.path.join(current, name)
            if not os.listdir(path):
                os.rmdir(path)
