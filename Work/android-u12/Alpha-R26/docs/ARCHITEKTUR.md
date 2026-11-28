# DartVision NEO – Architekturvertrag

## Datenfluss

`CameraX -> ImageAnalysis -> Qualitätshinweis` (zurzeit). Später `BoardLandmarks -> Geometrie -> DartTipEvidence -> ShotSafety -> GameCoordinator -> EventStore.commit -> UI & Speech`.

**Strenge Sperre:** In dieser ersten Alpha ist `CameraController` *nicht* mit `commitHit` verbunden. Ein Bildfarbwechsel kann deshalb keine Punkte buchen. Die UI bietet ausdrücklich nur manuelle Wertung.

## Module

`engine`: Reine Kotlin-JVM-Spielregeln, normierte Scheibengeometrie, vierpunktbasierte Homographie und proof-gated Ereignisprüfung. Nur `DartsCore.kt` wurde aus dem benutzereigenen Altstand portiert, nicht die alte Android-Activity.

`app`: Neue App-ID `de.dartvision.neo.dev`, `NeoActivity` als dünner Flusscontroller, `NeoScreens` für UI, `CameraController` für Vision, `EventStore` für atomare SQLite-Transaktionen, `GameCodec` für versionierte Snapshot-Serialisierung, `SpeechController` für Offline-TTS und `ArCapability` nur für Gerätefähigkeit.

`SetupDraft` hält acht rohe Namensplätze unabhängig von der sichtbaren Spielerzahl, Modus und zuletzt gespeicherten Setup-Schritt. `SetupDraftCodec` hat ein eigenes striktes JSON-Schema. SQLite-Schema 2 ergänzt ausschließlich `setup_drafts`; die ausgelieferte 1→2-Migration ändert keine Partie oder Ereigniszeile. `NeoRepository` besitzt einen prozessweiten seriellen IO-Worker für Laden, Entwurfsänderungen und Partiestart. Ein neuer Activity-Leseauftrag folgt bereits eingereihten Writes. UI-Bestätigung/Navigation erfolgen nach erfolgreichem Commit. Partiestart und Entwurfsabschluss sind eine Transaktion; Wiederherstellung allein erzeugt keine Partie. Details: `docs/decisions/ADR-003-SETUP-DRAFT.md`.

Der ältere Treffer-/Undo-/Spielerwechselpfad nutzt weiterhin synchrone Journalzugriffe aus der Activity. Seine Überführung in typisierte, serialisierte Ereignisoperationen mit IO außerhalb des UI-Threads bleibt offen. Neue Setup-Tests belegen keine allgemeine Crash-/Performance- oder Ansagegarantie.

## Sichtbare Versprechen

1. Vision funktioniert ohne ARCore; Android-Kamera und Berechtigung bleiben hardwareabhängig.
2. ARCore wird aus `com.google.ar:core` geprüft, aber ist **kein zweiter aktiver Kameraadapter** in dieser Version.
3. `FIT_CENTER` schneidet das Suchbild nicht unnötig zu. Die gelbe Zielkontur ist eine Bedienhilfe, **keine erkannte Scheibe**.
4. Die Standardgeometrie mit 20 Segmenten wird für unterschiedliche physische Größen aus sichtbaren Landmarken normiert. Nur verifizierte Standardgeometrie kommt für automatische Punkte infrage. [Geltender Scheibenumfang](PRODUKTUMFANG.md)
5. Alle Ereignisse erhalten IDs; DB-Commit vor Ansage. Nach einem DB-Fehler wird der in-memory-Zustand zurückgerollt.
6. Manuelle Rückfrage bleibt, bis echte KI-Beweise und unabhängige Tests vorliegen.

## Offene Architekturarbeiten

- Echter BoardDetector mit trainiertem Modell, Linsen-/Crop-Korrektur, Landmarken-Qualitätsmessung und kalibriertem Raster.
- Dartspitzenmodell und temporales Tracking mit Ground-Truth-Annotationen, Blindtests, Edge-Fällen, Fehlwürfen.
- Room-basierte Entities und Datenbankmigration, optional sichere Export/Import-Schnittstelle von Altversionen.
- Echte ARCore FrameSource statt bloßer Geräteprüfung (eigener Kamerapfad), leistungsbezogener Vergleich zu Vision.
- Vollständige Zustandsmaschine für Pfeilentnahme, Fehlwurf und automatischen Spielerwechsel sowie duplikatfreie Ansagen nach App-Kill.
- Erkennung und Kalibrierung der Standardgeometrie bei unterschiedlichen physischen Durchmessern mit geprüfter optischer Mindestdetailtiefe.

## Vision-Frame-Vertrag

FramePacket/FrameSequence beschreiben Metadaten und verwerfen alte Generationen/Zeitstempel. FrameGeometry bildet ausschließlich Bufferkoordinaten in den aufrechten normierten Crop ab. Kamera-/Spielstatus sind feste getrennte Bereiche. ZoomState ist kein bildsynchroner Optikbeweis. Gemeinsamer ViewPort, Preview-/Sensor-/Linsentransform und physische Prüfung bleiben offen. ADR 004 und aktueller Frame-Zyklusbericht dokumentieren Tests/Grenzen; kein Kamera-Commit in die Engine.

## Ergaenzung: ViewPort und PreviewProjection

Der zuvor offene Software-ViewPort-Schritt ist integriert: gemeinsame UseCaseGroup nach gueltigem Attach/Layout, identische Targetrotation, kopierte Sensor->Buffer-Matrix pro Frame und aktuelle Sensor->View-Matrix auf Main. PreviewProjection ist eine unveraenderliche Buffer->View-Abbildung mit Crop-/View-/Generationsgrenzen. Layoutaenderung startet eine neue Generation; Bindung wird hinter den laufenden Layoutdurchlauf gepostet und dedupliziert. Softwareprojektion/Letterbox/Inverse/Rebind/Resize im Emulator und synthetische Matrizen sind getestet (ADR005). Physische Pixel-/Linsen-/Zoom-/Capture-Korrelation bleibt offen; diese Stufe ist keine Boardkalibrierung und bucht keine Punkte.

## Ergänzung: freiwillige Diagnoseaufnahme

CameraController kopiert auf ausdrückliche Einzelanforderung einen Analyse-Buffer in eine eigene Bitmap. Erst nach ImageProxy.close geht das Ergebnis auf Main; Disk-IO folgt auf einem separaten Worker. DiagnosticCaptureStore veröffentlicht neue PNG-/JSON-Paare zusammen per Verzeichnis-Rename, mit50MB-Budget und ohne bestehende Aufnahmen/Journaldaten zu löschen. Der Activity-Dialog erklärt lokalen Zweck, Personenvermeidung und fehlenden Export. Ohne Einwilligung entsteht kein Bild. Herkunft, Geometrie, Hash, Frame-/Generations-ID bleiben am unveränderten Buffer nachvollziehbar; Profil/Annotation/Rechte/Split bleiben ungeprüft. Schema1 kann weder Training noch physische Validierung freigeben. Ein lesender Python-Validator prüft diesen Dateivertrag unabhängig vom Android-Schreiber (ADR006). Das ist Datenvorbereitung für Vision, keine Scheibenerkennung oder manuelle Pflicht im Spielablauf.


## Ergänzung: Diagnose-Annotations-/Replay-Vertrag

Ein separater lesender Python-Auswerter bindet Dataset->Annotation->Capture-Manifest->PNG per SHA. Er prüft unrotierte Buffer-Kantenkoordinaten, Sichtbarkeit, Datenpartitionen und fehlende Vorhersagen, getrennt nach Quelle. Schema1 bleibt unreviewte Diagnose und kann keine Trainings-/Scoringfreigabe geben. Eigene perspektivische Raster/Oracle- und Fehlerdaten testen den Auswerter, nicht einen Detector. Keine App-/Engine-Quelle für diesen Schritt geändert; Android-Anbindung und echte pixelbasierte Kandidaten folgen. Details ADR007 und docs/BOARD_REPLAY_FORMAT.md.


## Ergänzung: native Farbring-Kandidaten

BoardCandidateDetector analysiert den Frame-Crop auf dem Kameraexecutor mit geprüftem OpenCV4.14.0. Verschachtelte Koniken und Farb-/Formbelege liefern nur UNKNOWN-/unorientierte Kandidaten. BoardObservation enthält kopierte Werte, kein Bild; Stop/Zoom/Torch/Rebind verwerfen alte Generationen. Gelbe Kontur wird über die vorhandene PreviewProjection gezeichnet, ohne Layout-/Spielzustandsänderung. Innen-/Außenkanten werden als getrennte projektive Koniken abgetastet. Gültige Boxen liefern weder D20 noch Kalibrierung/Hit. Live-/Render-/Dateivertragsnachweis im aktuellen Zyklusbericht, tatsächliche physische und breite Datenvalidierung offen. ADR008 beschreibt AAR-/Lizenz-/SHA-/ABI-Bindungen.

## Ergaenzung: kameraunabhaengiger Referenzbild-Eingang

Der gemeinsame Pixelalgorithmus nimmt nun Bitmap plus reine FrameGeometry
entgegen und liefert BoardImageObservation ohne Kamera-ID, Sensorzeit,
Frame- oder Generations-ID. Der Liveadapter bindet diese gepruefte Ausgabe
weiterhin an genau den echten FramePacket; keine Kameraidentitaet wird aus
einer Fotodatei erfunden. Zustands-/Crop-/Kandidatenpruefungen sind gemeinsam,
Scoring/Profil/Orientierung bleiben gesperrt. Ein nativer Vergleich an einem
positiven eigenen Raster belegt identische Kontur-/Coverageausgaben beider
Adapter. Keine andere Spiel-/Kamera-/Journalarchitektur wurde ersetzt.

Ein expliziter Schema2-Referenzimport bindet offizielle Flickr-oEmbed-
Metadaten und die publizierte JPEG-Bildgroesse mit CC-BY-2.0-Attribution.
Eine gesichtete oeffentliche Referenz liegt nur im Test-APK, nicht im
Haupt-APK. Echter Android-JPEG-Decoder und OpenCV-Pfad liefern aktuell
NO_COLOR_PATTERN auf der abgenutzten fast einfarbigen Scheibe. Diese konkrete
Grenze erfordert weitere Strukturmerkmale/Daten; sie darf nicht durch
Handwertung als fertiges Produkt oder durch abgesenkte Schwellen verdeckt
werden. Keine Trainings-/physische Kalibrierungsfreigabe. ADR010 und
reference-native-cycle/CYCLE_REPORT.md dokumentieren Quelle/Tests/Risiken.


## Ergänzung: Graustruktur und anonyme gemessene Ringkanten

Der Farbpfad wird bei fehlendem Kandidaten durch native Graustufen/Canny/Hough und RadialBoardFinder ergänzt. Typisierte Unterstützung trennt Farbdeckung von Graustruktur; fehlende Farbdeckung bleibt null. Die grobe72-Punkt-Kontur ist ein Suchvorschlag um Linienkonvergenz und ausdrücklich kein korrektes Doppelringraster.

RingEdgeFinder misst zusätzlich tatsächliche radial gerichtete Grauwertkanten. EllipseEdgeFitter passt allgemeine freie Ellipsen in normalisierten Koordinaten an; das Bild des Bullpunkts wird nicht mit dem Ellipsenzentrum gleichgesetzt. Gerade Strahlen fitten, ungerade kontrollieren das ausgewählte Modell; Anzahl/36, tatsächliche Winkelvielfalt, Quadranten und größte Lücke bleiben Teil der Evidenz. Residuen sind erste Normalabstandsapproximationen in ausdrücklich benannten320px-Analysepixeln, keine Kalibrierungs- oder exakt euklidischen Fehler.

BoardCandidate kopiert höchstens zwei RingEdgeEvidence-Konturen mit derselben Crop→Buffer-Abbildung; BoardImageObservation validiert auch diese gegen die Geometrie. Ringidentität, Profil und Orientierung bleiben UNKNOWN/unbekannt, scoringReady bleibt festfalse. Eine gemessene Kante ersetzt nicht unbemerkt die grobe Kontur als äußerer Doppelring. Der Liveadapter bindet die gesamte Beobachtung weiterhin an den tatsächlichen FramePacket/Generation; der Referenzadapter erfindet keine Kameraidentität. Kein DB-/Game-/TTS-/AR-Pfad geändert, keine neuen Rechte/Bildspeicherung.

Das bekannte Flickr-Entwicklungsbild liefert nun zwei gemessene anonyme Koniken; dies ist ein getunter Einzelfall ohne menschliches Ground Truth. Mehrkoniken-Konsistenz, Ringzuordnung/Ziffern/Profil, Linsenfehler und zeitliche Gültigkeit sind noch keine Auto-Kalibrierung. ADR011 und evidence/2026-11-23/ring-geometry-cycle/CYCLE_REPORT.md dokumentieren Messwerte/Tests/Laufzeitgrenzen. Frühere NO_COLOR_PATTERN-/Pauseneinträge bleiben historische Stände.


## Ergänzung: gemeinsame projektive Ringkonsistenz

RadialBoardHypothesis führt das tatsächlich aus Linien vorgeschlagene lineCenter explizit. ProjectiveRingPair prüft zwei frei gefittete anonyme Kanten an diesem Eingang auf gemeinsame Polare/Fluchtlinie und spur-normalisierte positive Formmatrix. Hinzu kommen verschiedene/nestende Konturen, Horizontabstand und maximaler radialer Modellrest. Das Zentrum wird nicht zur Erzwingung einer Übereinstimmung verschoben. Eigene Herleitung/Entwicklungsparameter und CVPR-Primärquelle in ADR012.

Ein reines UnorientedRingModel kann Domänenpunkte relativ zum größten UNKNOWN-Ring entzerren; es besitzt keine Scoring-API. Der Android-Adapter transportiert ausschließlich getypte RingPairEvidence-Messwerte und das mit derselben Crop-Abbildung umgerechnete Linienzentrum. BoardImageObservation prüft dessen Bildraum. Widersprüchliche Messwerte dürfen keinen CONSISTENT_UNORIENTED-Status erhalten. Nur mit zwei gemessenen Kanten entsteht eine Paarprüfung; Ablehnung löscht den groben Suchkandidaten oder die Partie nicht. Keine Änderung an Game/DB/TTS/AR und keine automatische Bildspeicherung/Buchung.

Relative Radien und algebraische Konsistenz sind kein Identitäts-/D20-/Profil-/Linsen-/Bewegungs-/Kalibrierungsbeweis. Auch geometrisch konsistente konzentrische Dekorationen erfüllen solche Gleichungen. Ein beobachtetes Verhältnis wird keinem Standardprofil stillschweigend zugeordnet. Das bekannte getunte Foto und synthetische Projektionen ersetzen keinen unabhängigen Datensatz. Aktuelle Belege in evidence/2026-11-23/ring-pair-cycle/CYCLE_REPORT.md.


## Ergänzung: kontinuierliche Nennergrenze und zweite reale Referenz

ImageEllipse berechnet den kleinsten Wert von1+g·(q-p) analytisch über die volle Ellipse als C-hypot(U,V), mit kleiner32-ULP-Abzugsreserve. ProjectiveRingPair verwendet das Minimum beider Kurven und behält Nenner>0.20 bei. Der radiale Modellrest bleibt72-stützpunktweise; Exportfelder unterscheiden beide Prüfbereiche ausdrücklich. Zwei zusätzliche synthetische JVM-Fälle belegen die frühere Diskretisierungsüberschätzung und einen zwischen Polygonpunkten liegenden Grenzfall. Keine physische Unsicherheits-/Kalibrierungsfreigabe folgt daraus (ADR013).

Eine zweite öffentliche, aktuell CC-BY2.0-lizenzierte Flickr-Rendition liegt nur im Android-Test-APK, mit unveränderten Bildbytes/Quellantwort/Attribution und striktem Schema2-Import. Der tatsächliche JPEG-/Native-Pfad analysiert nun beide Referenzen ohne fiktive Kameraidentität. Auf der neuen schrägen, angeschnittenen elektronischen/plastikartigen Scheibe findet er NO_SUPPORTED_RINGS/0 Kandidaten. Das ist eine dokumentierte Entwicklungsgrenze, kein bestandenes Detector-/Profil-Gate. Foto- und Eingangsverarbeitung sind getestet; Trainings-/Blind-/physische Belege bleibenfalse.

Die vollständige unabhängige Datenbasis ist weiter offen: eine recherchierte Flickr-Quelle lieferte404, eine andere CC-BY-NC-ND2.0 wurde nicht in den aktuellen strikten Katalog aufgenommen/nicht heruntergeladen. Keine Lizenzlockerung oder429-Umgehung. Quellen-/Hash-/Paketbelege und Risiken in evidence/2026-11-23/horizon-reference-cycle/CYCLE_REPORT.md; alte Stände bleiben historisch erhalten.

## Farbbandgrenzen aus der ursprünglichen HSV-Maske

Der Farbdetektor verwendet die geglätteten OpenCV-Konturen als Suchvorschläge. Der Beobachtungstyp `ColorBandEvidence` trägt die gesondert gemessene innere und äußere Grenze eines Farbbands. `INNER` und `OUTER` beschreiben dessen relative Lage auf dem Bild. Die Grenzen tragen den Herkunftswert `RAW_HSV_MASK_TRANSITIONS`.

Der Detektor sucht je Richtung einen Eintritt und einen Austritt in der ursprünglichen Schwellenmaske. Diese Messpunkte liegen in schmalen Fenstern um die Konturvorschläge. Gerade Richtungen passen die Ellipse an. Ungerade Richtungen prüfen die Anpassung. Weil die Suchfenster aus der gesamten Maske stammen, ist die Prüfung bildintern. Die Exportwerte führen die Zahl gestützter Richtungen und den Nenner von 36. Die Konturen liegen in Bufferkoordinaten, die Residuen in Pixeln des Analysebilds.

Ein Farbband erhält beide Grenzen, wenn die verteilten Kontrollpunkte ausreichen und die Kurven an den geprüften Richtungen getrennt bleiben. Der Suchkandidat kann bei unvollständigem Kantennachweis weiterhin der Positionshilfe dienen. [Zyklusbericht zur Farbbandmessung](../evidence/2026-11-24/color-band-evidence-cycle/CYCLE_REPORT.md)

Wenn beide Bänder vollständig gemessen sind, verwendet der Farbpfad dieselbe Graustufen-, Canny- und Hough-Auswertung wie der Strukturpfad. Das Zentrum wird aus Linien vorgeschlagen. Liegt genau einer der bis zu drei Linienvorschläge innerhalb der innersten Ellipse, dient er als festes Zentrum für den Projektivvergleich. Die Kantenlage entscheidet nur über die Zulässigkeit des Zentrums. Der Projektivvergleich verändert dessen Koordinaten nicht.

`ProjectiveRingPair.checkColorBands` kontrolliert die benachbarten Paare in ihrer Reihenfolge und prüft alle vier Konturen im selben relativen Modell aus der innersten und äußersten Kontur. Die Berechnung umfasst eine kontinuierliche Untergrenze des projektiven Nenners je Ellipse und radiale Modellfehler an 72 Punkten je Ellipse. `ColorBandGeometryEvidence` speichert die Anzahl zulässiger Zentren, bei genau einem dessen Bildlage und das Prüfergebnis. Positionshilfe, Ringidentität, Profil, Ausrichtung und Spielfreigabe folgen weiterhin ihren bestehenden Nachweisgrenzen. [Primärquelle zur projektiven Kreisgeometrie](https://www.cv-foundation.org/openaccess/content_cvpr_2015/papers/Huang_The_Common_Self-Polar_2015_CVPR_paper.pdf) · [API-Dokumentation zur Linienerkennung](https://docs.opencv.org/4.x/d9/db0/tutorial_hough_lines.html)

Der gemeinsame Ellipsenfitter gruppiert die Trainings- und Kontrollpunkte einmal pro Aufruf nach Strahl. Die Hypothesen bewerten je Punkt einen Normalabstand und verwenden den kleinsten Abstand je Strahl. Für die Bildgrenzen wertet der Fitter dieselben 72 Konturpunkte direkt aus. Die Winkelfunktionen dieser Punkte und die Konstanten der aktuellen Ellipse werden wiederverwendet. [Emulatorvergleich mit den bisherigen Geometrieausgaben](../evidence/2026-11-24/ellipse-fit-performance-cycle/CYCLE_REPORT.md) · [Kotlin-API zu Gruppenreihenfolge](https://kotlinlang.org/api/core/kotlin-stdlib/kotlin.collections/group-by.html)

Bei einer konsistenten Vierkantenprojektion vergleicht `RingLumaRidgeFinder` ungeschärfte Grauwertprofile quer zu den vier HSV-Konturen. Die Suche reicht bis 1,5 Analysepixel beidseits der Kontur. Der helle Messpfad verlangt ein Maximum gegenüber beiden Flanken. Der dunkle Messpfad verlangt ein Minimum gegenüber beiden Flanken. Beide Richtungen verwenden dieselben Pixel und berechnen Strahlzahl, räumliche Abdeckung, Kontrast und Versatz getrennt. Pro Richtung verlangt die verteilte Unterstützung mindestens 36 von 72 Strahlen und sechs pro Viertel mit vergleichbarem Abstand zur Kontur. Der 320-Pixel-Ausschnitt und ein vorhandener größerer Ausschnitt bis 1280 Pixel Kantenlänge werden ebenfalls getrennt ausgewertet. Pixelmittelpunkte und der gemeinsame Bildausschnitt bestimmen die Koordinatentransformation. Optische Extremwerte können auch aus Druck, Reflexen oder der Bildverarbeitung entstehen. Physische Wertungsgrenzen benötigen gesondert validierte Bildmerkmale. [Primärquelle von Steger zu beiden Linienpolaritäten](https://mv.in.tum.de/_media/members/steger/publications/1998/diss-1998-steger.pdf) · [Zyklusbericht zur Polarität](../evidence/2026-11-24/ring-luma-polarity-cycle/CYCLE_REPORT.md)

`BoardLumaRidgeSampler` bedient beide Kamerabildpfade mit demselben ungeschärften Ausschnitt. Im Strukturpfad gehört das Profil jeweils zur einzeln gemessenen `RingEdgeEvidence`. So ist die lokale Struktur auch bei gescheiterter gemeinsamer Projektivprüfung nachvollziehbar. Das Projektivresultat und die Profilaussage werden getrennt aus den Pixeln abgeleitet. Die Rollen der Ringe bleiben bis zur Profilvalidierung anonym.

Für die Verfeinerung sichtbarer heller Linien im Strukturpfad rechnet der Sampler die Scheitelpositionen der verfügbaren höheren Auflösung über Pixelmittelpunkte in Analysekoordinaten zurück. Der bestehende Ellipsenfitter verwendet nur gerade Richtungen zur Anpassung. Die bisherige und die neue Kontur werden auf denselben ungeraden Messrichtungen verglichen, einschließlich der beim Prüfen abgelehnten Ausreißer. Das neue Bildmodell wird als Zusatzkontur ausgegeben, wenn der Median der Normalresiduen mindestens um 0,25 Analysepixel fällt und das 95. Perzentil nicht steigt. Die gemeinsame Ringprüfung verwendet weiterhin ihren bisherigen Kontursatz. Der Kontrollabstand beschreibt den Bezug zu den gemessenen Helligkeitsmaxima im gleichen Bild. [Messbeleg für den Konturvergleich](../evidence/2026-11-24/ring-luma-refinement-cycle/CYCLE_REPORT.md)

Wenn die HSV-Kontursuche keine Kandidaten liefert und beide Farbtöne im Ausschnitt vorliegen, kann der Strukturpfad seine zwei gemessenen Ellipsen als Suchbereiche für Farbbandgrenzen verwenden. `ColorBandEdgeFinder.findAroundStructure` tastet um die jeweilige Kontur zusammenhängende Farbintervalle mit Eintritt und Austritt in der ursprünglichen Maske ab. Die Anpassung und die Winkelprüfung verwenden gerade und ungerade Richtungen. Eine Farbbandmessung benötigt gemeinsam gestützte Grenzpaare und beide Farbtöne in diesen Richtungen. Die Herkunft `RADIAL_STRUCTURE` kennzeichnet die Suchkontur. Gemessene Bandkanten und Grauwertkonturen bleiben getrennte Beobachtungen. [OpenCV-Dokumentation zur HSV-Maske](https://docs.opencv.org/4.x/da/d97/tutorial_threshold_inRange.html) · [Zyklusbericht zur Farbbandmessung im Strukturpfad](../evidence/2026-11-24/structural-color-span-cycle/CYCLE_REPORT.md)

`RectifiedSectorFinder` überprüft gerichtete Sektorgrenzen im gemeinsamen Modell der vier Farbkanten. Vorhandene Hough-Segmente werden in dieselbe Ringebene transformiert. Mindestens zwölf verschiedene Richtungen müssen die Anfangsphase des 18-Grad-Musters stützen. Jede der zwanzig erwarteten Grenzen wird separat aus Grauwertwechseln an Messradien innen und außen des inneren Farbbands geprüft. Für vollständigen Nachweis müssen alle Messungen vorliegen, ihre Helligkeitswechsel alternieren und ihre Winkelabstände innerhalb der angegebenen Toleranzen liegen. `RectifiedSectorEvidence` speichert die gemessenen Richtungen ohne Feldnummern, einschließlich unvollständiger Ergebnisse. D20-Ausrichtung und Wertungsfreigabe brauchen weitere Nachweise. [Normative 20-Segment-Anordnung, DDV § 7](https://deutscherdartverband.de/wp-content/uploads/2025/09/DDV-Sport-und-Wettkampfordnung-Stand-10.09.2025.pdf) · [Zyklusbericht zur Sektorprüfung](../evidence/2026-11-24/rectified-sector-cycle/CYCLE_REPORT.md)

Unter zwölf Richtungen verwendet die Sektorprüfung zusätzliche Hough-Linien aus dem Kamerazuschnitt mit bis zu 640 Pixeln Kantenlänge. Mindestlänge, Schwellenwert und erlaubte Lücken der Zusatzsuche hängen vom kleinen Halbmesser der gemessenen äußeren Farbkante im Suchbild ab. Die Zusatzsuche führt ihre Pixelmittelpunkte in die ursprünglichen Analysekoordinaten zurück. Beide Linienmengen stimmen gemeinsam über die Anfangsphase ab und die Grauwertprüfung verwendet dieselben Abtastbereiche wie zuvor. Die Beobachtung protokolliert die anfängliche Stützzahl und die Zahl zusätzlicher Linien. [OpenCV zu HoughLinesP und Segmentparametern](https://docs.opencv.org/4.x/dd/d1a/group__imgproc__feature.html) · [Messung über den Bildmaßstab](../evidence/2026-11-24/scaled-sector-cycle/CYCLE_REPORT.md)

Wenn alle Sektorgrenzen gestützt sind, tastet `BoardNumberWindows` im selben Projektionsmodell den Zahlenkranz ab. `BoardNumberReader` vergleicht den Inhalt der aufrechten und der radial ausgerichteten Messfenster mit Zahlenmasken aus den Android-Systemschriftarten. `BoardNumberOrientationFinder` prüft die einzeln erkannten Zahlen gegen die bestehende Sektorfolge im Uhrzeigersinn. Eine Ausrichtung braucht mindestens fünf räumlich verteilte Übereinstimmungen und einen eindeutigen Vorsprung gegenüber anderen Drehungen. Die Beobachtung speichert die aus beiden gemessenen Sektorgrenzen abgeleitete Mitte der 20 am äußersten beobachteten Ring. Ringrollen, Kalibrierung und Wertungsfreigabe werden separat geprüft. [Android Canvas zur Textrasterung](https://developer.android.com/reference/android/graphics/Canvas) · [Erprobung am Zahlenkranz](../evidence/2026-11-24/number-orientation-cycle/CYCLE_REPORT.md)

Die Grauwert-Rangwerte der Zahlenfenster werden aus 256 Intensitätszählern bestimmt. Der Vergleich der normalisierten Zahlenmasken zählt gemeinsame gesetzte Bits. Bei aktivierter Diagnose werden die Dauer der Bildvorbereitung und die gesamte Dauer der Orientierungsprüfung getrennt protokolliert. Das Android-Testpaket exportiert die Grauwertfenster der Entwicklungsreferenzen zur Analyse abgeschnittener Komponenten. [Laufzeitmessung und Belege zu Drahtziffern](../evidence/2026-11-24/number-perf-cycle/CYCLE_REPORT.md)

Wenn der Druckzahlenvergleich keine Ausrichtung ergibt, sucht `BoardNumberRail` im äußeren Teil der radialen Fenster einen hellen Bogen. Gerade Spalten bestimmen seine Lage und Neigung, ungerade Spalten prüfen die Stützung. Erst bei über den Umfang verteilter Bogenstützung beginnt der Drahtzahlenvergleich. Er blendet die lokal gemessene Schiene in jedem Fenster aus und vergleicht die dünnen Striche in beiden Leserichtungen mit OpenCV-Strichschrift. Die Ausrichtung braucht weiterhin eine eindeutige Übereinstimmung verteilter Feldnummern nach `BoardNumberOrientationFinder`. [OpenCV-Zeichenfunktionen](https://docs.opencv.org/4.x/d6/d6e/group__imgproc__draw.html) · [Messungen am Drahtzahlenkranz](../evidence/2026-11-24/wire-rail-cycle/CYCLE_REPORT.md)

`BoardRingRoleFinder` prüft die gemessenen Farbbandinnenräume auf eine gemeinsame, alternierende Rot-Grün-Folge. Das Modul nutzt dafür die Sektorgrenzen und die HSV-Klassen vor der morphologischen Glättung. Eine getrennte radiale Prüfung sucht das rote Zentrum, die grüne Bull-Zone und ihren Übergang zum Umfeld. Gerade Richtungen bestimmen die normierten Farbgrenzen, ungerade prüfen die Abweichung. Die Beobachtung liefert ein Bildmaß für die Farbwechsel und die Grundlage für eine spätere Kalibrierungsprüfung. [DDV zu Bull, Triple und Double](https://deutscherdartverband.de/wp-content/uploads/2026/02/DDV-Sport-und-Wettkampfordnung-Stand-17.09.2025.pdf) · [Referenzmessungen der Ringrollen](../evidence/2026-11-24/ring-role-cycle/CYCLE_REPORT.md)

Bei belegter Farbfolge und fehlenden zentralen Farbgrenzen untersucht `BoardBullReader` einen aus der aktuellen Projektion abgeleiteten Bildausschnitt. Der Zuschnitt enthält alle zentralen Messstrahlen und verwendet bis zu 256 Pixel pro Seitenlänge aus dem Kamerabild. Die Grünmaske lässt dort schwächer gesättigte Bildbereiche zu. Die Prüfung von Reihenfolge, Richtungsverteilung und Abweichung verwendet dieselben Anforderungen. Herkunft und Abmessungen der Farbproben sind in der Bull-Beobachtung enthalten. [Messung des zentralen Bildausschnitts](../evidence/2026-11-24/bull-refinement-cycle/CYCLE_REPORT.md)

`ImageBoardCalibration` entsteht für ein einzelnes Bild mit eindeutiger Scheibe, belegter Orientierung und gemessenen Ringradien. Die Projektion rechnet vom Bildpuffer über den Analyseausschnitt in die entzerrte Ebene mit der 20 oben. Die Feldnummer folgt den gemessenen Sektorgrenzen, der Ring der gemeinsamen Spielregelzuordnung. Die Punktprüfung berücksichtigt den angegebenen Pixelfehler und die Messabweichungen an Ring- und Sektorgrenzen. Außerhalb der Scheibe sichtbare Punkte und mehrdeutige Grenzpunkte haben eigene Ergebnisse. Mehrbildprüfung, Objektivkorrektur und der Nachweis eines tatsächlichen Darts sind Voraussetzungen für spätere automatische Buchungen. [CameraX zu Ausschnitt und Rotation](https://developer.android.com/media/camera/camerax/transform-output) · [Bildgebundene Kalibrierungsprüfung](../evidence/2026-11-24/image-calibration-cycle/CYCLE_REPORT.md)

`LiveCalibrationTracker` verlangt mindestens drei passende Bilder über 400 ms in derselben Kamerageneration und mit derselben Puffergeometrie und Zoom-Metadaten. Er prüft Radien, nummerierte Sektorgrenzen und projizierte Punkte an der ersten Geometrie der Messfolge. Bei Abweichung, fehlender Bildqualität oder fehlendem Nachweis beginnt die Prüfung erneut. Die Vorschau zeichnet die sechs Ringgrenzen und zwanzig Strahlen erst nach der Mehrbildprüfung. Bei Pause, Wechsel der Kameraeinstellung oder nach 1,2 s ohne neue Bestätigung entfernt der Controller das Raster. [CameraX zur Auflösungswahl](https://developer.android.com/reference/androidx/camera/core/resolutionselector/ResolutionStrategy) · [Mehrbildprüfung und Kamera-Fallback](../evidence/2026-11-24/live-calibration-cycle/CYCLE_REPORT.md)
