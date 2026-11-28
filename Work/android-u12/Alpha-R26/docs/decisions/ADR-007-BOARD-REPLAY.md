# ADR007 – Board-Annotation und unabhängige Replay-Auswertung

Begonnen22.11., überprüft23.11.2026. Produktvertrag und autonomes Ziel unverändert. G11 bleibt ACTIVE; reale Detector-/Kalibrierungsvalidierung bleibt offen.

## Entscheidung und Primärquellen

Vor einem Detector braucht NEO eine prüfbare Verbindung von Bild, Kamerakonfiguration, Soll-Annotation und Vorhersage. Diagnose-Captures aus ADR006 bleiben unverändert. Ein separates Schema1-Annotationsfile referenziert Bild-SHA und vollständigen Manifest-SHA; das Dataset referenziert wiederum den SHA jedes Annotationsfiles. Vorhersagen referenzieren Dataset-/Bild-/Manifest-SHA. Damit ändern sich die Bindungen auch bei geänderten Sollpunkten oder Schwellen, nicht nur bei Pixeländerungen. Ein real fehlgeschlagener Manipulationstest hat eine zunächst fehlende Annotationsbindung aufgedeckt; vor Abschluss repariert und retestet.

[CameraX Transform output](https://developer.android.com/media/camera/camerax/transform-output) trennt Buffer und Transformation. Deshalb verwendet der Austausch ausschließlich unrotierte Buffer-Kantenkoordinaten und den expliziten Crop. Die App-Vorschau darf keine stillschweigende zweite Koordinatenbasis liefern. Pixelzentren liegen bei x+0,5/y+0,5. Rotation bleibt Metadatum; keine automatische Rotation der Annotation.

[scikit-learn: gruppierte Kreuzvalidierung](https://scikit-learn.org/stable/modules/cross_validation.html#cross-validation-iterators-for-grouped-data) beschreibt abhängige Stichprobengruppen und deren Trennung. NEO weist gleiche Raum-, Kamera-/Geräte-, physische Board-, Capture-Sitzungsgruppen und identische Bildhashes über train/validation/test hinweg zurück. IDs müssen die tatsächliche gemeinsame Herkunft beschreiben; neue UUIDs pro Bild schaffen keine Unabhängigkeit. Der eigene Generator hält alle verwandten synthetischen Szenen in derselben Familie. Das ist keine reale unabhängige Testpopulation.

[COCO-Keypoint-Auswerter, Originalprojekt](https://github.com/cocodataset/cocoapi/blob/master/PythonAPI/pycocotools/cocoeval.py) ist eine Primärreferenz für getrennte Erkennung-/Keypoint-Auswertung und sichtbarkeitsabhängige Vergleiche. NEO kopiert keinen Code und behauptet keine COCO-AP/OKS. Der hier definierte kleine Diagnosevertrag liefert explizite Box-IoU-, Pixelabstands- und Abdeckungszähler. Vorläufige2px/0,5-IoU sind ausschließlich vorab deklarierte Fixture-Schwellen, keine Freigabeschwellen für reale Wertung.

Keine Pakete, Modelle oder fremden Bilder installiert/heruntergeladen. Python-Standardbibliothek, eigener Renderer/Prüfer; öffentlich zugängliche Dokumentation als Referenz.

## Verhalten und Nachweise

PRESENT, ABSENT und UNASSESSABLE bleiben getrennt. Fünf benannte Landmarken haben sichtbare, verdeckte oder außerhalb liegende Zustände. Unsichtbare Punkte bekommen keine geratenen Koordinaten. Fehlende Vorhersagen bleiben im Nenner; falsche Position auf positivem Bild zählt als FP und FN. Vollständige Geometrie verlangt alle fünf sichtbaren passenden Punkte und ein passendes bekanntes Profil-Label. Ein Label ist noch keine geometrische Profilfreigabe. Nicht beurteilbare Fälle, Abstentionen und fehlende Punkte werden separat gezählt. RMSE ist ausdrücklich nur für tatsächlich verglichene Punkte; die Punkt-Erfolgsfraktion verwendet dagegen alle sichtbaren Sollpunkte. Quellenarten werden nie in gemeinsame Leistungszahlen gepoolt.

Ergebnis COMPUTED bedeutet nur berechnet. Schema1 liefert immer UNREVIEWED, real_validation_ready=false und scoring_validated=false. Keine Punktebuchung, kein Game-/Kameraadapter und kein Training. Ein tatsächlicher BoardDetector, geklärte Datenrechte/Annotationsprüfung, Unsicherheitskalibrierung, reale unabhängige Räume/Geräte und zeitliche Wurf-Replays benötigen eigene weitere Schritte.

`tools/board_replay.py`, `tools/test_board_replay.py`, `tools/make_board_replay_fixture.py`; Format in docs/BOARD_REPLAY_FORMAT.md. Endgültige Belege: evidence/2026-11-22/board-replay-cycle/verified und final-python-tests.txt.24 Python-Tests PASS (18 neue Replay-,6 bestehende Capture-Fälle). Eigene frontale/perspektivische/abgeschnittene/negative Raster sowie das visuell geprüfte virtuelle Farbmuster getestet. Oracle-/Fehlervorhersagen testen den Prüfer, keine Detector-Leistung. Historische Zwischenläufe bleiben als solche erhalten.

## Grenzen und nächster Schritt

Die synthetischen Boards haben keine Ziffern; ihre beschrifteten Achsen stammen aus Rendererwissen. Ein Detector darf daraus keine beobachtete D20-Orientierung oder Wertung ableiten. Die Zählung von Board-Kandidaten und die Erkennung von Sektororientierung sind getrennte Probleme. Vollständige physische Kalibrierung braucht mehr als fünf passende Testpunkte, unter anderem unabhängige Residuen, Linsen-/Bewegungsprüfung und tatsächliche Profilvalidierung. Nächster Schritt: echter pixelbasierter Kandidatenpfad mit explizit unbekannter Orientierung und sicherer Ablehnung, anhand dieser Replays testen, danach reale lizenzgeklärte Daten einbeziehen.
