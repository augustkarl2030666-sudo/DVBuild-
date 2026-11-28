# Lokale Annotation von Dartkontaktpunkten

Das Werkzeug `tools/contact_review.py` nimmt den exportierten Diagnoseordner `sequence-UUID` aus der Entwicklungs-App entgegen. Der vorhandene Capture-Validator prüft die zwölf ursprünglichen PNG-Dateien, die Einzelbild-Manifeste, die Zeitfolge, den Einwilligungseintrag und die konstante Kamerakonfiguration. Das Werkzeug verarbeitet lokale Dateien. Es hat keine Verbindung zur Punktebuchung. Details zum Capture-Export stehen im [Diagnosevertrag](decisions/ADR-006-LOCAL-DIAGNOSTIC-CAPTURE.md).

## Ablauf

1. `python tools/contact_review.py prepare --sequence <sequence-Ordner> --max-error-px <bewertete Pixeltoleranz> --output <neuer Ordner>` legt einen Prüfplan und eine ausfüllbare Vorlage an. Der Plan enthält elf aufeinanderfolgende Vorher-Nachher-Paare, die SHA-256 der unveränderten Dateien und die beim Prüfen verwendete Toleranz.
2. Die prüfende Person öffnet die Originalbilder zu den beiden Aufnahmekennungen eines Paars. Ein sichtbarer Kontakt wird im Nachherbild dort markiert, wo die Spitze in die Scheibenoberfläche trifft. Koordinaten beziehen sich auf die ungedrehten Originalpixel. Der Mittelpunkt des ersten Pixels liegt bei `[0.5, 0.5]`. Die im Plan gespeicherte Ausrichtung dient der Anzeige. Die Lage der Spitze wird nur im gemessenen Bildausschnitt eingetragen.
3. Die bearbeitete Vorlage enthält einen pseudonymen Prüfercode und die Herkunft `human-observation`. Bei simulierten Beispielen gilt `synthetic-fixture`. Die Datei wird vor dem Vergleich per SHA-256 festgehalten. Die prüfende Person benötigt weder Modellvorhersagen noch Publisher-Trefferpositionen.
4. `python tools/contact_review.py evaluate --sequence <sequence-Ordner> --plan <review-plan.json> --labels <ausgefüllte JSON> --labels-sha256 <SHA-256 der Labels> --predictions <Vorhersagen-JSON> --output <neue Datei>` prüft die Zuordnung und schreibt die Zähler. Bildzeit, Manifest und Originalpixel werden erneut geprüft.

## Sichtbarkeit

- `VISIBLE_CONTACT` erfordert die Pixelkoordinaten des neuen sichtbaren Kontakts.
- `NO_NEW_CONTACT` erfasst einen Übergang ohne neu eingetretenen Kontakt.
- `OCCLUDED_CONTACT` bezeichnet einen neuen Kontakt mit verdeckter Spitze. `OUTSIDE_FRAME` bezeichnet einen neuen Kontakt außerhalb des messbaren Ausschnitts.
- `UNASSESSABLE` kennzeichnet ein Bildpaar, aus dem die prüfende Person keinen verlässlichen Fall ableiten kann.
- Bei allen Zuständen ohne sichtbaren Kontakt bleibt `point_xy` auf `null`. Die Vorlage beginnt bei `UNREVIEWED`. Vor der Berechnung braucht jedes Bildpaar eine abgeschlossene Bewertung.

## Vorhersagen

Die Vorhersagedatei hat Schema 1 und die Art `dart-contact-review-predictions`. Sie enthält `plan_sha256`, `predictor_id` und `predictions` mit den Zeilen `id`, `state` und `point_xy`. `FOUND` beschreibt einen lokalisierten Kontakt. `NO_CONTACT` und `UNCERTAIN` enthalten keine Pixel. Ausgelassene Zeilen werden ausdrücklich als fehlende Ausgabe gezählt. Erkannte Punkte in verdeckten, außerhalb liegenden und uneindeutigen Fällen werden gesondert ausgewiesen. Die Abstände beziehen sich auf sichtbare Kontaktpunkte. Die Prüfsummen bestätigen Datenintegrität. Eine menschliche Angabe zur Herkunft wird als solche ausgewiesen und begründet allein keine Geräte- oder Release-Freigabe.

Ein ausgefülltes synthetisches Beispiel mit bewusst fehlenden und falschen Ergebnissen liegt im [Nachweisordner](../evidence/2026-11-24/contact-review-cycle/CYCLE_REPORT.md).

## Recovery R05: Schema 2 für Mehrfachkontakte (Entwicklungsprüfung)

`prepare --multi-contact` erzeugt eine Vorlage mit `schema: 2`, `points_xy` statt `point_xy`; nicht sichtbare Zustände enthalten `[]`. Sichtbare Referenzkontakte umfassen 1–3 Punkte im Originalcrop; `FOUND` umfasst 1–16 Kandidaten, andere Vorhersagezustände `[]`. Die Vorhersage benötigt zusätzlich `model_sha256`; `evaluate --model <Projektdatei>` prüft deren Bytes. Die vorhandene Sequenz-/Planprüfung bleibt obligatorisch. Eine Modellprüfsumme beweist nicht, dass genau dieses Modell die Vorhersagen erzeugte. Schema 1 bleibt unverändert nutzbar.

Zuordnung: maximale Anzahl eindeutiger Paare innerhalb der vorab erklärten Pixeltoleranz, danach minimale Gesamtdistanz, bei Gleichstand stabile Indexreihenfolge. Unmatched Ground Truth, überschüssige Punkte, negative Übergänge, unbekannte Übergänge und fehlende Vorhersagen werden getrennt gezählt. Die Standardauswertung misst in Pixeln. Gemischte Sichtbarkeitszustände innerhalb eines Übergangs sowie Box-/Masken-/Heatmap-Adapter bleiben offen.

`python tools/contact_split.py --manifest <datei.json> --output <neuer Bericht.json>` prüft deklarierte Split-Zuordnungen an vorhandenen Diagnose-Sequenzen. Schema: `{"schema":1,"kind":"contact-diagnostic-splits","sequences":[{"sequence":"sequence-UUID","sequence_sha256":"<Hash der sequence manifest.json>","split":"validation","groups":{"source":"s1","session":"ss1","room":"r1","board":"b1","device":"d1","throw":"t1","turn":"u1"}}]}`. Pfade relativ zum Split-Manifest. Splits: train, validation, calibration, blind. Identische Bildbytes oder gleiche deklarierte Identitäten über verschiedene Splits sperren. Identitäten sind deklarativ; Near-Duplicate-Erkennung, vollständige Video-Abstammung, unabhängige Annotation und Daten-/Trainingsfreigabe fehlen. Schema-1-Diagnosedaten bleiben ausdrücklich nicht zum Training freigegeben; auch die Bezeichnung `train` ändert das nicht.

## Abdeckung und optionaler Wertungsfeldvergleich

`decision_coverage` zählt abschließend bewertete Vorhersagen für sichtbare oder eindeutig negative Bildpaare. Fehlende Ausgaben und ausdrücklich unsichere Ausgaben stehen in eigenen Zählern. Ein falsches Ergebnis zählt als abgegebene Entscheidung. Die Trefferstatistik bewertet seine Richtigkeit separat. Ohne auswertbares Bildpaar ist der Abdeckungsanteil `null`.

`evaluate --board-reference <Datei> --board-reference-sha256 <SHA-256>` ergänzt bei Schema 2 den Millimeterfehler und den Vergleich der projizierten Wertungsfelder. Die Referenzdatei hat `schema: 1` und `kind: contact-board-reference`. `plan_sha256`, `capture_id`, `image_sha256` und `coordinate_space` binden die Markierungen an das erste ursprüngliche, ungedrehte Bild. `reviewer_id` und `annotation_origin` erfassen die Herkunft. Die prüfende Person trägt `double_outer_radius_mm` und `normalized_radii` mit den Schlüsseln `bull_inner`, `bull_outer`, `treble_inner`, `treble_outer`, `double_inner` und `double_outer` ein. Der äußere Doppelring ist auf 1 normiert. `points` enthält die vier Punkte `D20_OUTER`, `D6_OUTER`, `D3_OUTER`, `D11_OUTER` und `BULL_CENTER` im Rohbild.

Der Vergleich nutzt die vorab in Pixeln gebildeten Paare. `projected_board_metrics` weist geometrisch projizierbare Paare, Millimeterfehler und Übereinstimmung der Wertungsfelder aus. Die Metrik hängt von den angegebenen Landmarken und der gemessenen Scheibengröße ab. Unabhängige reale Trefferlabels und Gerätetests bleiben Teil der Freigabe.
