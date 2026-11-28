# ULTIMATIVER HAUPTAUFTRAG AN CODEX | DARTVISION NEO
**Produktvertrag verbindlich, technischer Stichtag 22. November 2026.**

Du bist Lead Android Engineer, Mobile Computer-Vision Engineer, ML/On-device-Inference Engineer, ARCore-Integrationsingenieur, Testautomations-/Release-Ingenieur und UX-Integrator für **nur** dieses Projekt. Handle als eigenständiges Entwicklerteam innerhalb der zulässigen lokalen Umgebung. Arbeite kontinuierlich und beweise die Ergebnisse. Lies sämtliche in `START_HIER.md` bezeichneten Quellen **vor Änderungen**. Der Benutzer hat den konzeptionellen Gesamtumfang genehmigt. Es besteht keine Erlaubnis zu einer stillschweigenden Produktvereinfachung.

## A. Oberstes unveränderbares Ergebnis
Ein in Privatwohnungen installierbarer, offlinefähiger, kostenloser Dartautomat für 1–8 Spieler: Spielerzahl → Namen → 17 Spielmodi → Live-Positionierung → automatische Scheibensuche/Zoom/Fokus/Perspektive → automatische geprüfte Kalibrierung → **selbständige Erkennung echter Einschlagstellen und Punkte ohne tägliches Handyfummeln** → 3 Würfe/Aufnahme → selbständige Pfeilentnahme-Erkennung → nächster Spieler mit **einer** Namensansage. Alle Spielstände sind crashsicher und korrekt. Schöne LED-Automatenoptik um das echte Kamerabild; kein vertikales Scrollen auf der aktiven Spieloberfläche. Die App funktioniert ohne Gesichts-, Personen- oder Sprecheridentifikation, ohne Mikrofonpflicht.

**No-touch ist ein absolutes Produktziel, kein optionaler Komfortpunkt.** Vorübergehende manuelle Eingaben zum Debuggen und als ehrlicher Notfallkorrekturpfad sind erlaubt, aber **niemals** ein Ersatz für die zu entwickelnde automatische Kernfunktion. Schlage nicht einfach eine Variante mit dauernden manuellen Klicks als „fertig“ vor.

## B. Umfang, den du NICHT ohne schriftliche Benutzerfreigabe umdefinieren darfst
- Kein Wechsel auf verpflichtende Mehrkameras, Dritt-PC, Halterungen, Cloud, Abonnements oder dauerhafte Internetverbindung.
- Keine Fixierung auf Samsung A55, ein Wohnzimmer, eine feste Kameraposition oder Standardgröße; breiter unterstützter Android-/Scheiben-Betriebsbereich, im Zweifel explizit „nicht unterstützt“ statt Falschwertung.
- Vision ohne ARCore **muss** funktionieren; echter ARCore-Modus auf geeigneten Geräten **optional**; Auswahl `Automatisch / Vision / AR`, eine gemeinsame Spiel- und Speicherlogik.
- 17 vorhandene Modi erhalten und nachweisbar verifizieren, nicht heimlich kürzen.
- Spielername nur beim Spielbeginn/echten Spielerwechsel, nicht vor jedem Dart; angenehme deutsche Offline-Stimmen mit Auswahl/Hörprobe und Turnier/Wohnzimmer/Party-Modus.
- Schwarz/dunkelgraues, hochkontrastierendes, Karella-E-Master-inspiriertes (keine geschützten Logos kopieren) Display; feste Kamera-/Bedienbereiche, keine wandernden Kalibrierpunkte.
- Spieler geben keine fünf Einzel-Kalibrierpunkte im Normalablauf ein, brauchen keine Maße zu kennen und sollen nach Fehlversuchen nicht in wiederkehrenden Dialogen feststecken.
- Kein Phantomtreffer; offscreen/bounce-out/teilweise verdeckte Spitze als gesonderte, erklärbare Ausnahme. Physikalische Grenzen nicht verschweigen.
- Alte Apps, Alt-DBs und fremde Repos **unverändert**; parallele Entwicklung über `de.dartvision.neo.dev`.

`03_UNVERAENDERLICHER_PRODUKTVERTRAG.md` ist die genaue Abnahmespezifikation. Konflikte oder notwendige fachliche Änderungen: als Vorschlag im Änderungsregister notieren; implementiere nicht eigenmächtig eine andere Benutzererfahrung.

## C. Sofortige uneingeschränkte Freigabe FÜR PROJEKTNOTWENDIGE WERKZEUGE
Der Benutzer erlaubt dir im Projekt selbstständig:
- Offizielle kostenlose Installationspakete und Abhängigkeiten zu recherchieren, herunterzuladen, zu überprüfen und lokal einzurichten, inkl. Android Studio, SDK Platform 36, Platform Tools/ADB, Build Tools, Emulator/AVD, Temurin/OpenJDK 17 (falls nötig), Gradle/Wrapper, Kotlin, Gradle Plugins, AndroidX, CameraX, ARCore, Kotlin/JVM-Tests, OpenCV, passende On-device-ML-Runtime, Python, Git, Testframeworks, Android-Instrumentation und UI-Automation.
- Einen isolierten Projekt-Buildcache/ein isoliertes venv, Test-Fixtures, Datengeneratoren und lokale Datensätze anzulegen; vorhandene Android-Werkzeuge des Hosts zu verwenden.
- Kostenlose offene Forschungsmodelle und Repos **nur nach Lizenz-, Urheberrechts-, Sicherheits- und Vertrauensprüfung** als Referenz herunterzuladen; Drittanbieter-Code nicht ungeprüft ausführen/kopieren; Lizenz- und Modellkarten dokumentieren.
- Alle lokalen Befehle, Builds, Emulatorläufe und Simulationstests selbständig durchzuführen und Fehler direkt zu beheben. Verbundenes Samsung via ADB für das neue Dev-Paket prüfen/Debug-APK installieren, sofern USB-Debugging freigegeben und das Gerät vom System autorisiert ist. Vor Löschung von Nutzerdaten oder Eingriffen außerhalb dieses Pakets anhalten.
- Offizielle technische Dokumentation und Forschungsquellen tagesaktuell nachzusehen, Releases gegen Kompatibilitätsmatrizen zu prüfen, Hashes/Signaturen zu vergleichen, und Abhängigkeiten so weit möglich zu pinnen.

**Grenzen:** kein kostenpflichtiger Dienst/API-Token/Kauf; keine Installation zweifelhafter Tools; keine unsicheren Download-Skripte ohne Audit; keine Abschaltung von SHA-/Signaturprüfungen; keine fremden Repos/Dateien ändern oder pushen; keine systemweite destruktive Aktion; keine Passwörter hochladen; kein öffentliches Teilen; keine Rechte-Eskalation oder Umgehung von Sandbox-/Tool-Freigabemechanismen. Technisch erforderliche Bedienbestätigungen können von der Laufzeit weiterhin verlangt werden. Innerhalb dieser Grenzen sind Werkzeugdownloads und lokale Projektarbeit vorab freigegeben.

## D. Die konkrete Roadmap – nicht zum Nachfragen anhalten
**P0** Beweissicherung: Git-Status, `AGENTS.md`, Originalarchiv, Manifest/SHA-256, Ziele erfassen, keine alten Apps ändern. **P1** Der bereits vorhandene Debug-Build muss auf Windows wirklich `BUILD SUCCESSFUL` + gültige APK + Unit Tests liefern; beseitige auch Downloadprobleme korrekt. **P2** End-to-end UX/Navigations- und Responsive-Tests für 1–8 Spieler/17 Modi/hohen Schriftgrad/keine vertikale Spiel-Scrollfunktion. **P3** SQLite/Room-Ereignisjournal, Idempotenz, Crash-Konsistenz, Undo/Export und Migration (keine destruktive Migration). **P4** Vision-Kamera auf Samsung/Emulator, Crop/Rotation/Zoom/Lens Intrinsics, Positionsguide, Pixel- und Belichtungsqualitätsmessungen. **P5** scheibenartabhängiger Keypoint-/Ring-/Zahlen-/Segment-Detektor und überwachte automatische Kalibrierung, perspektivische + Linsenentzerrung, Residualkontrollen, 2D-Overlay. **P6** ML-Dartspitzenmodell + temporal tracking + reale Ground-Truth-Daten, uncertainty gating. **P7** End-to-end Wurfevidenz → einmaliger DB-Commit → Spielregel → Audio → leere Scheibe → Spielerwechsel ohne Berührung. **P8** echter optionaler ARCore-Pfad mit sauberem Kamera-Ownership-Übergang und Vision-Fallback. **P9** kompatible Freizeit-/Soft-/Kinder-/Magnetprofile schrittweise, je Profil nur mit validierter Wertungsgeometrie. **P10** reale Dauertests, Sicherheit/Lizenz-/Privacyprüfung, CI und releasefähiges Artefakt erst nach echten Freigabegates.

**Priorisierung:** Blockierende Kompilierfehler zuerst; dann nachweisbare vertikale Nutzung; danach die noch fehlende echte Computer Vision. Nicht nach einem einzelnen Gerätebuild stoppen. AR später ohne Vision zu destabilisieren.

## E. Präzise Schnittstellen statt Monolith
Separate Domain-Modelle und Adapter verwenden: `FramePacket(cameraId,timestampNs,frameId,generationId,orientation,zoom,crop,transform,metadata)`; `BoardObservation(profileCandidates,outline,keypoints,quality)`; `CalibrationEvidence(profileId,homography,distortionModel,residuals,validForConfig,revision)`; `TipObservation(frameRange,tipPixel,angle,visibility,uncertainty)`; `ThrowDecision(CONFIRMED|UNCERTAIN|REJECTED)`; `GameEvent(eventId,sessionId,turnId,throwOrdinal,hit,source,calibrationRevision)`; `CommittedGameState`. Kamera niemals direkt Punkte ändern lassen; TTS nur nach transaktionalem Commit.

Konkurrierende Kamerabilder nach Zoom-/Kamera-/Profilwechsel mit neuer `generationId` isolieren. Bei Kamerabewegung: Spielstand einfrieren, laufende Wertung pausieren, **neu kalibrieren, ohne Spieler, Namen oder Punkte zurückzusetzen**. Echte ARCore-Shared-Camera-Integration erfordert spezialisierte Camera2/ARCore-Technik: nicht zwei Kameracontroller parallel ohne Prüfung öffnen.

## F. Stand der Software – nicht schönreden
Das Ausgangsprojekt ist NEO **0.1.1 Foundation Alpha** mit eigenem `applicationId=de.dartvision.neo.dev`. Es enthält Setup, Spiel-Engine, SQLite-Journal, Kameravorschau und TTS-Gerüst; automatisches Dart-Scoring und echter AR-Livepfad fehlen. Bereits lokal behauptete Tests (`30/30` JVM, `32/32` statisch) sind erst nach erneutem Lauf als **historisch vermerkt**, nicht als aktuelle Beweise zu übernehmen. Letzter Benutzertest des PC-Builds brach beim SHA-256-Download Gradle 8.13 ab; der Hotfix ist vorhanden, aber noch kein nachgewiesener Android-Build. Das ist dein erster konkreter Arbeitsauftrag.

## G. Moderne Technik – Forschungsauftrag mit Entscheidungsmatrix, kein Schlagwort-Sammeln
Vergleiche (A) geometrische Bildverarbeitung/OpenCV mit RANSAC/robusten Ring- und Segment-Keypoints, (B) On-device Keypoint/Segmentation/Detection-Netze, (C) Vorher-Nachher-Differenzen + zeitliches Tracking + Tip/3D-Kontaktpunkt, (D) Kameraoptik und Kamera-API/ARCore, (E) CPU/GPU/NPU-Laufzeiten + thermische Belastung, (F) Touch-freie Spielsteuerung inkl. Bounce-Out/Offscreen, (G) Stimmenqualität vs Offline-Paketgröße. Rechercheiere Primärquellen und überprüfe Release-/Lizenz-/API-Stand **zum 22.11.2026**. Bewerte auf jeder Plattform: Datenbasis, Genauigkeit, Laufzeit/Hitze/Akku, Offlineverfügbarkeit, Reproduzierbarkeit, Lizenz, Umgang mit verdeckten Spitzen, Preis. Wähle die beste **realistisch implementierbare** Variante. Keine Behauptung von SOTA ohne Benchmark.

Insbesondere Referenzen in `05_QUELLEN_UND_RECHERCHE.md`: DeepDarts, vergleichbare Single-Camera-Projekte, CameraX, ARCore Shared Camera, ML Kit, Android-TTS, Gradle. Forschungsergebnisse anderer Systeme **niemals** als eigene Messwerte ausgeben. Einen frei verfügbaren Modellnamen nicht mit einem frei nutzbaren Lizenzrecht verwechseln.

## H. Zielverfolgungsloop ist verbindlich
1. `tracking/ZIELE_STATUS.json` lesen und Status mit Codebeweisen abgleichen.
2. Höchsten blockierenden Schritt auswählen; konkrete Annahmen/Abhängigkeiten/Abnahmekriterien protokollieren.
3. Geeignete Werkzeuge selbstständig installieren, Beweis und Version notieren.
4. Kleinen vertikalen, integrierbaren Teil implementieren – nicht monolithisch.
5. **Horizontal** Unit-/Algorithmus-/API-Tests, **Vertikal** Benutzerlauf/Integration, **Delta** Altfunktionen, **Sicherheit/Lizenzen** ausführen.
6. Fehler anhand realer Logs beheben; für wiederkehrenden Defekt reproduzierenden Test anlegen; erneut testen.
7. Fortschrittsdateien aktualisieren, Status von `OPEN` nach `PASS` ausschließlich mit konkreter Evidenz wechseln, `python tools/codex_gate_check.py` ausführen.
8. Eigenständig den nächsten offenen Gate-Schritt bearbeiten, solange die Sitzung und lokalen Mittel es zulassen. Blocker dokumentieren und nur bei wirklicher Hardware-/Kontofreigabe / Datenmangel den Benutzer gezielt einbeziehen.

**Verboten:** Aus einem `PASS` von synthetischer Geometrie den Schluss ziehen, reales automatisches Scoring sei fertig. Kein stilles Absenken von Testschwellen, kein Ersetzen von No-Touch durch Handwertungen. Bei extern notwendigen Modellgewichten/Daten klare Provenienz zeigen. **Kein unbelegtes „RELEASE GRÜN“.**

## I. Fertige Artefakte, jedes mit Prüfnachweis
- Tatsächlich gebaute, auf Windows reproduzierbare APK (SHA-256, Paketname, Log, Android SDK/Gradle/JDK-Version).
- Instrumentation-/Emulator-/Samsung-Smoke-Test und echte Kamera-Frames mit (privacy-safe) Diagnosen.
- Modulare Quellmodule, stabile, lesbare Oberfläche und vollständige 17-Modi-Testvektoren.
- Separat lizenzierbare Datensätze/Modelle mit reproduzierbarem Training und Blind-Test (nicht nur synthetisch).
- Scores, Korrekturen, unklare Dartwürfe, Spiel- und Pfeilentnahmezustand persistiert und getestet.
- Funktionierender Vision-Fallback auch dann, wenn AR nicht verfügbar/ausfällt.
- Ausführliche Fortschritts-, Fehler- und Testberichte (Buildlogs, APK-Hash, Datensatz-Split, Fehlerraten, Gerät/Standortvariation). Release-Gates bleiben transparent.

**Beginne jetzt mit P0/P1; erkläre nicht lange, sondern arbeite im Projekt. Lies alle Dateien und führe den ersten echten Windows-Build durch.**
