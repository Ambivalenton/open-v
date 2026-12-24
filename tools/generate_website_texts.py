#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Erzeugt docs/assets/web/texte.json für die Projektseite aus content/journey_content.json.

Die Seite zeigt dieselben Texte wie die Übersicht der App: Fakten mit Quelle, Bahnsprüche,
Gedanken und Haikus, jeweils auf Deutsch und Englisch.

    python3 tools/generate_website_texts.py          # schreiben
    python3 tools/generate_website_texts.py --check  # nur prüfen, ob die Datei aktuell ist
"""
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / 'content' / 'journey_content.json'
TARGET = ROOT / 'docs' / 'assets' / 'web' / 'texte.json'
KINDS = {'FACT': 'f', 'SATIRE': 's', 'THOUGHT': 't', 'HAIKU': 'h'}


def build() -> str:
    entries = json.loads(SOURCE.read_text(encoding='utf-8'))['entries']
    rows = [[KINDS[e['kind']], e['text']['de'], e['text']['en'], e.get('sourceUrl') or '']
            for e in entries if e['kind'] in KINDS]
    return json.dumps({'revision': json.loads(SOURCE.read_text(encoding='utf-8'))['revision'], 'texts': rows},
                      ensure_ascii=False, separators=(',', ':')) + '\n'


def main() -> int:
    data = build()
    if '--check' in sys.argv:
        if not TARGET.exists() or TARGET.read_text(encoding='utf-8') != data:
            print(f'{TARGET.relative_to(ROOT)} ist veraltet: python3 tools/generate_website_texts.py')
            return 1
        print(f'{TARGET.relative_to(ROOT)} ist aktuell.')
        return 0
    TARGET.write_text(data, encoding='utf-8')
    print(f'{TARGET.relative_to(ROOT)}: {len(json.loads(data)["texts"])} Texte, {len(data.encode()) // 1024} KiB')
    return 0


if __name__ == '__main__':
    sys.exit(main())
