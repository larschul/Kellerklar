# Kellerklar – Entwicklungs-Backlog

Priorität: Erfassung und Datensicherheit im laufenden Praxistest; keine zusätzlichen laufenden Kosten. Vor jeder Alpha-Aktualisierung Backup prüfen und Datenmigration testen.

## Kaufquelle und Nachbestellung (gewünscht)
- Optionale tatsächliche Kaufquelle pro Flasche/Charge (Händler/Weingut/Onlineshop/Auktion), nicht mit dem Produzenten oder der recherchierten Preisquelle verwechseln.
- Optional Kaufdatum, Bestell-/Produktlink und Bestellnotiz. Bekannte Quellen bei der Erfassung wiederverwenden; unbekannte Felder leer lassen.
- Suche und eigener Filter nach Kaufquelle, in Bestand und Trinkarchiv; Link im Browser öffnen (keine automatische Bestellung).
- Batch-Erfassung und nachträgliche Bearbeitung, bestehende Daten unverändert migrieren; JSON-Backup/Restore und CSV-Export ergänzen; Tests. Keine kostenpflichtige API.

## Physische Regale und logische Sammlungen (Praxistest)
- Drei oder mehr logische Sammlungen können dieselben physischen Regale nutzen. Unabhängige Lagerort-IDs; Einzelplatz-Doppelbelegungen bei gemeinsamem physischem Regal kellerübergreifend verhindern, ohne getrennte physische Keller mit gleicher Regalbezeichnung zu vermischen. Grossfächer ermöglichen mehrere Weine/Jahrgänge/Sammlungen.
- Bis zur Umsetzung bleiben Lagerplatzkonflikte über Sammlungsgrenzen manuell zu prüfen.
