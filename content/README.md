# Texte für die Übersicht

In [journey_content.json](journey_content.json) stehen 1.010 Texte. Jeder hat eine deutsche und eine englische Fassung und behält in beiden Sprachen dieselbe ID.

| Anteil | Anzahl | Inhalt |
| --- | ---: | --- |
| 70 % | 707 | `FACT` · Rekorde, kuriose Fahrten und überraschende Technik im öffentlichen Verkehr weltweit |
| 20 % | 202 | `SATIRE` · Augenzwinkern über Bahnreisen, von der Wagenreihung bis zum Ersatzbus |
| 10 % | 101 | `THOUGHT` · 31 Gedanken für unterwegs und `HAIKU` · 70 freie Dreizeiler |

## Redaktion

- Was würde man jemandem auf dem Bahnsteig weitererzählen? Steige mit der Besonderheit ein. Eine Brücke, die für den Winter zusammengeklappt wird, erzählt mehr als ihr Eröffnungsdatum. Reine Streckenfolgen, Fahrplanwechsel und Zahlen ohne anschaulichen Vergleich entfallen.
- Suche auf verschiedenen Kontinenten und bei unterschiedlichen Verkehrsmitteln. Grenze Rekorde präzise ein. Ein Testzug, ein Linienzug und eine einzelne Rekordfahrt können drei verschiedene Bestmarken halten.
- Jeder Fakt braucht einen direkten Bezug zum öffentlichen Verkehr, eine passende Fach- oder Primärquelle per HTTPS und ein Prüfdatum. Bei zeitgebundenen Aussagen gehören Bezugsjahr und Ort in den Text. Die [Quellenliste](../docs/fun-fact-sources.md) entsteht aus dem Katalog.
- Die Satire nimmt Situationen aufs Korn, ohne einzelne Menschen bloßzustellen. Gedanken und freie Reisehaikus sind eigene Formulierungen. Für die Dreizeiler gilt keine feste Silbenzahl.
- Pro Eintrag eine eigenständige Idee und höchstens 165 Zeichen je Sprache. Beide Fassungen sollen für sich verständlich sein. Prüfe auch inhaltliche Doppelungen und vermeide Serien aus ausgetauschten Satzbausteinen.
- Behalte bei Korrekturen die ID bei. Vergib für neue Inhalte neue IDs und lasse die Lücken entfernter Einträge frei. Ergänze ganze Zehnergruppen im Verhältnis 7 zu 2 zu 1.

## Ausspielung und Chronik

Öpen-V mischt die drei Gruppen getrennt und verteilt sie in zufälliger Reihenfolge auf Zehnerblöcke. Pro Sprache kommt jeder Text einmal pro Durchlauf vor. Beim nächsten Durchlauf wechselt auch der erste Text gegenüber dem letzten. Der Stapel bleibt im laufenden App-Prozess erhalten und wird bei einem Prozessneustart neu gemischt.

Bedienungstipps der ersten Woche und Ankunftsmeldungen laufen unabhängig davon. Die lokale Chronik behält früher gelesene Fassungen, auch wenn sie aus der aktuellen Auswahl ausgeschieden sind. Alle Inhalte stehen offline bereit. Erst das Öffnen eines Quellenlinks erfordert eine Verbindung.

## Änderungen prüfen

Bearbeite die JSON-Datei und übernimm die erzeugte Kotlin-Datei, die Quellenliste und die Textdatei der Projektseite (`docs/assets/web/texte.json`) zusammen mit ihr ins Repository. Der Android-Build benötigt dafür weder Python noch einen Server.

```bash
python3 tools/generate_journey_content.py
python3 tools/generate_website_texts.py
python3 tools/generate_journey_content.py --check
./gradlew --no-daemon :app:testDebugUnitTest --tests '*TransitHeaderDeckTest'
```
