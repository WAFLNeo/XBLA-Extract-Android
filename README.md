XBLA Extract for Android
=========================

An Android app that turns Xbox 360 STFS packages (LIVE / PIRS / CON) and Xbox disc images
(XGD1 / XGD2 / XGD3 / original Xbox ISO) into a normal folder, written straight into any folder
you pick on the phone — internal storage, an SD card, a USB drive or a cloud provider.


What it does not do
-------------------

This is the extraction half of [XBLA-Extract](https://github.com/ryzendew/XBLA-Extract): it reads
STFS packages and ISOs and writes folders. It does not create packages or ISOs, and it does not
modify files.


Credits and licence
-------------------

MIT, same as the original project: `reference/` holds the Python sources of
[ryzendew/XBLA-Extract](https://github.com/ryzendew/XBLA-Extract) (MIT, Copyright (c) 2022 Corey
Clark), whose `stfs_extract.py` and `xiso.py` define the behaviour this port reproduces.
