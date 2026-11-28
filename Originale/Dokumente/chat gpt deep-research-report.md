# Weltweite Daten- und Forschungsbasis für das KI-Training von DartVision NEO

## App-Bezug und Auswahlmaßstab

Diese Recherche ist auf **DartVision NEO** zugeschnitten, nicht auf allgemeine Bilderkennung. Aus dem vorhandenen Projektkontext ergibt sich als unveränderter Kern ein möglichst berührungsfreier, offlinefähiger Dartautomat für klassische 20-Segment-Steeldartscheiben, mit automatischer Scheibensuche, Kalibrierung, Erkennung der Dartspitze, evidenzbasierter Trefferwertung und später autonomem Spielablauf; Sonder-, Kinder- und alternative Zielscheibenprofile wurden aus dem aktuellen Umfang entfernt. Der derzeitige Vision-Stand arbeitet bereits mit OpenCV und geometrischen Kandidaten, während Orientierung, belastbare Kalibrierung und reale unabhängige Bildnachweise noch zentrale offene Punkte sind. fileciteturn1file3

Für die Trainingsdaten bedeutet das: Der höchste Wert entsteht nicht durch möglichst viele beliebige Dartbilder, sondern durch eine Kombination aus **Board-Geometrie**, **Kalibrier-Keypoints**, **Dartspitzen**, **leeren Boards**, **sequenziellen Würfen**, **Take-out-/Hand-Szenen**, **Perspektivwechseln**, **verschiedenen Standardboards**, **Licht-/Schatten-/Unschärfevarianten** und sauber getrennten Negativfällen. Genau diese Mischung deckt kein einzelner öffentlich auffindbarer Datensatz vollständig ab. Der derzeit stärkste frei identifizierbare Einzelbestand für die Anforderungen von DartVision NEO ist `dartscribe`; DeepDarts bleibt wissenschaftlich extrem wichtig, ist wegen seiner ungeklärten Wiederverwendungslizenz aber kein sauberer kommerzieller Trainingsgrundstock. citeturn254150search3turn336722search3turn336722search0

Die folgende Einstufung verwendet **VERIFIZIERT** nur dort, wo Primärquelle, Umfang oder Lizenz direkt nachvollziehbar waren. **UNKLAR** bedeutet nicht automatisch „verboten“, sondern: Für ein kommerziell vertriebenes Modell sollte Codex das Material bis zur Rechteklärung nicht in den freigegebenen Trainingskorpus übernehmen. Bei Bildsammlungen gilt zusätzlich, dass eine Plattform-Lizenzangabe allein nicht zwingend beweist, dass der Uploader alle Rechte an jedem hochgeladenen Foto besaß.

## Priorisierte Trainingsdatensätze

| Priorität | Datensatz | Für DartVision NEO relevante Inhalte | Umfang / Format / Annotation | Lizenz und kommerzielles Training | Primärquellen |
|---|---|---|---|---|---|
| **P0** | **dartscribe** | Nahezu ideal für Board-Kalibrierung, Orientierung, Dartspitze, zeitliche Zustandsänderungen, Take-out und Multi-Camera-Lernen. Besonders wertvoll für den geplanten personarmen bzw. personenfreien Board-Workflow. | **6.904 Datensätze, 1,52 GB**. JPG + YAML. Jedes Bild besitzt **81 Boardpunkte**: Bull plus 80 Drahtkreuzungen. Bei Throw-Sequenzen existieren leeres Board, Bilder nach Dart 1/2/3 sowie Take-out-Bilder; YAML enthält Boardmaße, Kameraauflösung, Boardpunkte sowie Dart-Segment, Multiplikator und Boardposition. citeturn336722search4turn254150search3 | **CC BY-SA 4.0, verifiziert.** Die Lizenz erlaubt auch kommerzielle Nutzung, verlangt Attribution und für lizenzrechtlich relevante Bearbeitungen ShareAlike. Ob und in welchem Umfang daraus trainierte Gewichte als „Adapted Material“ gelten, sollte vor einem proprietären Release juristisch geprüft werden. citeturn164622search0turn164622search2 | Dataset: https://huggingface.co/datasets/geforcefan/dartscribe  Modellprojekt: https://huggingface.co/geforcefan/dartscribe |
| **P0/P1** | **DeepDarts D1/D2** | Fundamentale wissenschaftliche Referenz für Single-Camera-Scoring, vier Kalibrierpunkte und bis zu drei Dartspitzen. Sehr passend für perspektivische Homographie und Tip Detection. | Paper: zwei Datensätze mit insgesamt rund **16k Bildern**; D1 ungefähr 15k Smartphone-Frontansichten, D2 kleiner und mit variierenden Blickwinkeln. Das Paper berichtet 94,7 % korrekte Gesamtwertung auf D1 und 84,0 % auf D2. Der Originalcode arbeitet mit `labels.pkl`; das Repository bietet Rohbilder bzw. 800×800-Crops über IEEE DataPort an. citeturn336722search3turn336722search0 | **Lizenzstatus für kommerzielles Training UNKLAR.** Die öffentliche Verfügbarkeit ist belegt, aber daraus folgt keine kommerzielle Erlaubnis. Bis zur eindeutigen Lizenzklärung: nur Forschung, Vergleich und eventuell internes Experiment, **nicht** in den finalen kommerziellen Trainingskorpus. | Repo: https://github.com/wmcnally/deep-darts  Dataset: https://ieee-dataport.org/open-access/deepdarts-dataset  Paper: https://openaccess.thecvf.com/content/CVPR2021W/CVSports/papers/McNally_DeepDarts_Modeling_Keypoints_as_Objects_for_Automatic_Scorekeeping_in_Darts_CVPRW_2021_paper.pdf  arXiv: https://arxiv.org/abs/2105.09880 |
| **P1** | **Dartboard-Detection-Dataset / bhabha-kapil** | Große Menge gecroppter Dartboardbilder; nützlich für robuste Board-Präsenz-/Lokalisierungsmodelle und Vortraining eines Board-Encoders. | **16.050 Bilder, 7,21 GB, 800 px, ImageFolder, 51 Klassen** laut aktueller Dataset Card. Die Ordnernamen überschneiden sich erkennbar mit DeepDarts-Sessionnamen; deshalb **vor Nutzung deduplizieren und Provenienz klären**. citeturn254150search1 | Dataset Card nennt **MIT**. Das ist für Software eine permissive Lizenz, für fotografische Bildrechte aber ungewöhnlich. Deshalb: **Lizenzangabe verifiziert, Herkunft der Bilder nicht ausreichend geklärt**. Nicht automatisch als unabhängige 16k neue Bilder zählen. | https://huggingface.co/datasets/bhabha-kapil/Dartboard-Detection-Dataset |
| **P1** | **DartDetectionv2 / Jakubs Workspace** | Direkter Dart-Keypoint-/Dart-Detektionsbestand; geeignet zum Ergänzen der Tip-Detektion und für unabhängige Kameraoptiken. | **754 Bilder**, sechs Dataset-Versionen, Keypoint Detection, Klasse `dart`; Autor beschreibt einen kalibrierten Dartboard-Kontext. citeturn254150search4 | **CC BY 4.0, verifiziert.** Kommerzielle Nutzung und Bearbeitung sind erlaubt, wenn die Attribution eingehalten wird. citeturn164622search3turn254150search4 | https://universe.roboflow.com/jakubs-workspace-uj0wg/dartdetectionv2 |
| **P1** | **dartboard detection / darts-dmwtf** | Board-Keypoints; gut für Kalibrierpunkt-Generalisation und als zusätzliche Quelle gegen Overfitting auf DeepDarts-Geometrie. | Version 1 und 2 jeweils **500 Bilder**; v1: 350 Train, 100 Val, 50 Test; Auto-Orient, keine Augmentation. citeturn254150search5turn162258search6 | **CC BY 4.0, verifiziert.** Kommerzielle Verwendung möglich unter Attribution. citeturn164622search3 | Übersicht: https://universe.roboflow.com/darts-dmwtf/dartboard-detection  v1: https://universe.roboflow.com/darts-dmwtf/dartboard-detection/dataset/1  v2: https://universe.roboflow.com/darts-dmwtf/dartboard-detection/dataset/2 |
| **P1** | **Darts / hanfra-bghwindeck** | Zusätzliche Keypoint-Perspektiven für Board/Dart-Szenen; sinnvoll als unabhängige Domain-Erweiterung. | Roboflow führt den Bestand als Keypoint Detection; frühere Indexstände nennen rund **2.540 Bilder**. Der aktuelle Primärindex bestätigt Aufgabe und Lizenz, der genaue Versionsumfang sollte beim Import nochmals über die gewählte Dataset-Version fixiert werden. citeturn162258search8 | **CC BY 4.0, verifiziert.** Kommerzielle Verwendung grundsätzlich möglich mit Attribution. | https://universe.roboflow.com/hanfra-bghwindeck-de/darts-tbtzo |
| **P1/P2** | **DartsDataset / darts-jumhn** | Vier Board-Keypoints plus Dart-Tip, also sehr nahe am klassischen DeepDarts-Labelmodell; gut für unabhängige Zusatzdaten. | Keypoint Detection mit Klassen `dart-tip`, `keypoint-1` bis `keypoint-4`. citeturn162258search9turn162258search12 | **CC BY 4.0, verifiziert.** Provenienz jedes Bildes trotzdem beim Manifest-Import konservativ dokumentieren. | https://universe.roboflow.com/dartsdataset/darts-jumhn |
| **P1/P2** | **DartsAI / AutoDartApp** | Keypoint-Daten aus einem weiteren Dart-Auto-Scoring-Kontext; geeignet für Domain-Diversität. | Roboflow führt den Bestand als Dart-Keypoint-Dataset; exakte aktuelle Bildanzahl muss versionsbezogen über die Dataset-Dateien ermittelt werden. citeturn162258search15 | **CC BY 4.0, verifiziert auf Projektseite.** | https://universe.roboflow.com/autodartapp/dartsai |
| **P2** | **static_cali / Darts Yolo** | Speziell für statische Kalibrierung; potenziell nützlich für den Board-Lock vor der Treffererkennung. | Keypoint Detection, Dartboard-Kontext; Umfang sollte Codex bei konkreter Version über das Exportmanifest erfassen. citeturn162258search16 | **CC BY 4.0, verifiziert.** | https://universe.roboflow.com/darts-yolo/static_cali |
| **P2** | **dartboard_keypoints / darts-wocva** | Weitere Board-Keypoints, daher nützlich als Ergänzung gegen Kamera-/Board-Overfitting. | Keypoint-Detection-Dataset; aktuelle Projektseite weist Aufgabe und Lizenz aus. citeturn162258search10 | **CC BY 4.0, verifiziert.** | https://universe.roboflow.com/darts-wocva/dartboard_keypoints-qroqm |
| **P2** | **dartbuddy / JeffreyCs Workspace** | Board+Dart-Keypoints aus unabhängiger Quelle. | Roboflow-Keypoint-Projekt mit `board`/`dart`-Kontext. citeturn162258search11 | **CC BY 4.0, verifiziert.** | https://universe.roboflow.com/jeffreycs-workspace/dartbuddy |
| **P2** | **Dart Scoring / darts-ve7hv** | Direkter Scoring-Keypoint-Datensatz; als zusätzliche reale Streuung wertvoll. | Keypoint Detection, Board/Dart-Kontext. citeturn162258search13 | **CC BY 4.0, verifiziert.** | https://universe.roboflow.com/darts-ve7hv/dart-scoring-4nv0p |
| **P3** | **Dartboard / Mischlvisoin** | Miniaturbestand, höchstens Smoke-Test oder Schema-Test. | Nur **7 Bilder** in der indizierten Version. citeturn162258search14 | **CC BY 4.0.** | https://universe.roboflow.com/mischlvisoin/dartboard-8hrzq |

Die Roboflow-Sammlungen sind nicht einfach zusammenzuaddieren: dieselben oder abgeleitete Bilder können in mehreren Projekten erneut publiziert worden sein. Codex sollte deshalb perceptual hashes, Dateihashes, Sessionnamen und visuelle Near-Duplicate-Prüfung anwenden, bevor irgendeine Gesamtzahl als „unabhängige Trainingsbilder“ ausgewiesen wird.

Für DartVision NEO sind außerdem Bildtypen wichtig, die in klassischen statischen Scoring-Datasets unterrepräsentiert sind: **leeres Board vor dem Wurf, Bild unmittelbar nach jedem Wurf, Hand/Arm beim Herausziehen, Teilverdeckung durch vorhandene Darts, Reflexion, LED-Ring-Licht, Bewegungsunschärfe, starke Schrägsicht und Rückkehr zum unveränderten Boardzustand**. `dartscribe` ist unter den verifizierten Quellen besonders wertvoll, weil es genau solche sequenziellen Zustände strukturell abbildet. citeturn254150search3

Die folgenden Bilder sind **nur visuelle Beispiele für relevante Problemklassen und Open-Source-Systeme**, nicht automatisch freigegebene Trainingsbilder. Bildsuchtreffer dürfen nicht ohne separate Rechteprüfung in den Datensatz kopiert werden.

iturn385917image1turn385917image4turn385917image6turn385917image3

## Benchmarks, problematische Quellen und wissenschaftliche Referenzen

**ScoreLens Benchmark v3.1** ist als härterer, reproduzierbarer Validierungsbestand sehr interessant, sollte aber **nicht als sauberer Trainingsdatensatz** behandelt werden. Er enthält 8.373 Bilder in 47 Kategorien, darunter perspektivische Ansichten, Lichtstörungen, Unschärfe, Rauschen, aggressive JPEG-Kompression, geringe Auflösung, nahe Dartcluster und echte schwierige Würfe. Die YOLO-Labels kodieren Kalibrierpunkte und Dartspitze; zusätzlich existieren entzerrte Fassungen. Entscheidend ist jedoch die Herkunft: Ein großer Teil basiert auf 1.579 DeepDarts-Validierungsfotos, und 349 Bilder stammen aus AnyDarts, dessen Fotos laut eigener ScoreLens-Dokumentation **keine Lizenzangabe** besitzen. Daher ist ScoreLens hervorragend für eine **isolierte, niemals trainierte Testmenge**, aber nicht als freigegebene kommerzielle Trainingsquelle einzustufen. citeturn336722search5turn336722search6  
URL: https://huggingface.co/datasets/Bayernator/scorelens-benchmark-v3

**AnyDarts** ist technisch sehr nützlich als Vergleichsprojekt, unter anderem wegen separater Tests für frontale Ansichten, Verdeckung, wiederholte Blickwinkel, Randtreffer, volle Spiele, andere Darts und Smartphone-Aufnahmen. Die öffentliche Quelle lässt aber keine belastbare kommerzielle Bildlizenz erkennen; ScoreLens dokumentiert die AnyDarts-Fotos ausdrücklich als urheberrechtlich beim Autor verbleibend. Für DartVision NEO daher: **nur Benchmark/Analyse, kein kommerzielles Training ohne schriftliche Erlaubnis**. citeturn162258search42turn336722search6  
URL: https://github.com/rg3rber/AnyDarts

**Dart Sense** ist wissenschaftlich und technisch relevant, weil das Projekt vier Board-Kalibrierpunkte und Dartpositionen mit YOLOv8 erfasst und zusätzlich zu DeepDarts etwa 8.000 Bilder aus eigenen Aufnahmen und YouTube-Videos beschreibt. Genau diese Herkunft ist jedoch für ein kommerzielles Trainingsprojekt problematisch. Das Repository selbst ist unter **CC BY-NC 4.0** gestellt und bezeichnet die Nutzung ausdrücklich als nichtkommerziell; eine Issue zeigt außerdem, dass der Trainingsdatensatz nicht einfach als offener Download bereitgestellt wird. Damit ist Dart Sense als Architektur- und Literaturquelle wertvoll, aber **nicht für den kommerziellen DartVision-Trainingskorpus**. citeturn254150search2turn162258search0turn162258search1turn162258search19  
URLs: https://github.com/bnww/dart-sense  
Lizenz: https://github.com/bnww/dart-sense/blob/main/LICENSE.md

**DeepDarts** bleibt die wichtigste publizierte wissenschaftliche Basis. Das CVPRW-Paper formalisiert den Kern des Problems sehr passend: Dartspitzen und Board-Kalibrierpunkte werden gemeinsam als Objekte/Keypoints modelliert, anschließend wird die Boardebene geometrisch abgebildet und daraus der Score bestimmt. Die publizierten Resultate zeigen zugleich, warum DartVision NEO nicht nur mit frontalen Bildern trainieren darf: Im schwierigeren, winkelvariablen D2-Setup lagen die Fehler insbesondere bei Verdeckung und nicht erkannten Darts. citeturn336722search3turn254150search7  
Paper: https://openaccess.thecvf.com/content/CVPR2021W/CVSports/papers/McNally_DeepDarts_Modeling_Keypoints_as_Objects_for_Automatic_Scorekeeping_in_Darts_CVPRW_2021_paper.pdf  
DOI: https://doi.org/10.1109/CVPRW53098.2021.00512  
arXiv: https://arxiv.org/abs/2105.09880

Ein sehr nützlicher vorhandener Engineering-Adapter ist **DartsVision ML Training**. Das Projekt konvertiert DeepDarts explizit in mehrere YOLO11-Aufgaben: Board-Kalibrierung, Pose mit Board- und Dart-Keypoints sowie Dart-/Board-Bounding-Boxes. Es beschreibt außerdem TFLite-Exports für Android und damit einen direkten technischen Pfad für DartVision NEO. Wichtig: Die Konvertierung **heilt die ungelöste DeepDarts-Lizenz nicht**; sie ist eine Implementierungsreferenz, keine neue Rechtequelle. citeturn254150search0  
URL: https://github.com/ollikurki/darts-vision-ml

Für die geometrische Ground Truth sollte DartVision NEO nicht aus Bildern „lernen“, wie groß die Ringe theoretisch sind, sondern den offiziellen Dartboard-Standard als deterministische Geometrie im Scoring-Layer behalten. Das reduziert den ML-Auftrag auf visuelle Lokalisierung und verhindert, dass eine Netzvorhersage die offiziellen Ring-/Segmentgrenzen ersetzt. DeepDarts selbst verfolgt genau das Grundprinzip der Kalibrierung auf eine standardisierte Boardebene. citeturn336722search3

## Open-Source-Projekte, die Codex auswerten sollte

| Projekt | Relevanz für DartVision NEO | Lizenzstatus / Übernahmegrenze | Vollständige URL |
|---|---|---|---|
| **ThrowVision** | Sehr hohe Architektur-Relevanz: drei Kameras, Frame-Differencing, Zustände von Motion bis Takeout, Hand-Rejection, Tip Refinement, Homographie, Mehrkamera-Konsens und gespeicherte Review-Frames. Das sind direkt übertragbare Konzepte für eine robuste Zustandsmaschine und Evidenzspeicherung. citeturn336722search7turn921249search2 | **MIT, verifiziert.** Code darf auch kommerziell genutzt und modifiziert werden, wenn Copyright- und Lizenzhinweis erhalten bleiben. citeturn164622search6turn921249search2 | https://github.com/kashiwagiren/ThrowVision |
| **DartNet** | Sehr wertvoll für synthetische Trainingsdaten: Blender-basierter 3D-Generator, YOLO-Training, Video-/Impact-Erkennung. Für DartVision ist vor allem der Generator interessant, um Boardgröße, Kamera, Licht, Dartfarbe und Perspektive gezielt zu randomisieren. citeturn162258search2 | **MIT, verifiziert.** Code kommerziell nutzbar unter den MIT-Bedingungen. Synthetische Outputs trotzdem mit eigenem Provenienzmanifest versehen. | https://github.com/syllebra/DartNet |
| **opencv-steel-darts** | Klassischer CV-Baseline: zwei Kameras, Frame-Differenz, `goodFeaturesToTrack`, Kalibrierung und dokumentierte Probleme mit Drähten, Beschriftung und Beleuchtung. Sehr nützlich zum Entwerfen von Nicht-ML-Fallbacks und Hard-Negative-Tests. citeturn921249search0 | **GPL-3.0.** Algorithmische Ideen dürfen studiert werden; bei Codeübernahme in ein proprietäres Produkt entstehen Copyleft-Pflichten. | https://github.com/hanneshoettinger/opencv-steel-darts |
| **opencv-darts / vassdoki** | Historisch relevant für Zwei-Kamera-Erkennung und Kalibrierung; zeigt auch praktische Grenzen klassischer Segmentierung. citeturn921249search1 | **GPL-3.0**, außerdem weist der Autor auf eine spätere kommerzielle Version hin. Nicht ungeprüft übernehmen. | https://github.com/vassdoki/opencv-darts |
| **OpenDarts / richiela** | Moderne Mehrkamera-Architektur mit mehreren unabhängigen Scoring-Engines, Konfidenzen und Abstimmung. Sehr interessant als Konzept für „mehrere Evidenzpfade statt ein einzelnes Modell“. citeturn162258search3 | **AGPL-3.0-or-later.** Der Autor erlaubt kommerzielle Nutzung unter AGPL, weist aber explizit darauf hin, dass ein geschlossenes Produkt dafür nicht geeignet ist und eine separate kommerzielle Lizenz nötig wäre. citeturn162258search3turn164622search5 | https://github.com/richiela/opendarts |
| **OpenDartboard** | Drei Kameras, Headless-Scoring und WebSocket-Ausgabe; interessant für Kamerarig, Diagnoseansicht und standardisierte Score-Events. citeturn162258search31turn162258search32 | Lizenz vor Codeübernahme direkt im Repository fixieren; in dieser Recherche wurde keine belastbare Lizenzangabe als Primärtreffer verifiziert. | https://github.com/OpenDartboard/OpenDartboard |
| **Autodarter** | Aktives selbstgehostetes Mehrkamera-System mit drei USB-Kameras und Raspberry-Pi-Boardkomponente; gut als Systemarchitektur- und Hardwarevergleich. citeturn162258search33 | **UNKLAR** in der hier verifizierten Quellenlage; daher Architektur studieren, aber keinen Code übernehmen, bevor Codex `LICENSE` prüft. | https://github.com/MaikDerksen/autodarter |
| **LucasYaskowich/Darts** | Interessant wegen YOLOv8-Pose, Board-Keypoints, Homographie und eigenem Synthetic-Data-Workflow. citeturn162258search28 | Lizenz in den verifizierten Treffern nicht eindeutig; bis zur Repository-Prüfung nur Referenz. | https://github.com/LucasYaskowich/Darts |
| **Dart Sense** | Gute Single-Camera-YOLO-Referenz für vier Kalibrierpunkte, Transformation und Tip Detection. citeturn254150search2 | **CC BY-NC 4.0; kommerzielle Nutzung ausgeschlossen.** citeturn162258search1 | https://github.com/bnww/dart-sense |
| **InstaDarts** | Smartphone-orientierte automatische Kameraerkennung; interessant für Geräte-Onboarding und mobile Kamerapositionierung. citeturn162258search24 | **AGPL-3.0**, daher für geschlossene Codeübernahme problematisch. | https://github.com/Instadarts/instadarts |
| **darts_cv / james-rainey** | Zwei Raspberry-Pi-Kameras und OpenCV; brauchbarer historischer Vergleich für Segmentierung und Triangulation. citeturn921249search23 | Lizenz vor Übernahme prüfen. | https://github.com/james-rainey/darts_cv |
| **DartCaller/darts-recognition** | Klassische Bildverarbeitung für Scoreextraktion und geometrische Feldzuordnung. citeturn921249search14 | **GPL-3.0.** Nicht direkt in proprietären Kern kopieren. | https://github.com/DartCaller/darts-recognition |
| **LocalDarts** | Bis zu drei USB-Kameras, Background Subtraction, Konturanalyse und Triangulation; guter aktueller Offline-Systemvergleich. citeturn162258search27 | Lizenz muss vor Codeimport direkt geprüft werden. | https://github.com/uWiiiDev/LocalDarts |
| **AIDarts** | Drei synchronisierte Kameras auf Embedded-Hardware; interessant für Ressourcen- und Synchronisationsfragen. citeturn162258search21 | Lizenzstatus hier nicht verifiziert. | https://github.com/raphael-mendes-dev/AIDarts |
| **OpenCV** | Bereits passend zum aktuellen DartVision-Ansatz: Homographie, Perspektivtransformation, Konturen, Hough, Kalibrierung, Tracking und klassische Vor-/Nachverarbeitung. Das offizielle Repository trägt Apache-2.0. citeturn921249search19 | **Apache-2.0**, kommerziell gut integrierbar unter Einhaltung der Lizenz-/Notice-Pflichten. | https://github.com/opencv/opencv  Lizenzinformation: https://opencv.org/license/ |

Für ein geschlossen vertriebenes DartVision NEO ist deshalb die Trennung zwischen **Ideenstudium** und **Codeübernahme** wichtig. MIT- und Apache-2.0-Komponenten sind wesentlich einfacher integrierbar; GPL/AGPL-Code darf nicht einfach in einen proprietären App-Kern kopiert werden, ohne die jeweiligen Copyleft-Bedingungen zu erfüllen. Die AGPL erweitert die Quellcodebereitstellung insbesondere auf bestimmte Nutzung über ein Netzwerk. citeturn164622search5turn164622search6

## Rechte-, Qualitäts- und Deduplizierungs-Gate

Für Codex sollte **„downloadbar“ niemals mit „für kommerzielles KI-Training freigegeben“ gleichgesetzt werden**. CC BY 4.0 erlaubt ausdrücklich auch kommerzielle Nutzung und Bearbeitung, verlangt aber Attribution; CC BY-SA 4.0 erlaubt diese ebenfalls, fügt bei lizenzrechtlich relevanten Bearbeitungen eine ShareAlike-Pflicht hinzu. CC BY-NC schließt kommerzielle Nutzung aus. citeturn164622search2turn164622search3turn164622search4

Daraus ergibt sich für den aktuellen Korpus folgende Freigabelogik:

| Status | Quellen | Codex-Regel |
|---|---|---|
| **GRÜN – grundsätzlich trainingsfähig** | Eigene DartVision-Aufnahmen mit dokumentierter Rechtefreigabe; Roboflow-Datasets mit verifizierter CC-BY-4.0-Angabe; permissiv lizenzierte synthetische Generatoren, sofern deren Assets ebenfalls geklärt sind | Darf nach Provenienzprüfung in `train/val` aufgenommen werden. Attribution automatisiert im Manifest behalten. |
| **GELB – nutzbar, aber Release-Prüfung erforderlich** | `dartscribe` CC BY-SA 4.0; Dataset Cards mit MIT-Angabe auf Fotos; synthetische Datensätze mit unvollständig dokumentierten 3D-Assets | Nur in separatem Corpus-Pool halten, bis die konkreten ShareAlike-/Asset-/Bildrechte geprüft sind. |
| **ROT – nicht in kommerzielles Training** | Dart Sense CC BY-NC; AnyDarts ohne nachgewiesene Fotolizenz; ScoreLens-Teile mit AnyDarts; DeepDarts solange keine eindeutige kommerzielle Dataset-Lizenz nachgewiesen ist | Nur Benchmark, Forschung oder interne Vergleichsexperimente; kein Modell, das veröffentlicht wird, darf von diesem Material abhängig sein. |
| **SEPARAT – Benchmark only** | ScoreLens, DeepDarts-Testanteile, eigene Blindtests, physische Abnahmesets | Nie trainieren, nie Hyperparameter darauf optimieren; Hashliste einfrieren. |

Gerade bei der großen 16.050-Bilder-Hugging-Face-Sammlung muss Codex deduplizieren: Der Datensatz verwendet Sessionnamen wie `d1_02_04_2020`, die auch aus dem DeepDarts-Ökosystem bekannt sind, während die Kartenbeschreibung 16.050 Bilder nennt. Das ist ein starkes Indiz für Überlappung und reicht aus, ihn **nicht als 16.050 unabhängige neue Bilder** zu zählen. citeturn254150search0turn254150search1

Die gleiche Schutzregel sollte auf alle Roboflow-Projekte angewendet werden. Ein sinnvolles Dedup-Verfahren für Codex ist: SHA-256 für identische Dateien, pHash/dHash für Resizes und Re-Encodes, SSIM oder Embedding-Suche für Near-Duplicates, dazu Vergleich von Session-/Originaldateinamen. Splits müssen **nach Aufnahme-Session bzw. physischem Board/Kamera-Setup**, nicht zufällig pro Einzelbild erfolgen. Sonst können fast identische Bilder desselben Spiels in Train und Test landen und eine unrealistisch hohe Genauigkeit vortäuschen.

Personen, Gesichter, Wohnungsdetails und Bildschirm-/YouTube-Inhalte sollten außerdem bereits beim Import markiert werden. Für den vorgesehenen Wohnzimmerbetrieb ist ein **eigener, personenfreier Primärkorpus** besonders attraktiv: Er senkt Datenschutz- und Persönlichkeitsrechtsrisiken und passt zum eigentlichen visuellen Problem, weil das Modell Board, Drähte, Darts, Hände beim Take-out und Lichtverhältnisse lernen soll und keine Personenidentität benötigt.

## Direkt für Codex nutzbare technische Übergabe

Codex sollte die Quellen **nicht direkt in einen einzigen `dataset/`-Ordner entpacken**. Die saubere Zielstruktur ist ein unveränderlicher Rohbereich plus abgeleitete, lizenzgeprüfte Trainingsansichten:

```text
vision-data/
  sources/
    dartscribe/
      SOURCE.json
      LICENSE.txt
      raw/
    roboflow_dartdetectionv2/
      SOURCE.json
      LICENSE.txt
      raw/
    roboflow_board_keypoints/
      SOURCE.json
      LICENSE.txt
      raw/
    deepdarts_RESTRICTED/
      SOURCE.json
      raw/
    scorelens_BENCHMARK_ONLY/
      SOURCE.json
      raw/
    own_capture/
      SOURCE.json
      raw/

  registry/
    sources.jsonl
    files.jsonl
    attribution.jsonl
    duplicates.jsonl
    rejected.jsonl

  canonical/
    images/
    labels/
    sequences/
    manifests/

  splits/
    train.txt
    val.txt
    test-in-domain.txt
    test-cross-device.txt
    test-cross-board.txt
    test-hard.txt

  benchmarks/
    frozen/
```

Für **jede Quelle** sollte `SOURCE.json` mindestens diese maschinenlesbaren Felder enthalten:

```json
{
  "source_id": "dartscribe",
  "source_url": "https://huggingface.co/datasets/geforcefan/dartscribe",
  "download_url": "SOURCE_SPECIFIC",
  "retrieved_at": "ISO-8601",
  "license_spdx": "CC-BY-SA-4.0",
  "license_url": "https://creativecommons.org/licenses/by-sa/4.0/",
  "license_verified": true,
  "commercial_training": "REVIEW",
  "redistribution": "REVIEW",
  "provenance_verified": true,
  "training_allowed_by_project_policy": false,
  "benchmark_only": false,
  "original_archive_sha256": "...",
  "notes": "81 board points; throw and takeout sequences"
}
```

Das **kanonische DartVision-Annotationsschema** sollte breiter sein als die Labelstruktur irgendeines Einzeldatensatzes. Empfohlen sind `board_present`, `board_bbox`, `board_center`, `board_outline`, `orientation_20`, `ring_intersections[80]`, `bull_center`, `calibration_points`, `dart_tip[]`, `dart_axis[]`, `dart_index`, `segment`, `multiplier`, `score`, `board_mm_xy`, `occlusion`, `hand_present`, `takeout`, `motion_state`, `camera_id`, `device_model`, `session_id`, `physical_board_id`, `frame_sequence_id`, `lighting_class`, `blur_class`, `perspective_class` und `annotation_source`. Damit lassen sich die 81-Punkte-Labels von dartscribe, die Vier-Punkte-Labels von DeepDarts-artigen Quellen und eigene sequenzielle Daten ohne Informationsverlust zusammenführen. Die Tatsache, dass dartscribe 81 Boardpunkte und detaillierte Throw-/Takeout-Sequenzen besitzt, macht es besonders geeignet als reichstes Ausgangsschema. citeturn254150search3

Für das Modelltraining selbst sollte Codex die Aufgabe nicht unnötig zu einem einzigen riesigen End-to-End-Netz verschmelzen. Die recherchierten erfolgreichen Systeme sprechen für eine mehrstufige Architektur: **Board finden → Geometrie/Orientierung bestimmen → Bild auf Standardebene entzerren → Dartspitze lokalisieren → Treffer deterministisch aus Boardkoordinaten berechnen → zeitliche Plausibilitätsprüfung vor Commit**. DeepDarts, Dart Sense und ThrowVision verwenden unterschiedliche Varianten genau dieser Trennung aus visueller Lokalisierung, Geometrie und anschließendem Scoring. citeturn336722search3turn254150search2turn336722search7

Für DartVision NEO ergibt sich daraus diese konkrete Trainingsreihenfolge:

1. **Board-Lokalisierung und 20er-Orientierung** zunächst mit eigenen freigegebenen Bildern plus CC-BY-Quellen; verschiedene reguläre Boards, physische Größen, Kameradistanzen und Innenräume abdecken.  
2. **Geometrie/Kalibrierung** primär über dartscribe-81-Punkte und CC-BY-Keypoint-Datasets; zusätzlich synthetische Homographien, aber Val/Test immer auf echten Fotos.  
3. **Dart-Tip-Modell** mit Tip-Keypoints, Nahbereich an Drähten und Verdeckung durch bereits steckende Darts; schwierige Double-/Triple-/Bull-Grenzen überproportional sammeln.  
4. **Temporalmodell bzw. Zustandslogik** auf Sequenzen `empty → dart1 → dart2 → dart3 → hand/takeout → empty`; dartscribe liefert dafür bereits eine sehr passende Struktur. citeturn254150search3  
5. **Hard negatives** separat erfassen: Hand ohne Wurf, Schatten, Smartphone im Bild, Kabel, Zahlenring, Reflexion, bewegte Kamera, Dart in Hand, bereits vorhandener Dart, Board kurz verdeckt, falscher Kreis/Poster/Uhr.  
6. **Blindtest einfrieren**, bevor Modell-Tuning beginnt. ScoreLens kann zusätzlich als externer Stress-Benchmark verwendet werden, aber wegen seiner gemischten Rechte und Herkunft nicht als kommerzieller Trainingstopf. citeturn336722search5turn336722search6

Für Android/Offline-Deployment ist das bereits recherchierte `darts-vision-ml`-Projekt als technische Vorlage besonders praktisch, weil es DeepDarts-artige Labels bereits in YOLO11-Board-, Pose- und Detection-Datasets umsetzt und TFLite-Export dokumentiert. Codex sollte diese **Konvertierungslogik als Referenz**, nicht jedoch automatisch deren DeepDarts-Datenbasis übernehmen. citeturn254150search0

Die vorgeschlagene Freigaberegel für einen späteren Release lautet daher: **Kein Trainingslauf erhält den Status „releasefähig“, solange `sources.jsonl` eine verwendete Datei mit `commercial_training != ALLOW` enthält.** Dadurch kann die Forschungsumgebung weiterhin DeepDarts, AnyDarts oder ScoreLens für Vergleichsexperimente nutzen, ohne dass solche Bilder unbemerkt in ein kommerziell auslieferbares Modell gelangen.

Der größte Datengewinn für DartVision NEO kommt voraussichtlich nicht aus dem Zusammenkippen weiterer kleiner Web-Datasets, sondern aus einer Kombination von **dartscribe + verifizierten CC-BY-Keypoint-Datasets + MIT-lizenziertem synthetischem Generator + eigenem kontrolliertem Realbildkorpus**. Das schließt genau die Lücken, die die vorhandene App noch hat: mehrere reale Standardboards, verschiedene Geräte, Schrägsichten, stabile Orientierung, Grenztreffer, Verdeckungen, Lichtwechsel und zeitliche Zustandsübergänge. DeepDarts sollte parallel als wissenschaftlicher Referenz- und Vergleichsstandard erhalten bleiben, bis seine Dataset-Rechte eindeutig geklärt sind. citeturn254150search3turn162258search2turn254150search4turn336722search3