# Kellerklar – Weg zur stabilen Android-Version 1.0

Stand: 2. Januar 2027. Das ist ein Entwicklungsplan, keine Freigabe. Installierte Version und Produktionszweig bleiben unverändert, bis der neue Build geprüft und mit dem bestehenden Zertifikat signiert ist.

## Leitlinien

- Ein App-Paket, ein stabiler Paketname, ein bestätigtes Signaturzertifikat. Keine zusätzliche Test-App auf dem Telefon.
- Bestehendes Inventar, Etiketten, Keller, Regalgeometrie, eigene Trinkfenster, Notizen, Kaufpreise und bereits heruntergeladenes lokales KI-Modell schützen. Kein Löschen des App-Speichers als gewöhnlicher Update-Schritt.
- Eine konsistente Bedienhierarchie: Start / Weine / Erfassen / Regale / Mehr. Hauptaufgaben zuerst, sekundäre Optionen bei Bedarf.
- Keine Abhängigkeit von kostenpflichtigen Diensten ohne vorherige Zustimmung. Lokaler KI-Etikettenscan ist von einer webbasierten Preisrecherche getrennt.

## Etappe A – Start und Weine (in Arbeit)

Start: direkte Suche und Scan; kompakter Bestand, Regale, Trinkreife und Preise als anpassbare Module.
Weine: aktiver Sortiermodus, Filter, einheitliche Listen- und Galerieansicht; Mehrfachauswahl durch langen Druck; Preisreferenzen transparent beschriften.
Statistik: Fehlerbehandlung statt Schliessen der App; tatsächliche Ursache des gemeldeten Absturzes auf Zielgerät verifizieren.
Build: JVM-Speicher für lokale Android-Paketierung erhöhen. Eine erfolgreiche Kompilierung allein ist kein Gerätetest.

## Etappe B – Tagesablauf und visuelle Qualität

1. Weindetail: Etikett, Jahrgang, Produzent, Bestand, Lage und Trinkreife auf einen Blick; Preis und Quellen klar unterscheiden; Entnahme, Umlagerung und Bearbeitung in einem konsequenten Aktionsbereich.
2. Regale: kompakte Übersicht aller zum Keller gehörenden Regale, sofortige Wahl des Zielregals, Zoomen, genaue Platznummer und freie Plätze. Keine stillschweigende Umnummerierung. Lageorientierte Aufgaben sollen die aktuelle Ansicht erhalten und nach Abschluss dorthin zurückkehren.
3. Erfassen: Kamera, Vorschlag, Korrektur und Speichern mit eindeutigen Schaltflächen und optionalem Serienmodus. Lokales Modell und Etikettenfoto wiederverwenden; Ablehnung oder Korrektur einer Erkennung darf niemals vorhandene Daten ändern.
4. Visuelle Konsistenz: einheitliche Abstände, Schriftgrössen, dezente Weinfarben, verständliche Icons, 48-dp-Hauptaktionsflächen; kein Abschneiden wichtiger Werte bei kleinen Displays und erhöhten Schriftgrössen.

## Etappe C – Recherche und Stabilität

- Ein JSON-Paket für alle vorhandenen Rechercheergebnisse; Importvorschau, exakte Zuordnung von Wein, Jahrgang, Flaschengrösse und Keller; atomare Übernahme mit Quellen. Kein stilles Überschreiben eigener Angaben.
- Historische Preisreferenz, aktuelles Angebot, eigener Kaufpreis und Marktwertschätzung klar trennen. Fehlende Werte bleiben unknown. Marktpotenzial ist ein transparenter Indikator, keine Renditeprognose.
- Recherchewarteschlange: Anzahl offener Weinpositionen und Flaschen getrennt zeigen; alte Belege und fehlende Daten erkennbar halten. Kostenlose, zuverlässige Online-Datenquellen sind eine offene Aufgabe.
- Performance mit echtem Inventar und Etikettenbildern; Bild- und Modellzugriff darf die Navigation nicht blockieren.

## Freigabekriterien

- CI: reine Java-Tests, SQLite-Migration, Android-Unit-Tests, vollständige APK-Erstellung und Paketprüfung bestanden.
- Gleicher Paketname wie installierte Original-App, höhere Versionsnummer, korrektes bisheriges Signaturzertifikat, keine Debug-Signatur als Update.
- Export eines nicht leeren JSON-Backups; Dateigrösse und Struktur prüfen. Sicherer Rückweg ohne Deinstallation der Original-App.
- Vor dem ersten Praxistest nur CI-geprüftes und korrekt signiertes reguläres Update zur Verfügung stellen. Kein separates Test-App-Paket.
- Nach In-Place-Update: Flaschen- und Kellerzahl, Regale, Fotos, Recherchefelder und KI-Modell prüfen; Bestand darf sich nicht unbeabsichtigt ändern.
- Xiaomi-Praxistest: Start und Statistik öffnen, Keller wechseln, nach Name / Preis / Potenzial sortieren, Filter löschen, Etikett vergrössern, Flasche erfassen, suchen, finden, umlagern, entnehmen, wiederherstellen; JSON-Import und Export prüfen. Eigene Daten nur nach ausdrücklicher Bestätigung tatsächlich ändern.
- Erst nach diesen automatisierten und praktischen Prüfungen gilt die App als stabile Version 1.0. 1.0 setzt bestandene Kernabläufe und vertretbare Bedienbarkeit voraus; eine geschätzte Prozentzahl ersetzt keine Prüfung.
