# DartVision NEO: schneller zu einer belastbaren Erkennung

**Recherchezeitpunkt:** 27.11.2026, 18:24 Uhr (Europe/Berlin)

## Was der vorliegende Stand belegt

Ich konnte hier die hochgeladene `hhhh.txt` prüfen, aber nicht den eigentlichen Projektordner, die APK oder die darin genannten Fotos und Messdateien. Die Aussagen zum Projekt sind deshalb eine Prüfung des übermittelten Verlaufs, kein neuer Build oder unabhängiger Test.

Laut jüngstem Stand im Text ist die Android-App weit genug für signierte Debug-Builds und reproduzierbare Tests: dokumentiert sind 193 JVM-Tests, 23 gezielte Android-Regressionstests und 32 statische Prüfungen. Die jüngsten Experimente liefern aber noch **keine neu bestätigte Dartboard-Orientierung**. Ein größerer Radius erhöhte bei einem Foto die gefundenen Zahlenfenster von 11 auf 14, erfüllte aber die Verteilungsprüfung nicht; auf 60 protokollierten Bildauswertungen blieb das Produktergebnis unverändert. Der nächste notierte Versuch ist Zeichenerkennung ohne vorausgesetzte Zahlenschiene. Der Text enthält zwar den Befehl, der das Ergebnis dieser Ziffern-Messung ausgibt, aber nicht dessen Ausgabe. Dieses jüngste Ergebnis kann ich daher nicht verifizieren. Im dokumentierten Status stehen außerdem Marktfreigabe **ROT**, formale Abnahme **0/42** und Release-Candidate-Gates **0/24**.

## Empfehlung: nicht „die ganze App trainieren“

Der kürzeste belastbare Weg ist **hybrid**: die Dartboard-Geometrie und Punkteberechnung deterministisch lassen und nur die unsicheren Bildaufgaben mit einem kleinen, vortrainierten Modell unterstützen. Bei einer bekannten Scheibe kann eine Perspektivtransformation die vier sichtbaren Board-Ecken auf eine Normansicht abbilden; OpenCV stellt dafür unter anderem `getPerspectiveTransform` und `warpPerspective` bereit. Die Sektor- und Ringberechnung bleibt anschließend nachvollziehbar und testbar, statt einem Modell die Punkteentscheidung vollständig zu überlassen. [1]

Das Modell sollte zunächst nur eine klar abgegrenzte Aufgabe übernehmen, zum Beispiel Scheibenbereich und entscheidende Board-Punkte finden oder den Dart beziehungsweise seine Spitze lokalisieren. Für die Zahlenerkennung auf vier schwierigen Fotos ist ein generisches Objekterkennungsmodell nicht automatisch die Abkürzung: erst die bestehende Ziffern-Analyse auf den vier Fällen auswerten und Fehlerursachen trennen — zu wenig Pixel, Blendung, Unschärfe, Teilverdecken oder falsche Geometrie. Danach gezielt nur die fehlenden Fälle annotieren und einen kleinen Modellversuch als **separate Diagnose**, nicht als Release-Änderung, vergleichen.

## Schnellster Arbeitsplan

1. **Heute: vorhandene Experimente schließen.** Für `v5-v02-detached-digits-20261127` die fehlende `digits.json`/`comparison.log`-Ausgabe sichern und die Ziffern-Varianten anhand derselben Originalbilder bewerten. Den Radiusversuch nicht als Verbesserung übernehmen: der dokumentierte Lauf brachte mehr Kandidaten, aber keinen zusätzlichen sicheren Orientierungsnachweis. So wird kein Zeitbudget mit dem erneuten Test einer bereits widerlegten Stellschraube verbraucht.

2. **Einen kleinen, echten Prüfsatz aufbauen.** Fotos mit dem vorgesehenen physischen Kamerasetup erfassen: verschiedene Abstände und Winkel, Licht, Schatten, Reflexionen, Fokus/Bewegungsunschärfe sowie Dart-Ein- und -Austritte. Neben typischen Fällen gezielt die aktuellen Fehlfälle aufnehmen. In CVAT können Annotation und automatische beziehungsweise halbautomatische Annotation organisiert werden; lokal selbst gehostet bleibt eine Option, ohne einen Trainingsdienst vorauszusetzen. [2] Bilder aus derselben Aufnahme oder nahezu identische Videoframes müssen im selben Datensatz-Split bleiben, nicht teils im Training und teils im Test.

3. **Labels auf die Entscheidung ausrichten.** Für den Start reichen eng definierte Labels wie Board-Ecken/Boardbereich und Dartspitze; bei Bedarf kommen einzelne gut sichtbare Ziffern oder markante Drahtkreuzungen hinzu. Neben Bilddaten muss ein unabhängiger Sollwert stehen: Scheibenorientierung, Dartspitzenposition und daraus korrekter Sektor/Ring. Ein allgemeiner mAP-Wert allein beweist keine korrekte Punktebuchung. Die Google-Dokumentation empfiehlt für AutoML zwar ungefähr 1.000 Annotationen pro Klasse als Richtwert, betont aber vor allem, dass die Trainingsbilder den späteren Einsatzbedingungen entsprechen sollen. Das ist kein Mindestwert, der vor einem kleinen Machbarkeitstest erfüllt sein muss. [3]

4. **Eine kleine Vortrainings-Baseline messen, erst dann entscheiden.** Wenn die handgebaute Geometrie und Ziffernlogik mit dem erweiterten Prüfsatz weiter scheitern, einen leichten vortrainierten Detector/Keypoint-Ansatz gegen denselben Prüfsatz vergleichen. Trenne Training, Validierung und einen bis zum Ende unberührten Blindtest nach Aufnahme-Session beziehungsweise Setup. Bewertet werden müssen neben Laufzeit vor allem falsche automatische Wertungen, richtige Sektor-/Ring-Zuordnung und Fälle, in denen die App korrekt „unsicher“ meldet. Für einen Wohnzimmerautomaten sollte ein unsicherer Treffer verworfen oder zur Bestätigung gestellt werden, nicht stillschweigend gebucht werden.

5. **Android-Speed separat optimieren.** CameraX empfiehlt bei einer langsamen Analyse-Pipeline `STRATEGY_KEEP_ONLY_LATEST`, damit sich keine veralteten Frames aufstauen, und verlangt, jedes `ImageProxy` nach der Analyse wieder zu schließen. Das ist ein konkreter Low-Risk-Hebel für flüssigere Vorschau, unabhängig vom Training. [4] Danach das kleinere Modell auf einem echten Zielgerät messen. LiteRT bietet aktuelle Android-Runtimes; Google weist darauf hin, dass Quantisierung Speicher und Latenz senken kann, aber Genauigkeitsänderungen auf dem eigenen Datensatz geprüft werden müssen. [5] [6]

**Lizenzhinweis vor einem YOLO-Prototyp:** Ultralytics stellt die Community-Lizenz als AGPL-3.0 für Projekte dar, bei denen das gesamte Projekt entsprechend offengelegt werden kann; für proprietäre beziehungsweise kommerzielle Bereitstellung nennt die offizielle Lizenzseite eine Enterprise-Lizenz. Da hier keine kostenpflichtigen Dienste oder Werkzeuge gewünscht sind, sollte Ultralytics nicht ungeprüft zum Produktionsweg gemacht werden. Erst Projektlizenz und Offenlegungsvorgaben klären; für den ersten kostenlosen Nachweis kann die bestehende OpenCV-Pipeline weiterlaufen. [7]

## Abnahmekriterien, die den Fortschritt messbar machen

Ein Trainingslauf gilt nicht als „fertig“, nur weil eine APK baut oder die Trainingskurve sinkt. Vor einer Übernahme in die App sollte die neue Version gegenüber dem eingefrorenen Bestand dieselben Testbilder reproduzierbar auswerten, auf einem unabhängigen physischen Kamerasetup geprüft werden und pro Bild nachvollziehbare Messwerte ausgeben. Die wichtigste Zielgröße ist die **exakte Punktentscheidung** samt Fehlbuchungsrate und sicherer Enthaltung; zusätzlich werden Inferenzzeit und thermisches Verhalten auf dem Zieltelefon gemessen. Ultralytics’ Validierungswerkzeuge zeigen beispielhaft, dass ein Modell gegen zurückgehaltene Daten und mehrere Metriken geprüft werden sollte; die passenden produktnahen Dart-Metriken müssen hier jedoch eigens festgelegt werden. [8]

**Konkreter nächster Schritt:** erst die ausstehende Ziffern-Messausgabe des bestehenden Laufs sichern und beurteilen. Danach gezielt neue reale Aufnahmen der vier Fehlertypen beschaffen und einen kleinen, reproduzierbaren Vergleich aufbauen. Eine neue Modellarchitektur oder Voll-Neuschreibung wäre nach den vorliegenden Belegen derzeit ein langsamerer und riskanterer Weg.

## Quellen

[1]: https://docs.opencv.org/4.13.0/da/d54/group__imgproc__transform.html "OpenCV 4.13 geometric image transformations"
[2]: https://docs.cvat.ai/docs/annotation/auto-annotation/ "CVAT automatic and AI-assisted annotation"
[3]: https://docs.cloud.google.com/gemini-enterprise-agent-platform/machine-learning/image-data/object-detection/prepare-data "Google image object detection data preparation"
[4]: https://developer.android.com/media/camera/camerax/analyze "Android CameraX image analysis"
[5]: https://developers.google.com/edge/litert/android "Google AI Edge LiteRT for Android"
[6]: https://developers.google.com/edge/litert/quantization/model_optimization "Google AI Edge LiteRT model optimization"
[7]: https://www.ultralytics.com/license "Ultralytics licensing"
[8]: https://docs.ultralytics.com/modes/val/ "Ultralytics model validation"
