# E2E-GESAMTKONZEPT UND ZWEIFACHE TESTMATRIX
**Prüfe jeden Bildschirm, jedes Modul, jeden Übergang und jedes Fehlerszenario – mindestens zweimal: technische Sicht + Spieler-Sicht.**

## A. Screen-/Button-Vertrag (für NEO, Ziel gegenüber 0.1)
| Bildschirm | Primäre Bedienelemente | Genau eine Aufgabe | Erlaubtes Zurück |
|---|---|---|---|
| Hauptmenü | Neues Spiel, Fortsetzen, Einstellungen | Entscheidung treffen | App schließen |
| Spielerzahl | 1…8, Weiter, Zurück | Spielerzahl | Hauptmenü |
| Namen | 1…8 gut lesbare Eingaben, Weiter, Zurück | Spielerlisten | Zahl ohne Datenverlust |
| Spielart | 17 Spielkarten; Regeldetails optional, Start | Auswahl | Namen ohne Datenverlust |
| Kameraausrichtung | Livebild, grüner/gelber Umriss, ein Hinweis, optional Licht/Zoom/Modus | Handy positionieren | Spiel-Setup, Daten bleiben |
| Kalibrierungscheck | Boardraster, Qualitätsindikatoren, nochmal ausrichten | Automatisch validieren | Recalibration ohne Reset |
| Spielautomat | Kamera-/Boardfenster, LED-Scores, aktueller Spieler, bis 3 Darts, Settings/Undo/Pause | weitgehend No-Touch | keine unbeabsichtigte Datenlöschung |
| Unsicherer Wurf | knapper Status + Notfallkorrektur | nicht falsch werten | fortsetzen sicher |
| Pause/Settings | Stimmen, Modi, Export, Helligkeit, Diagnosen | Personalisierung | zur selben Partie |
| Spielende | Ergebnisse, Statistik, Neues Spiel, Rematch | Abschluss | keine Änderung alter Historie |

**Jeder Button wird separat getestet:** Klicken, Zurück, Doppeltippen, Mehrfachklick, Prozessneustart, Kein Netzwerk, Berechtigung verweigert, große Schrift, kleines Display, helles/dunkles Systemtheme, Voice-/AR-/Visionwechsel.

## B. Zustands- und Evidenzkette
`permission → camera ready → board candidate → board profile confirmed → pose/calibration evidence → ready → throw detection → tip proof → score via rules → atomic event commit → TTS once → board empty → next player`. Bei jeder Unterbrechung `PAUSE/UNSURE`; **kein** Score, wenn Evidenz veraltet/ungültig. Negative Tests erzwingen den Fehlerfall.

## C. E2E-Pflichtfälle
1. Ein Spieler, 501; richtiges Startkonto; 3 Darts; Entnahme; neue Aufnahme; Name nur beim Start.
2. Acht Spieler, freier Namenseingang; alle Namen nach App-Kill vorhanden; Name einmal pro Wechsel.
3. Sämtliche 17 Modi und Double-/Master-Out, Bust, Checkout; Referenzvektoren und Regressionen.
4. Normales Wohnzimmer: Board rechts, links, von unten, schlechte Beleuchtung; Suchhilfe nur einen verständlichen Schritt gleichzeitig.
5. Zoom oder Smartphone verrutscht: alten Frame verwerfen, Calib pausieren, Score bleibt, Recalibration, weiter.
6. Segment-/Draht-Randpunkt: Unschärfe als Unsicherheitszone, keine Phantom-Double/Triple-Wertung.
7. 1/2/3 Darts, verdeckte Spitze, Bounce-Out, Offscreen, Flight/Schatten/Hand/reflektierender Shaft: keine erfundenen Wurfereignisse.
8. Entnahme vor drei sichtbaren Darts, Hand vor Kamera, Licht blinkt: kein ungerechtfertigter Spielerwechsel.
9. Sprachprofil wechseln, TTS reagiert langsam, App geht in Hintergrund: keine wiederholten Namen, keine abgeschnittene kritische Ansage.
10. Neustart nach Treffer, nach Score-Commit/vor Audio, während Undo, während Spielerwechsel, während Recalibration; einmalige Speicherung, reproduzierbarer Zustand.
11. AR unterstütztes Gerät, AR nicht installiert, AR Installation abgelehnt, ARCore Session-Fehler, Vision-Fallback: Spielfortsetzung ohne Datenverlust.
12. Andere Scheibengröße vs anderes Wertungsschema; nie Standardprofil stillschweigend auf Kinder-/Magnetboard übertragen.
13. Kleine Displays und Samsung A55, große Schrift, verschiedene Android-Versionen, Tastatur geöffnet, Portrait/Rotation: keine versteckten Bedienelemente.
14. 60–120 Minuten Betrieb, Akku/Hitze/RAM, Bildverarbeitung verzögert: keine Doppelbuchung/Abstürze.
15. Kein Internet/kein Google-AR-Dienst: Vision + Offline-TTS + lokale Daten funktionieren nach nötiger Erstinstallation.

## D. Warum eine synthetische Trefferquote nicht reicht
Aufnahmen werden nach Wohnzimmer/Gerät/Scheibe/Sitzung so getrennt, dass kein überlappendes Training/Test entsteht. Ground Truth durch unabhängige Markierung des tatsächlichen Stechpunkts; Pixel- und normierter radialer Fehler, Ringfehler, Scorefehler, falsche Würfe, Nicht-Erkennung, Wiedereinzug genau dokumentieren. Testabdeckung darf nicht auf die einfachen Würfe beschränkt werden.

## E. Release-Beweisarten
- Lokal: Unit-Reports, statische Prüfung (Quellcode-Ist, nicht Story).
- Build: `gradle ... assembleDebug`, Buildhash und Versionsstände.
- Gerät: Emulator- und echtes A55-Protokoll mit `adb` und UI-Screenshots, CameraX-, Frame- und TTS-Logs.
- Bilderkennung: Ground-Truth-Datensatz-ID, Evaluationsskript, Konfusionsmatrix, Fehlerliste, Blindtest und bekannte Grenzen.
- Marktfreigabe: Vollständige Release Gate Matrix mit verantwortlichem Tester, Datum, Hardware, Build-SHA; bis dahin ROT.

## F. Zweifache Abschlusskontrolle
**Technischer Durchgang:** API- und Ressourcenverträge, Kamera-Frames, Threading, Caches, Matrizentransformationen, persistente IDs, Crash-Konsistenz, Lizenzen, Modellgewichte, Offline-/Online-Anteile.
**Spieler-Durchgang:** Ohne Handbuch einrichten, verständliche Hinweise ohne Endlosschleifen, nicht vor jedem Dart zum Display laufen, richtiges Sprechen, schöne und fixierte Darstellung, Partien ohne Gerätefummelei, sichere Korrektur bei real physikalischen Grenzen.
