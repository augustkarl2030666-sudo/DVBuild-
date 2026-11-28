# Delta: DartVision LIVE 0.8 → DartVision NEO 0.1

- **Kein Patch**, neues Projekt mit eigener App-ID und unabhängiger Buildstruktur.
- 17-Modi-Regelcode aus 0.8 nach überprüfbarer JVM-Engine übertragen; Android-Activity nicht übernommen.
- Neu: getrennte UI, schwarze/rote Designkomponenten, feststehender Spielbildschirm, Insets, 1–8 Spieler, Namen, Spielwahl.
- Neu: CameraX Vision-Adapter, FIT_CENTER, grobe Bildqualitätsanalyse, Zoom, Torch und Guide-Zielkreis ohne Falscherkennung.
- Neu: transaktionales SQLite-Spieljournal mit eindeutigen IDs und vollständiger Undo-Persistenz.
- Neu: deutsche Offline-TTS-Stimmenauswahl; Name beim echten Turn-Start statt vor jedem Wurf.
- Neu: ARCore Optional-Laufzeitfähigkeit geprüft; echter AR-Pfad noch nicht umgesetzt.
- **Entfernt:** alter monolithischer Activity-Aufbau, unsichere automatische Bildänderungs-Punktelogik.
- **Noch nicht umgesetzt:** automatische optische Scheibenkalibrierung, reales Dartspitzenmodell, autonomes Scoring, vollständig implementierter AR-Pfad, Room und Profi-/Party-Erweiterungen.
