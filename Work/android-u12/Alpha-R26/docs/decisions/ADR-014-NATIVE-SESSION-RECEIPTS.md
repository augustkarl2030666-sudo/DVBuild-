# ADR 014 – Native Ereignisbelege und Schema 3

Entwurf für J02. Die Validierung im Projekt-Emulator steht aus.

`EventStore` speichert Ereignis, Spielstand und optionalen Setup-Entwurf gemeinsam. `sessions.modified` hält die Reihenfolge der zuletzt bearbeiteten Partien fest und dient derzeit auch als Vergleichswert für bedingte Schreibvorgänge. `NeoRepository` serialisiert das Laden, die Entwürfe und das Anlegen einer Partie. Die Activity schreibt Treffer, Undo und Spielerwechsel direkt. J02 führt diese drei Schreibpfade über den Repository-Worker.

## Additive Migration

- Aktualisierung von Schema 1 auf 2 führt weiterhin nur die Setup-Tabelle ein. Der direkte Upgradepfad von 1 auf 3 führt beide Schritte aus. Der Pfad von 2 auf 3 ergänzt eine Sitzungsrevision mit Standardwert 0 und eine Tabelle für Commit-Belege. Vorhandene IDs, Ereignisse, Setup-Entwürfe und GameCodec-Payloads bleiben bytegleich. Für alte Ereignisse werden keine Belege nachträglich erzeugt. [SQLite-Referenz zur additiven Migration](https://www.sqlite.org/lang_altertable.html)
- `sessions.modified` bleibt der Sortierwert. Die neue Revision zählt erfolgreiche Zustandsänderungen pro Partie. Jede neue Transaktion prüft die erwartete Revision und reserviert dieselbe Ereignis-ID für Ereignis und Beleg. Beim Überschreiten des Zählerbereichs wird der Schreibvorgang abgewiesen.
- Die Transaktion speichert den Ereignistyp, den unveränderten vorigen und den neuen GameCodec-Payload samt Undo, den Beleg für die Revisionen und, sofern vorhanden, die autorisierte Evidenzreferenz und die Ansagefreigabe für den Zug. Die UI übernimmt den neuen Spielstand erst nach bestätigtem Commit. Die API unterscheidet bestätigtes Ergebnis, veraltete Revision, Konflikt und unklaren Ausgang. [SQLite-Transaktionen](https://www.sqlite.org/lang_transaction.html)
- Nach einem unklaren Ergebnis prüft ein lesender Aufruf den Beleg für dieselbe Ereignis-ID. Ein fehlender Beleg bei unveränderter erwarteter Revision ist ABSENT. Ein Widerspruch ist CONFLICT. Fehlgeschlagene oder unvollständige Lesezugriffe sind UNKNOWN. Der alte Auftrag bleibt gesperrt, bis sein Ausgang geklärt ist. Eine Ansage erfolgt erst nach persistierter Freigabe.

## Prüfbedingungen

- Schema 1 und 2 mit vorhandenen Partien, Unicode-Namen, Undo und Entwurf in derselben Android-Datenbank auf Schema 3 migrieren. Alte Payloads, Ereignis-IDs und Zeitwerte vor und nach dem Upgrade vergleichen. Schema 3 frisch anlegen und mit dem migrierten Layout vergleichen.
- Auf dem Projekt-Emulator erfolgreiche und konkurrierende Schreibversuche, doppelte IDs, Revisionskonflikte, Rollback nach einem Schreibfehler sowie Wiederherstellung nach Prozessabbruch belegen. Bei bestätigtem Ergebnis muss der gespeicherte Zustand mit der Anzeige übereinstimmen.
- Fehler im Upgrade müssen die vorherige Datenbankversion lesbar erhalten. Ein Downgrade wird abgewiesen. Ein Backup wird in einer separaten Testinstallation wiederhergestellt und vor Benutzung geprüft. Die SQLite-Synchronisierung des kritischen Schreibpfads wird gemessen. Prozessabbruch und physischer Stromausfall bleiben getrennte Nachweise. [SQLite-Synchronisierung](https://www.sqlite.org/pragma.html#pragma_synchronous)

J02 übernimmt Spielspeicherung und Wiederanlauf. Automatische Wertungsfreigabe und reale Nachweise behalten ihre jeweiligen Gates.

## Ergänzung zur Auftragsidentität in Schema 4

Schema 4 ergänzt die Tabelle `pending_game_action`. Der Repository-Worker legt vor dem Commit genau einen Auftrag mit den erwarteten JSON-Spielständen und der Ereignis-ID ab. Der Commit prüft innerhalb der Transaktion, ob der gespeicherte Auftrag, der bisherige Spielstand und die Revision übereinstimmen. Beim Laden prüft derselbe Worker den Commit-Beleg. COMMITTED und ABSENT erlauben das Entfernen des ausstehenden Auftrags. CONFLICT und UNKNOWN lassen den Auftrag stehen und sperren weitere Spielschreibvorgänge. Die Prüfung holt weder die Spielaktion noch eine Ansage nach. Die vorgängige Sicherung und der nachträgliche Abgleich setzen den einzelnen App-Prozess und seinen serialisierten Repository-Worker voraus.
