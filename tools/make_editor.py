#!/usr/bin/env python3
"""Generate docs/editor.html from the app's current copy (see tools/ui_text.py)."""

import json
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import ui_text  # noqa: E402

OUT = ui_text.ROOT / "docs/editor.html"

GROUPS = [
    (
        "Header",
        "The first thing you see when the app opens.",
        [
            ("app_name", "Launcher name", "The name under the icon on the home screen."),
            ("APP_TITLE", "Title", "Big heading at the top of the screen."),
            ("APP_SUBTITLE", "Subtitle", "One line under the title."),
        ],
    ),
    (
        "Step 1 — choose the game",
        "Picking the package or disc image.",
        [
            ("STEP_SOURCE", "Step heading", ""),
            ("STEP_SOURCE_CAPTION", "Step caption", ""),
            ("BUTTON_CHOOSE_FILE", "File button", ""),
            ("STATUS_NO_SOURCE", "Status before a file is picked", ""),
            ("BUTTON_VIEW_CONTENTS", "Contents button", "Opens the file list dialog."),
            ("STATUS_READING", "Status while reading", "Placeholder %1$s is the file name."),
            ("STATUS_UNREADABLE", "Status for a file that cannot be opened", ""),
            ("KIND_STFS", "Package type line", "Placeholder %1$s is LIVE, PIRS or CON."),
            ("KIND_ISO", "Disc image type line", ""),
            ("STATUS_FILE_COUNT", "File count line", "%1$d files, %2$s total size."),
        ],
    ),
    (
        "Step 2 — choose the folder",
        "Where the extracted files are written.",
        [
            ("STEP_FOLDER", "Step heading", ""),
            ("STEP_FOLDER_CAPTION", "Step caption", ""),
            ("BUTTON_CHOOSE_FOLDER", "Folder button", ""),
            ("STATUS_NO_FOLDER", "Status before a folder is picked", ""),
            ("HINT_FOLDER_NAME", "Sub-folder field hint", ""),
            ("LABEL_INTERNAL_STORAGE", "Name shown for internal storage", ""),
        ],
    ),
    (
        "Options and actions",
        "",
        [
            ("OPTION_SKIP_JUNK", "Skip-junk checkbox", ""),
            ("BUTTON_EXTRACT", "Main button", ""),
            ("BUTTON_CANCEL", "Cancel button", ""),
            ("BUTTON_STOPPING", "Cancel button after it is pressed", ""),
            ("FOOTER_NOTE", "Small print at the bottom", ""),
        ],
    ),
    (
        "While it works",
        "",
        [
            ("PROGRESS_OPENING", "Before the first file", ""),
            ("PROGRESS_COPYING", "When a cloud file is copied into the cache", "%1$s is the size."),
            ("PROGRESS_FILE", "Current file line", "%1$d of %2$d, %3$s is the path."),
        ],
    ),
    (
        "When it finishes",
        "",
        [
            ("RESULT_DONE", "Summary line", "%1$d files, %2$s size, %3$d seconds."),
            ("RESULT_STOPPED", "Summary when cancelled", "%1$d files written before stopping."),
            ("RESULT_FAILURES", "Extra line when files failed", "%1$d is the number that failed."),
            ("TOAST_FINISHED", "Toast after a finished run", ""),
            ("TOAST_STOPPED", "Toast after a cancelled run", ""),
        ],
    ),
    (
        "Dialogs and errors",
        "",
        [
            ("DIALOG_CONTENTS_TITLE", "Contents dialog title", "%1$d files, %2$s size."),
            ("DIALOG_CONTENTS_MORE", "Contents dialog overflow line", "%1$d hidden entries."),
            ("BUTTON_CLOSE", "Contents dialog button", ""),
            ("DIALOG_ERROR_TITLE", "Error dialog title", ""),
            ("BUTTON_OK", "Error dialog button", ""),
            ("ERROR_NO_FILE_PICKER", "No file picker on the device", ""),
            ("ERROR_NO_FOLDER_PICKER", "No folder picker on the device", ""),
        ],
    ),
]

TEMPLATE = r"""<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>XBLA Extract — edit the app text</title>
<link rel="icon" href="icon.png">
<style>
  :root{
    --bg:#08130d; --panel:#0f2318; --panel2:#12291c; --line:#1e3b2a;
    --text:#e9f3ec; --muted:#9db3a5; --accent:#2fa562; --accent2:#37c173;
    --warn:#e2b33c; --radius:12px;
  }
  *{box-sizing:border-box}
  body{margin:0;background:radial-gradient(900px 420px at 50% -10%,#14311f 0,transparent 65%),var(--bg);
       color:var(--text);font:15px/1.6 ui-sans-serif,system-ui,-apple-system,"Segoe UI",Roboto,sans-serif}
  a{color:#8fd0a8}
  header{position:sticky;top:0;z-index:20;background:rgba(8,19,13,.92);backdrop-filter:blur(8px);
         border-bottom:1px solid var(--line)}
  .bar{max-width:1180px;margin:0 auto;padding:14px 20px;display:flex;align-items:center;gap:16px;flex-wrap:wrap}
  .bar h1{font-size:18px;margin:0;letter-spacing:-.01em}
  .bar .sub{color:var(--muted);font-size:13px;margin:0}
  .grow{flex:1}
  .badge{font-size:12.5px;color:#bfe6cd;background:#17452b;border:1px solid #20563a;
         padding:3px 10px;border-radius:999px;white-space:nowrap}
  button{font:inherit;cursor:pointer;border-radius:10px;border:1px solid var(--line);
         background:#1a2a20;color:var(--text);padding:9px 15px}
  button:hover{background:#213729}
  button.primary{background:linear-gradient(180deg,var(--accent2),var(--accent));color:#05210f;
         border:0;font-weight:700;box-shadow:0 8px 20px rgba(47,165,98,.25)}
  button:disabled{opacity:.55;cursor:default}
  main{max-width:1180px;margin:0 auto;padding:24px 20px 80px}
  .cols{display:grid;gap:22px}
  @media(min-width:980px){.cols{grid-template-columns:minmax(0,1fr) 380px}}
  .intro{color:var(--muted);font-size:14px;margin:0 0 18px;max-width:70ch}
  section.card{background:linear-gradient(180deg,var(--panel2),var(--panel));border:1px solid var(--line);
       border-radius:var(--radius);padding:18px 18px 8px;margin-bottom:16px}
  section.card h2{font-size:13px;text-transform:uppercase;letter-spacing:.09em;color:#8fb69d;margin:0 0 4px}
  section.card .blurb{color:var(--muted);font-size:13px;margin:0 0 12px}
  .field{padding:10px 0;border-top:1px dashed #1b3527}
  .field:first-of-type{border-top:0}
  .field label{display:block;font-weight:600;font-size:14px;margin-bottom:2px}
  .field .key{font-family:ui-monospace,Menlo,Consolas,monospace;font-size:11.5px;color:#6f8a7b}
  .field .hint{color:var(--muted);font-size:12.5px;margin:2px 0 6px}
  .field textarea{width:100%;resize:vertical;min-height:38px;padding:9px 11px;border-radius:9px;
       border:1px solid var(--line);background:#0a1a11;color:var(--text);font:inherit}
  .field textarea:focus{outline:2px solid #2a6b46;outline-offset:1px}
  .field.changed textarea{border-color:var(--accent);box-shadow:0 0 0 2px rgba(47,165,98,.15)}
  .tokens{margin-top:5px;display:flex;gap:6px;flex-wrap:wrap}
  .token{font-family:ui-monospace,Menlo,Consolas,monospace;font-size:11px;color:#e9d9a0;
       background:#2a2410;border:1px solid #4a3f18;border-radius:6px;padding:1px 6px}
  aside .phone{position:sticky;top:84px}
  .device{background:#0e1116;border:1px solid #26303d;border-radius:22px;padding:14px;
       box-shadow:0 18px 50px rgba(0,0,0,.5)}
  .device .screen{background:#0e1116;border-radius:14px;padding:4px}
  .d-title{font-size:20px;font-weight:700;margin:6px 0 2px}
  .d-sub{font-size:11px;color:#8e9aab;margin-bottom:10px}
  .d-card{background:#171c24;border:1px solid #242c38;border-radius:12px;padding:10px;margin-bottom:9px}
  .d-step{font-size:12.5px;font-weight:700;margin-bottom:3px}
  .d-cap{font-size:10.5px;color:#8e9aab;margin-bottom:8px}
  .d-btn{display:block;text-align:center;border-radius:8px;padding:8px;font-size:12px;font-weight:600;margin-top:6px}
  .d-btn.primary{background:#107c10;color:#fff}
  .d-btn.ghost{background:#212a36;color:#edf1f7}
  .d-status{font-size:10px;color:#8e9aab;margin-top:7px;white-space:pre-line}
  .d-check{font-size:10.5px;color:#edf1f7;margin:8px 2px}
  .d-input{border:1px solid #242c38;background:#11161d;border-radius:8px;padding:7px 9px;
       font-size:10.5px;color:#6f7d8d;margin-top:8px}
  .d-foot{font-size:9.5px;color:#66707e;margin-top:12px;line-height:1.5}
  .note{margin-top:6px}
  .note textarea{width:100%;min-height:84px;padding:11px;border-radius:10px;border:1px solid var(--line);
       background:#0a1a11;color:var(--text);font:inherit}
  .actions{display:flex;gap:10px;flex-wrap:wrap;align-items:center;margin-top:16px}
  .status{margin-top:12px;font-size:13.5px;min-height:22px}
  .status.ok{color:#7fe0a4}
  .status.err{color:#f0a5a5}
  .status.busy{color:var(--muted)}
  footer{color:#7d9486;font-size:12.5px;margin-top:34px;border-top:1px solid var(--line);padding-top:14px}
</style>
</head>
<body>
<header>
  <div class="bar">
    <div>
      <h1>App text editor</h1>
      <p class="sub">Rewrite anything the app says, then send it over. · <a href="./">download page</a></p>
    </div>
    <div class="grow"></div>
    <span class="badge" id="count">no changes yet</span>
    <button id="reset" type="button">Reset</button>
    <button class="primary" id="send" type="button">Send changes to OpenHands</button>
  </div>
</header>

<main>
  <div class="cols">
    <div>
      <p class="intro">
        Every line below is what the app actually shows. Edit the wording, then send it:
        <strong>Send changes</strong> works while this page is served from the build workspace, and
        <strong>Send via GitHub issue</strong> works anywhere — it opens a prefilled issue with your
        edits that I pick up. Either way the text lands in the project, I rebuild the APK and replace
        the file at the download link. Placeholders like <code>%1$s</code> and <code>%1$d</code> are
        filled in by the app; keep them if you can, drop them if you don't need that part.
      </p>
      <div id="form"></div>

      <section class="card note">
        <h2>Anything else?</h2>
        <p class="blurb">Optional. Colour, layout, a new screen, a different icon — say it here.</p>
        <textarea id="note" placeholder="e.g. make the main button say 'Unpack game' and use a lighter green"></textarea>
      </section>

      <div class="actions">
        <button class="primary" id="send2" type="button">Send changes to OpenHands</button>
        <button id="issue" type="button">Send via GitHub issue</button>
        <button id="download" type="button">Download as JSON</button>
      </div>
      <div class="status" id="status"></div>
    </div>

    <aside>
      <div class="phone">
        <div class="device"><div class="screen">
          <div class="d-title" id="p-title"></div>
          <div class="d-sub" id="p-sub"></div>
          <div class="d-card">
            <div class="d-step" id="p-step1"></div>
            <div class="d-cap" id="p-cap1"></div>
            <div class="d-btn primary" id="p-file"></div>
            <div class="d-status" id="p-status1"></div>
            <div class="d-btn ghost" id="p-contents"></div>
          </div>
          <div class="d-card">
            <div class="d-step" id="p-step2"></div>
            <div class="d-cap" id="p-cap2"></div>
            <div class="d-btn ghost" id="p-folder"></div>
            <div class="d-status" id="p-status2"></div>
            <div class="d-input" id="p-hint"></div>
          </div>
          <div class="d-card">
            <div class="d-check" id="p-check"></div>
          </div>
          <div class="d-btn primary" id="p-extract"></div>
          <div class="d-status" id="p-progress"></div>
          <div class="d-status" id="p-result" style="color:#c9d7e2"></div>
          <div class="d-foot" id="p-foot"></div>
        </div></div>
      </div>
    </aside>
  </div>

  <footer>
    Generated from <code>app/src/dev/xbla/extract/ui/UiText.java</code>. If neither send route works,
    use <em>Download as JSON</em> and hand the file over — same result.
  </footer>
</main>

<script>
const GROUPS = __GROUPS__;
const ORIGINAL = __VALUES__;
const SAMPLE = {
  STATUS_READING: ["Sega Rally.bin"],
  KIND_STFS: ["LIVE"],
  STATUS_FILE_COUNT: [12, "3.4 MB"],
  PROGRESS_COPYING: ["412 MB"],
  PROGRESS_FILE: [3, 12, "Content/000D0000/default.xex"],
  RESULT_STOPPED: [7],
  RESULT_DONE: [12, "3.4 MB", 4],
  RESULT_FAILURES: [1],
  DIALOG_CONTENTS_TITLE: [12, "3.4 MB"],
  DIALOG_CONTENTS_MORE: [48]
};
const values = Object.assign({}, ORIGINAL);
const fields = {};

function fill(key) {
  const args = SAMPLE[key] || [];
  return String(values[key] ?? "").replace(/%(\d+)\$[sd]/g, (m, i) => {
    const a = args[Number(i) - 1];
    return a === undefined ? m : String(a);
  });
}

function changedKeys() {
  return Object.keys(values).filter(k => values[k] !== ORIGINAL[k]);
}

function refresh() {
  const changed = changedKeys();
  document.getElementById("count").textContent =
    changed.length === 0 ? "no changes yet" : changed.length + " change" + (changed.length === 1 ? "" : "s");

  const set = (id, key) => { const el = document.getElementById(id); if (el) el.textContent = fill(key); };
  const raw = (id, text) => { const el = document.getElementById(id); if (el) el.textContent = text; };
  set("p-title", "APP_TITLE");
  set("p-sub", "APP_SUBTITLE");
  set("p-step1", "STEP_SOURCE");
  set("p-cap1", "STEP_SOURCE_CAPTION");
  set("p-file", "BUTTON_CHOOSE_FILE");
  set("p-status1", "STATUS_NO_SOURCE");
  set("p-contents", "BUTTON_VIEW_CONTENTS");
  set("p-step2", "STEP_FOLDER");
  set("p-cap2", "STEP_FOLDER_CAPTION");
  set("p-folder", "BUTTON_CHOOSE_FOLDER");
  set("p-status2", "STATUS_NO_FOLDER");
  set("p-hint", "HINT_FOLDER_NAME");
  raw("p-check", "☑ " + fill("OPTION_SKIP_JUNK"));
  set("p-extract", "BUTTON_EXTRACT");
  set("p-progress", fill("PROGRESS_FILE"));
  set("p-result", fill("RESULT_DONE"));
  raw("p-foot", fill("FOOTER_NOTE"));

  for (const key in fields) {
    fields[key].closest(".field").classList.toggle("changed", values[key] !== ORIGINAL[key]);
  }
}

function build() {
  const form = document.getElementById("form");
  for (const group of GROUPS) {
    const section = document.createElement("section");
    section.className = "card";
    const h = document.createElement("h2");
    h.textContent = group.title;
    section.appendChild(h);
    if (group.blurb) {
      const b = document.createElement("p");
      b.className = "blurb";
      b.textContent = group.blurb;
      section.appendChild(b);
    }
    for (const field of group.keys) {
      const wrap = document.createElement("div");
      wrap.className = "field";

      const label = document.createElement("label");
      label.textContent = field.label;
      label.htmlFor = "f-" + field.key;
      wrap.appendChild(label);

      const key = document.createElement("div");
      key.className = "key";
      key.textContent = field.key;
      wrap.appendChild(key);

      if (field.hint) {
        const hint = document.createElement("div");
        hint.className = "hint";
        hint.textContent = field.hint;
        wrap.appendChild(hint);
      }

      const area = document.createElement("textarea");
      area.id = "f-" + field.key;
      area.value = values[field.key];
      area.rows = values[field.key].length > 70 ? 3 : 1;
      area.addEventListener("input", () => {
        values[field.key] = area.value;
        refresh();
      });
      wrap.appendChild(area);
      fields[field.key] = area;

      const tokens = String(values[field.key]).match(/%\d+\$[sd]/g);
      if (tokens) {
        const box = document.createElement("div");
        box.className = "tokens";
        for (const t of [...new Set(tokens)]) {
          const chip = document.createElement("span");
          chip.className = "token";
          chip.textContent = t;
          box.appendChild(chip);
        }
        wrap.appendChild(box);
      }
      section.appendChild(wrap);
    }
    form.appendChild(section);
  }
}

function payload() {
  return {
    submittedAt: new Date().toISOString(),
    edits: values,
    changed: changedKeys(),
    note: document.getElementById("note").value.trim()
  };
}

function say(text, kind) {
  const el = document.getElementById("status");
  el.textContent = text;
  el.className = "status" + (kind ? " " + kind : "");
}

async function send() {
  const buttons = [document.getElementById("send"), document.getElementById("send2")];
  buttons.forEach(b => b.disabled = true);
  say("Sending…", "busy");
  try {
    const response = await fetch("/api/strings", {
      method: "POST",
      headers: {"Content-Type": "application/json"},
      body: JSON.stringify(payload())
    });
    if (!response.ok) throw new Error("HTTP " + response.status);
    const result = await response.json();
    say("Saved to the project as " + result.file + ". OpenHands picks it up from there — the rebuilt APK will appear at the same download link.", "ok");
  } catch (error) {
    say("Couldn't reach the workspace (" + error.message + "). Download the JSON below and hand it over instead.", "err");
  } finally {
    buttons.forEach(b => b.disabled = false);
  }
}

function issueUrl() {
  const changed = changedKeys();
  const edits = {};
  changed.forEach(key => { edits[key] = values[key]; });
  const body = "```json\n" + JSON.stringify({
    edits: edits,
    changed: changed,
    note: document.getElementById("note").value.trim(),
    source: "editor.html"
  }, null, 2) + "\n```\n\nText changes submitted from the app text editor.";
  const title = "App text: " + changed.length + " string" + (changed.length === 1 ? "" : "s");
  return "https://github.com/WAFLNeo/XBLA-Extract-Android/issues/new?title="
    + encodeURIComponent(title) + "&body=" + encodeURIComponent(body);
}

function openIssue() {
  if (changedKeys().length === 0) {
    say("Nothing changed yet — edit a line first.", "err");
    return;
  }
  window.open(issueUrl(), "_blank", "noopener");
  say("Opened a prefilled issue in a new tab. Press Create there and I'll pick it up.", "ok");
}

function download() {
  const blob = new Blob([JSON.stringify(payload(), null, 2)], {type: "application/json"});
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = "xbla-text-edits.json";
  a.click();
  URL.revokeObjectURL(url);
}

document.getElementById("send").addEventListener("click", send);
document.getElementById("send2").addEventListener("click", send);
document.getElementById("issue").addEventListener("click", openIssue);
document.getElementById("download").addEventListener("click", download);
document.getElementById("reset").addEventListener("click", () => {
  for (const key in ORIGINAL) values[key] = ORIGINAL[key];
  for (const key in fields) fields[key].value = values[key];
  document.getElementById("note").value = "";
  refresh();
  say("");
});

build();
refresh();
</script>
</body>
</html>
"""


def main():
    values = ui_text.read()
    groups = []
    for title, blurb, keys in GROUPS:
        entries = [{"key": k, "label": l, "hint": h} for k, l, h in keys if k in values]
        missing = [k for k, _, _ in keys if k not in values]
        if missing:
            raise SystemExit("unknown keys in generator: " + ", ".join(missing))
        groups.append({"title": title, "blurb": blurb, "keys": entries})

    unused = sorted(set(values) - {e["key"] for g in groups for e in g["keys"]})
    if unused:
        print("warning: not in the editor: " + ", ".join(unused), file=sys.stderr)

    html = (
        TEMPLATE.replace("__GROUPS__", json.dumps(groups, ensure_ascii=False))
        .replace("__VALUES__", json.dumps(values, ensure_ascii=False))
    )
    OUT.write_text(html, encoding="utf-8")
    print("wrote", OUT.relative_to(ui_text.ROOT), "with", len(values), "strings")


if __name__ == "__main__":
    main()
