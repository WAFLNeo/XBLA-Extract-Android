"""Read and write the app's user-visible strings.

Two files hold copy:
  app/src/dev/xbla/extract/ui/UiText.java   every string the screen shows
  app/res/values/strings.xml                the launcher label (app_name)

The strings editor (docs/editor.html) is generated from these, and the edits it
collects are written back here.

    python3 tools/ui_text.py --json          # current values as JSON
    python3 tools/ui_text.py --apply FILE    # write edits from a JSON file
"""

import argparse
import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
UI_TEXT = ROOT / "app/src/dev/xbla/extract/ui/UiText.java"
STRINGS_XML = ROOT / "app/res/values/strings.xml"

CONST_RE = re.compile(
    r'(public static final String\s+([A-Z0-9_]+)\s*=\s*)("(?:[^"\\]|\\.)*")(\s*;)'
)
XML_RE = re.compile(r'(<string name="app_name">)(.*?)(</string>)', re.S)

_ESCAPES = {"n": "\n", "t": "\t", "r": "\r", '"': '"', "\\": "\\", "'": "'"}


def unescape(literal):
    """Java string literal (with quotes) -> text."""
    body = literal[1:-1]
    out = []
    i = 0
    while i < len(body):
        ch = body[i]
        if ch == "\\" and i + 1 < len(body):
            nxt = body[i + 1]
            out.append(_ESCAPES.get(nxt, nxt))
            i += 2
        else:
            out.append(ch)
            i += 1
    return "".join(out)


def escape(value):
    """text -> Java string literal (with quotes)."""
    return '"' + (
        value.replace("\\", "\\\\").replace('"', '\\"').replace("\n", "\\n").replace("\t", "\\t")
    ) + '"'


def read():
    """Current copy, in file order."""
    values = {}
    for match in CONST_RE.finditer(UI_TEXT.read_text(encoding="utf-8")):
        values[match.group(2)] = unescape(match.group(3))
    xml = STRINGS_XML.read_text(encoding="utf-8")
    found = XML_RE.search(xml)
    if found:
        values["app_name"] = found.group(2).strip()
    return values


def write(values):
    """Write the given keys back; everything else is left untouched. Returns keys written."""
    written = []

    def replace_const(match):
        key = match.group(2)
        if key not in values:
            return match.group(0)
        written.append(key)
        return match.group(1) + escape(values[key]) + match.group(4)

    text = CONST_RE.sub(replace_const, UI_TEXT.read_text(encoding="utf-8"))
    UI_TEXT.write_text(text, encoding="utf-8")

    if "app_name" in values:
        xml = STRINGS_XML.read_text(encoding="utf-8")
        label = (
            values["app_name"]
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        )
        xml, count = XML_RE.subn(lambda m: m.group(1) + label + m.group(3), xml)
        if count:
            STRINGS_XML.write_text(xml, encoding="utf-8")
            written.append("app_name")
    return written


def load_edits(path):
    data = json.loads(pathlib.Path(path).read_text(encoding="utf-8"))
    edits = data.get("edits", data)
    if not isinstance(edits, dict):
        raise SystemExit("edit file must contain an 'edits' object")
    current = read()
    unknown = [k for k in edits if k not in current]
    if unknown:
        raise SystemExit("unknown keys: " + ", ".join(sorted(unknown)))
    return {k: str(v) for k, v in edits.items() if current.get(k) != v}


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--json", action="store_true", help="print current values as JSON")
    parser.add_argument("--apply", metavar="FILE", help="apply edits from a JSON file")
    args = parser.parse_args(argv)

    if args.json:
        print(json.dumps(read(), ensure_ascii=False, indent=2))
        return 0
    if args.apply:
        edits = load_edits(args.apply)
        if not edits:
            print("nothing to change")
            return 0
        for key in write(edits):
            print("updated", key)
        return 0
    parser.print_help()
    return 2


if __name__ == "__main__":
    sys.exit(main())
