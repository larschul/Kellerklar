# Kellerklar – Android-only (0.1-alpha)

## 0.7-alpha — urgent drinking priorities and intake efficiency

- Dashboard highlights the earliest ending known drinking windows, scoped to the chosen cellar, with grouped quantities and locations. Overdue, ending in this/next calendar year, ready, later, and unknown are separate. This is not a spoilage prediction or forecast.
- Tap urgent/unknown counts to filter; set the window for a grouped shared-bin entry in a single transaction. No new database fields or format changes.
- Capturing a label keeps the photo without opening the OCR dialog. OCR remains explicitly opt-in. Search and reuse existing wine identity metadata without copying vintage, quantity, price, photo or location.
- Same release signing certificate as 0.6; APK signing is done outside GitHub. Confirm actual backup restore and in-place update on the target Android before trusting real collection data. Research-based drinking windows and catalog matching are not implemented in 0.7.

The Android-only delivery is a separate native Android module in `android/`. It does not require Cellarion's Docker services, a login, a hosting subscription, a network permission or a continuously running service. The original AGPL-3.0 Cellarion fork and the web proof of concept remain intact. The already-tested personal-peak algorithm is ported from `frontend/src/utils/personalPeak.mjs`; the other existing web features must be adapted to local storage rather than assumed to work automatically. This is a new local client, not the Cellarion hosted app or a clone of InVintory.

## 0.6-alpha — separate cellars and research exchange

- Each bottle belongs to a named cellar. Location uniqueness is scoped to cellar + rack + slot, so the same position name can coexist in different cellars. Select one cellar or all; save-and-continue keeps the cellar. Older data migrates to "Mein Keller". Database/JSON v5, CSV includes cellar.
- ChatGPT research: choose up to 12 wine/vintage/volume identities, copy or share the prompt, then paste the structured JSON reply. The prompt includes wine identity only, not locations or inventory counts. Stable identity hashes separate vintages and volumes. A result must have prices and a source URL/date; verify every offer and intentionally select each proposal before applying. Only matching active bottles in current cellar scope are updated, atomically. No automatic external API or web scraping; prices supplied by the research assistant are not independently verified by Kellerklar.
- The permanent release certificate is SHA-256 CA:60:BA:9F:C4:2D:2F:9B:9F:32:C4:6B:75:F5:90:D8:C6:FE:1C:F0:E7:49:89:C0:52:01:7F:DE:A5:4C:FF:B9. The encrypted PKCS12 key must remain private; the owner keeps the passphrase separately. Debug CI artifacts are NOT the final installation files. Local signing: java -jar apksigner.jar sign --ks <private-keystore> --ks-key-alias kellerklar --ks-pass file:<private-passfile> --key-pass file:<private-passfile> --out <release.apk> <debug.apk>; verify using apksigner verify --verbose --print-certs. The old debug-signed app requires backup/reinstall once; future packages must use the same certificate. Never push passwords or private keys.
- Device acceptance: restore v3–v5 JSON, compare counts/photos; add same rack/slot in two independent cellars; confirm switch and filtering; verify research import with current IDs, user-selected proposals only; check re-export. In-place updates still need a device test.

## 0.5-alpha — free vintage-specific market research

- Wine-Searcher Switzerland/Europe and Google Switzerland open in the user's browser with the exact wine identity, vintage, and (Google) bottle volume. Wine-Searcher may broaden a search; compare the actual vintage and volume before copying any result. No scraping, paid API, or background network access.
- Enter the lowest offer actually found and an optional manually estimated market value in CHF per bottle, separately from purchase price. Store source and date, and display total known estimated market value and coverage. Quotes are not guaranteed sales values. The new volume field defaults to 750 ml for new intake; old records remain unknown until confirmed. Group prices can be set once for matching bottles.
- Database v4, JSON v4 and CSV preserve market fields; JSON v1/v2/v3 import remains supported. Existing data has no assumed market values.

## 0.4-alpha — shared compartments and mixed vintages (22 December 2026)

- Select Grossfach for a named location that accepts multiple physical bottles. Different vintages and different wines can share the exact same rack and compartment. Existing individual slots remain unique; mixing individual and shared location types at an occupied location is blocked.
- Additional vintages of the same wine are entered with year and quantity, in one atomic transaction. Common wine identity and location are inherited; photo, price, notes and drinking window are not copied to other vintages.
- Save & continue retains the named compartment for the next wine. Identical physical bottles in shared compartments are grouped in the overview by vintage and metadata; edit or consume one bottle from the group. They remain individually persisted. Filter by compartment or rack.
- Database v3 migration preserves old records and photos. JSON v3 and CSV include location type; v1/v2 JSON import assumes individual slots.
- Device acceptance: add three 2018 and two 2020 bottles in the same compartment; add a different wine there; consume one; verify remaining counts, filters, and v3 export/restore. Test an individual-slot collision and reject attempts to mix storage types. Debug APK signing compatibility is not proven; export before any update.

## 0.3-alpha — geography, label OCR and filters (22 December 2026)

- Country, wine region, grapes and wine type are optional local fields. Database v2 migrates v1 without deleting records or photos; JSON v2 exports all new fields, imports v1 with those fields empty. CSV includes them.
- Filter by country, region, wine type, grape selection, rack, year and drinking-window status; combine filters with search and sort by drinking-window end, vintage, provenance, producer or name. "Jetzt trinkbereit" includes the personal window; unknown windows are not guessed.
- Scan a photographed or selected label with bundled on-device Latin-script ML Kit OCR. Review text lines for wine name and producer; confirm suggestions for a unique plausible vintage and recognized explicit country/region. These are limited heuristics, not a wine registry or research service. Photos do not need to be uploaded. No automatic maturity forecast.
- Test offline photo recognition with frontal labels under good light, verify review choices and test v1 restore and v2 backup/export on the intended device before using real data. Debug signing compatibility remains unproven; export and verify backups before switching versions.

## 0.2-alpha — archive intake (22 December 2026)

- Enter one or up to 200 identical physical bottles at once; numbered slots increment while preserving leading zeroes. The entire batch is rolled back on any occupied slot. One chosen label photo applies to each bottle in the batch.
- Camera capture through an app-private temporary URI with restricted grants, or system photo picker. No camera/network permission required. Check the camera integration on the Xiaomi; OCR is not implemented. The chosen image is compressed and attached only upon saving.
- Core inputs first, optional tasting/drinking-window details expandable; save and continue with suggested next slot.
- Stream the v1 JSON backup (including photos) row-by-row and restore transactionally without the former 24 MB collection limit. CSV is a separate readable archive without photos, not a full restore format. Backups are plaintext. No database schema change.
- Build is not device acceptance. Before real intake: use three dummy bottles, confirm group slot collision rollback, take/pick photo, restart app, export JSON to Documents, confirm restore and photo, export CSV. Then remove dummy records and export real inventory in regular dated backups. Do not uninstall/clear storage until a verified export and restore path are available.
- Permanent signing still pending; CI debug keys are ephemeral. Export a verified backup before any version transition; do not attempt a destructive reinstall if an update is rejected. No production data should be trusted solely to this alpha.

## Initial alpha (0.1 history)

- One record per physical bottle (NV or vintage); manual input; search and consumption archive.
- Optional named rack and single slot; duplicate occupied slots are rejected case-insensitively; consuming a bottle frees its slot.
- Manually entered drinking window; optional preference-based subdivision (not a maturity prediction).
- Private tasting notes and CHF purchase price; summed known acquisition prices, not resale valuation.
- Photo attachment from Android's document picker after saving a bottle. JPEG compressed and stored locally, no external uploads. Direct camera capture was absent in 0.1; OCR and label matching remain unimplemented.
- Explicit JSON full backup/restore (including images, former 0.1 limit 24 MB); restore replaces all records in one transaction. There is no automatic sync. Backups are plaintext. Save them outside the app and verify the restore with dummy data first.

Storage uses SQLite in app-private storage. OS automatic backup is deliberately disabled. Uninstall or Clear storage deletes the database. No real collection data should be entrusted to this alpha until install, backup/restore and a signed in-place update are proven on an Android device. Export before every alpha update. Debug APKs from ephemeral CI runners can have different signing keys and cannot reliably update each other. A private permanent signing key, a safe key backup and a tested migration strategy are required before beta. Never commit keystores or passwords to the public repository.

## Build and test

Requirements: JDK 17, Gradle 8.9, Android SDK Platform 35 and Build Tools 35.0.0. Android minimum 8.0 (API 26), target 35. From repository root:

```sh
mkdir -p /tmp/kellerklar-tests
javac -d /tmp/kellerklar-tests android/app/src/main/java/ch/kellerklar/local/Bottle.java android/app/src/main/java/ch/kellerklar/local/LabelScan.java android/app/src/main/java/ch/kellerklar/local/MarketSearch.java android/app/src/main/java/ch/kellerklar/local/ResearchKey.java android/tests/BottleTest.java
java -cp /tmp/kellerklar-tests ch.kellerklar.local.BottleTest
python3 android/tests/test_schema.py
gradle -p android --no-daemon :app:assembleDebug
```

APK: `android/app/build/outputs/apk/debug/app-debug.apk`. A successful build alone is not a device test.

### Manual alpha acceptance (dummy data only)
1. Install APK on a test Android phone, switch to airplane mode, start app without login.
2. Add a 2021 wine in rack A / slot 01, optional purchase price, notes and drinking window. Save. Add another bottle at A / 01 and check it is rejected.
3. Search by vintage and rack, mark first bottle consumed, add another at the freed location. Check archive and current totals.
4. Attach an image from Android storage, close and reopen app; check persistence and photo.
5. Export JSON to a safe local location. Add another bottle. Restore backup after confirmation; confirm exact previous inventory and photo.
6. Attempt invalid or duplicate-slot JSON restore; old inventory must survive. Test process recreation and device reboot.
7. Check application launch, UI and storage on the intended Xiaomi device, and in-place update with stable key before beta.

## Further implementation priority
1. First validate build, installation, data persistence and secure long-term updates. Add migration and large/streaming backups.
2. Camera capture and on-device OCR; user verification of producer, wine and vintage, optional registry lookup only with consent and under the source's terms.
3. Drinking window research with provenance, per-vintage suggestions, local alerts.
4. Visual rack grids and individual bottle positions, then 3D cellar view.
5. Collection value estimates with source/date and manual override; richer tasting notes/import.

The Android module is licensed under the repository's AGPL-3.0 license. It uses Android framework APIs and no online service by default.



## 0.19-alpha — UX and intake workflow redesign

- A focused start screen with search, intake, removal, shelves, drinking priority and a separate statistics screen. A four-item persistent navigation row gives direct access to stock and rack controls.
- Inventory cards have an explicit removal action (confirmation and archive), a contextual action menu, and smaller result pages; the search redraw is debounced. Purchase prices, market estimates, critic metadata and notes remain in the wine's editable details.
- Intake offers a photo attachment with explicit OCR/AI reading, compact wine and location fields, and collapsible optional scan and detail sections. Saving closes the form or continues at the next position; the originating rack reopens on close. Normal photo preparation and rack thumbnails no longer block the main UI thread.
- Last used cellar and selected cellar are local preferences only. Data schema 7, backup format 8, application ID and all existing bottle and rack addresses remain unchanged. Multiple bottles in a configured wall now follow the same module-column order as serial intake; normal batches cannot spill into row L.
- Device acceptance: export a JSON backup first. Install using the same permanent certificate, never uninstall for an update. Test ordinary and serial photo intake, a mixed-vintage shared bin, multiple bottles beginning A-03, an explicit L-row insertion, watch the occupied slot conflict, return from a rack, search with a large inventory, consumption and archive, and re-export. Verify saved inventory counts and photos before/after.


## 0.20-alpha — practical cellar work

- Shelf navigation lists configured individual grids and existing active unconfigured shelves, carton racks and shared compartments, including bottles without a location. Counts are derived from the stock; cellar and compartment filters lead directly to the matching wines.
- From the inventory or an occupied grid cell, remove a bottle or move it to a new location without opening the long wine form. Shared-bin groups allow a quantity to be archived atomically. A stale bottle or invalid count cancels the transaction. Moving changes only the location columns and rejects occupied, incompatible or invalid targets, including legacy coordinate aliases.
- Existing shared compartments can be filled directly. Search from Start clears old filters but respects the selected cellar. Returning from stock operations retains the list position and loaded page where possible. Long-press on a rack cell opens the same action menu as a tap, rather than a deletion prompt.
- Schema 7, backup format 8, app ID and label photos remain unchanged. Device acceptance still required: backup first; use the permanent signing certificate; verify counts, existing pictures and metadata, shared-bin partial withdrawal, cross-cellar move, occupied target rejection, reserved L row, and return navigation on the Xiaomi.

## 0.21-alpha — zoom and visual relocation
- Both rack views support pinch zoom (75–350%), plus/minus controls and a tap-to-reset percentage. Scroll vertically and horizontally when enlarged. Two-finger touches cancel any active cell press.
- Tap **Verschieben**, then an occupied source and a free destination; or tap a bottle and use **Im Regal verschieben**. Confirm the two addresses. The source is visibly selected, occupied targets are rejected, and the zoom/scroll position and move mode survive a successful relocation. Tap **Fertig** to return to ordinary intake. For another rack/cellar, use **Anderen Lagerort wählen**.
- Known standard bottles (750 ml or smaller) cannot be moved visually into the reserved L row. Unknown or large volumes show a reservation reminder. No automatic swaps; only the location fields change and the database rechecks destination conflicts.
- No schema/backup or application-ID changes. Device acceptance: on the 12×24 wall test pinch without triggering intake, pan, reset, plus/minus, photo view, select/cancel/reselect, occupied target rejection, ordinary and large-bottle moves, preserve scroll after move, verify photos and counts, then reopen/backup.

## 0.22-alpha — everyday collection actions
- A compact wine list shows the stored label photo, wine, vintage, location and maturity at a glance. Small thumbnails load sequentially in the background, are cached in memory while searching, and stale requests cancel. No photo upload.
- A single action **Finden** opens the actual bottle's physical rack, highlights its specific address and centers/zooms there. Grossfächer show the location and offer the bin contents. The original inventory view stays under the rack dialog.
- The home screen offers direct camera capture or manual entry. Existing wine entries retain a contextual **Weitere Flaschen erfassen** action which copies wine identity and vintage, proposes a free address in the correct size section (or the existing shared bin), and does not copy purchase data, notes, critic ratings, photo or market value.
- No schema or backup-format change. Test real device: many saved photos, fast typing, empty photos, multiple equal wines at different addresses, scroll position when returning from rack, L-row repeat, filled rack, active/archive switch, direct camera cancellation. Verify that counts, locations, photos and all stored data remain unchanged by read-only actions.

## 0.24-alpha — move an entire shared compartment

- From Regale → Grossfach or the exact compartment's filtered inventory, choose “Alle Flaschen verschieben”. Select a different cellar (or type a new name); rack and compartment default to the current address and remain editable.
- Existing shared compartments can be selected as a destination. Before committing, the confirmation shows the exact source and destination, all active bottles to move and any resulting merge count.
- The transaction revalidates source and target bottle IDs and updates only location columns on active shared-compartment records. Bottle IDs, label images, wine metadata, multiple vintages and the archive are preserved; a configured single-slot rack or incompatible place is rejected. No schema or backup format change.
- Manual device check: move a mixed-wine compartment to a new cellar, then merge into an existing compartment; confirm the original compartment is empty, destination counts agree, and photos and archive remain intact.

## 0.25-alpha — fill a new rack with existing inventory

- In the rack overview choose “Grossfach / Lagerbereich befüllen” → “Bereits erfasste Flaschen hinzufügen”; give the destination cellar, rack and compartment. In an existing shared compartment use the same action directly. Search the entire active inventory, including unplaced bottles. Select quantities from several wine/location groups; identical unplaced bottles are grouped.
- Tap an empty individual position and choose “Bereits erfasste Flasche hinzufügen” to assign exactly one bottle; the fast new-intake action remains available. Reserved large-bottle slots reject known standard-sized bottles.
- Preview the destination and any merge count; atomically move existing physical IDs and update only their location and shared/single classification. Stale source snapshots, duplicates, archived bottles and occupied single positions are rejected; no new bottles or data migration.


### 0.26 Alpha – gemeinsames physisches Grossregal

Unter **Regale → Neues Regal einrichten → Gemeinsames Grossregal** ein Raster
mit Reihen/Spalten, Nummerierungsrichtung und bestehender Anfangsnummer
konfigurieren. Die vorhandenen logischen Grossregalbereiche (auch aus
verschiedenen Kellern) auswählen. Die Vorschau zeigt erkannte, abweichende
und mehrfach zugeordnete Fächer. Es handelt sich um eine zusätzliche Ansicht,
nicht um eine Änderung der Lagerorte. Leere Fächer sind auswählbar,
belegte Fächer zeigen den Inhalt und die Kellerfarbe; Zoomen ist möglich.
Die gemeinsamen Ansichten werden ab Backupformat 9 mitgesichert;
die Datenbankmigration 7 → 8 erstellt nur eine neue Tabelle.

### 0.27-alpha – Vorschläge und Rebsortensynonyme

- Keller-Auswahl in Erfassung, Bearbeiten, Umlagern und Regalkonfiguration: vorhandene Keller auswählen oder ausdrücklich einen neuen erfassen.
- Offline-Vorschläge für Stammdaten, Rebsorten (auch Cuvées), Länder/Regionen, Regale und Plätze.
- Rebsortenkatalog mit Synonymen und vorsichtigen Tippfehlervorschlägen. Suche, Filter und Statistik behandeln Synonyme gleich. Bestehende Rohdaten bleiben unverändert; Korrekturen werden erst bestätigt.

### 0.28-alpha – Bedienabläufe und lokales Gedächtnis

- Zentraler Erfassungszugang, kompaktere Eingabe, Scan nach Kamera/Fotoauswahl mit bewusstem Foto-ohne-Scan-Modus. Offline-OCR bzw. bereits eingerichtete KI; kein neues kostenpflichtiges Modell.
- Lokales Gedächtnis aus gespeicherten Weinidentitäten. Kontextuelle Vorschläge und bestätigte Ergänzungen in leere Felder; bei widersprüchlichen Daten keine automatische Übernahme. Jahrgang, Preis, Menge oder Lagerplatz werden nicht aus anderen Flaschen abgeleitet.
- Alle konfigurierten und bestandsbasierten Regale sind unabhängig vom Kellerfilter sichtbar; Konfiguration direkt vom Regal aus erreichbar. Bestehende Regal- und Flaschendaten unverändert.


### 0.31 Alpha – visueller Regaleditor

- Einzelplatzregal öffnen und über Bearbeiten bzw. das Drei-Punkte-Menü den Regaleditor aufrufen.
- Neue Gestelle links/rechts unten bündig anfügen, Oberbau über einen Spaltenbereich ergänzen, freie Rasterfläche füllen oder einen rechteckigen Bereich verschieben. Die Vorschau zeigt belegte, neue und reservierte Plätze sowie echte Lücken.
- Neue Platznamen sind automatisch eindeutig oder können vor dem Speichern angepasst werden. Rechts folgt ein leeres Präfix der vorhandenen Zeilennummerierung; links sind eigene Präfixe möglich, beim Oberbau wird die Stufe von unten nach oben fortgesetzt. Rechteckige Erweiterungen lassen sich durch Entfernen einzelner neu angelegter Plätze an unregelmässige Geometrien anpassen.
- Änderungen sind bis zum Speichern lokal und rückgängig machbar. Gespeicherte Adressen und deren Grossflaschenreservierung werden nicht umbenannt oder gelöscht; alle aktiven Flaschen samt Alias-Adressen werden vor dem Speichern geprüft. Das Verschieben der Rastergeometrie aktualisiert **keine** Flaschendaten; die neue Position muss der physischen Anordnung entsprechen.
- Datenbank v10 erweitert v9 additiv um die Regalgeometrie; die vollständige Sicherung v11 enthält sie ebenfalls. Alte Rechtecklayouts und Sicherungen bleiben lesbar. Keine automatische Änderung der bestehenden Regalgrössen beim Update.


### 0.32 Alpha – stabile Spaltenachsen und Weinfarben

- Links bei Buchstabenregalen ohne Präfix mit negativer Spaltennummer ergänzen (A−2, A−1, A01, A02). Erste Rasterzeile wählbar, die normale Nummerierung und alle bisherigen Platzadressen bleiben unverändert; positive Namen werden wie früher kompakt angezeigt. Der tatsächliche Minuscharakter unterscheidet A−10 eindeutig von A10; bei einstelligen Spalten funktioniert auch die Tastatureingabe A-1. A(-10) ist eine eindeutige Alternative zur Eingabe des Minuszeichens.
- Der Oberbau orientiert sich an der vorhandenen Spaltenachse. Im Editor werden zusätzlich die technischen Rasterkoordinaten in Klammern angezeigt; keine automatische Umnummerierung gespeicherter Bereiche.
- Einheitliche Weintypfarben in Regalübersicht, Detailansicht, Editor und Dashboard; Legende für Rot, Weiss, Rosé, Schaum, Süss, Port, unbekannten Weintyp, freie, reservierte und neue Plätze.
- Keine Schemaänderung gegenüber 0.31; vorhandene Backups bleiben kompatibel.


### 0.33 Alpha – vereinfachte Regalachsen

- Linkes Gestell bei Buchstabenregalen standardmässig mit vier negativen Spalten ergänzen: −4, −3, −2, −1, danach unverändert 01–24. Anzahl Reihen und Breite bleiben wählbar. Keine Spalte 0, keine Umnummerierung vorhandener Adressen.
- Editor und Platzansicht zeigen ausschliesslich die tatsächlichen Reihen-/Spaltennamen ohne eingeklammerte technische Rasterkoordinaten. Beim Hinzufügen und Verschieben werden Reihen und Spalten über Dropdowns in sichtbarer Reihenfolge gewählt. Die interne Geometrie und bestehende Flaschenzuordnungen bleiben unverändert. Bei unklaren Achsen stehen beschreibende physische Positionen nur in der Auswahl zur Verfügung.
- Keine neue Datenbankmigration. Gespeicherte Regale werden beim Update nicht automatisch verändert.

## 0.34-alpha — Verified export hotfix (zero-byte files on Xiaomi)
- Export is generated first in a unique app-private cache file, synchronously flushed to disk, and fingerprinted (byte count plus SHA-256). Both JSON (including photos, full inventory, history and rack settings) and CSV produce an actual record count.
- The recommended Android 10+ route saves directly to Downloads/Kellerklar via MediaStore; newly created unfinished rows only are deleted on failure. The alternate document picker remains available. Both routes close the output and reread the destination bytes before confirming success; empty, truncated and changed files are failures. A canceled or missing document result no longer silently looks like a completed export.
- Explicit, temporary read-only content URI sharing bypasses the document picker if external saving fails, or can be selected directly. The private temporary export is not a durable external backup; users must save/share it externally. Old temporary files are cleaned after 24 hours on future exports. Exported data is unencrypted.
- Database schema 10 and backup format 11, package ID and existing inventory are unchanged. No destructive migration or data modification occurs during export. Do not uninstall or clear data to address export errors. Use only an APK signed with the existing permanent release certificate. Verify the real device export and count before doing further UX work; check both JSON and CSV, multiple photos, and full file sizes. Do not restore over the live inventory solely for testing.
- Automated standalone regression tests cover nonempty exports, Unicode, larger files, 0-byte/truncated/altered destination files, staged-write failure cleanup, share path restrictions and stale cache cleanup. Actual Xiaomi MediaStore/document-provider behavior still requires a device test.

### 0.35 Alpha

- Restore accepts stored label images up to the same 2000 px / 500000 byte limits as capture. Clear cached thumbnails after a completed restore. Import stays transactional.
- Wine type quick filters match known spelling variants. Batch spelling review groups only explicit synonyms and unambiguous typos, shows old/new values and counts, requires confirmation, excludes archived bottles and changes only the type column. Unknown styles require individual review.
- No schema migration and no automatic bulk data changes.

### 0.36 Alpha – erste Designetappe

- Ruhige warme Grundfarben, Burgunderakzent, kompakter Kopf, zentraler Erfassungsbutton und klare Auswahl der Hauptnavigation.
- Bestandskarte mit tatsächlicher Verteilung der Weintypen, inklusive unbekannter Angaben; vorhandene Synonyme werden nur zur Anzeige zusammengefasst. Archivierte Flaschen zählen nicht.
- Bei nicht personalisierten Dashboards erscheinen Regale und zuletzt erfasste Weine vor der Trinkreife. Bereits gespeicherte Module und Reihenfolgen bleiben unverändert. Regalminiaturen erhalten mehr Platz; jüngste Etiketten werden im Hintergrund geladen.
- Weinliste: separate Mengenmarke, Jahrgang am Anfang der Metadatenzeile, Farbpunkt mit beschriftetem Weintyp, kompakte Herkunft und Trinkreife. Vollständige Angaben in den ausgeklappten Details.
- Keine Änderung an Datenbankschema, Backupformat, Lagerplatznamen, Fotos oder Paket-ID. Praxistest auf Xiaomi ausstehend. Ein reguläres Update erfordert weiterhin das bisherige Signaturzertifikat.

### 0.37-alpha – Recherche für die private Weinsammlung

- Rechercheübersicht (standardmässig Privatkeller); gruppiert identische Weine nach Produzent, Cuvée, Jahrgang, Herkunft, Weintyp und Flaschengrösse. Die ausdrücklich freigegebenen Rechercheanfragen enthalten nur Weinidentitäten, keine Lagerplätze, Bestände oder Fotos.
- Kritikerbewertungen in Originalskala, Publikation, Quelle und gegebenenfalls publiziertes Trinkfenster; mehrere Kritiker sind möglich.
- Empfohlene Trinkfenster mit Beleg, klar als publizierte Empfehlung oder begründete Schätzung bezeichnet. Bestehende persönliche Fenster und Höhepunkte bleiben erhalten.
- Marktwert pro Flasche: Median von mindestens zwei vergleichbaren verfügbaren Schweizer Händlerangeboten desselben Formats; tiefstes Einzelangebot separat, Datum und Quellen. Kein garantierter Verkaufserlös.
- Recherche-JSON wird vor der Übernahme als Vorschlagsliste angezeigt; Übernahme atomar und nur für identische aktive Flaschen im gewählten Keller. Unbekannte Werte bleiben leer.
- Datenbankmigration 11 / Backupformat 12: provenance field for drinking windows; alte Backups bleiben importierbar. Quelle auch in den Exporten.

### 0.38-alpha – Bedienung und visuelle Navigation

- Eigener Hauptbereich «Regale» mit dem Kellerfilter, grafischen Regalvorschauen, Belegung, freien Plätzen, gemeinsamen Grossregalen, einzelnen Lagerbereichen und direktem Editor. Keine Umnummerierung oder Änderung von Lagerorten.
- Die Suche, Filter, Sortierung, Anzahl geladener Karten und Scrollposition werden je Keller beim Wechsel zwischen Hauptbereichen innerhalb der Sitzung gemerkt. Bewusst gewählte Übersichten/Filter bleiben eigenständige Einstiege.
- Einheitliche Detailansicht für Listen- und Galeriekarten, mit Etikett, Jahrgang, Produzent, Lagerort, Trinkreife, sofort sichtbaren Aktionen und den vollständigen recherchierten Angaben. Kompakte Listenkarten bieten eine direkt erreichbare Aktionsschaltfläche.
- Suchfeld mit Löschen-Schaltfläche, weniger redundante Filterchips, klare Möglichkeit zur Rückkehr aus leeren Suchergebnissen.
- Breite Regalwände werden vollständig eingepasst; Zoomuntergrenze ergibt sich aus dem realen Raster und Viewport. Einklappbare Farblegende gibt der Regalansicht mehr Platz.
- Etiketten-Vorschaubilder bleiben bei reiner Navigation im beschränkten Arbeitsspeicher-Cache; nach Änderungen oder Löschungen von Flaschen/Fotos sowie Import wird der Cache verworfen.
- Keine Datenbankmigration; keine Änderung am Backupformat, Inventar oder Regalkoordinaten.

**Gerätetest vor Freigabe:** Privatkeller suchen → filtern → scrollen → Regale öffnen → zurück zu Weine; gleicher Suchzustand. G01 / Einzelregal / Grossfach aufrufen, Kellerfilter wechseln, breite Regalwand einpassen und freie/belegte Plätze antippen. Listen- und Galeriekarte öffnen, Etikett vergrössern, Entnehmen/Bearbeiten/Finden/Umlagern überprüfen. Foto ersetzen/Löschen/Import prüfen (keine veralteten Bilder). Persönliche und recherchierte Angaben sowie bestehende Lagerplätze müssen unverändert bleiben. Test ausschliesslich mit gesichertem Testbestand.

### 0.39-alpha – gemeinsam festgelegtes Design

- Standardmässig werden eindeutig identifizierte Weine nach Produzent, Cuvée, Jahrgang, Format, Herkunft und Weintyp zusammengefasst. Die Einzelansicht ist weiterhin über «Ansicht» erreichbar. Keine Datenbank-Zusammenführung; die physische Flasche mit ihrer ID, Lagerposition, Notiz, Kaufquelle, ihrem Foto und ihren individuellen Recherchewerten bleibt erhalten. Bei mehrdeutigen Angaben oder unterschiedlichen Metadaten wird nicht automatisch ein Wert für alle Flaschen angenommen.
- Listen und Galerie öffnen dieselbe Weindetailansicht: Etikett, Jahrgang, Produzent, Weinart, Bestand, Einzelpreis, Kritikerpunkte (Originalskala), Lagerorte, Trinkfenster, Quellen und Notizen. Aktionen führen zu konkreten Flaschen; bei Entnahme aus mehreren Lagerorten ist explizit auszuwählen. Gemeinsame ununterscheidbare Grossfach-Chargen erlauben weiterhin die Mengenauswahl.
- Belegte Einzelplätze öffnen eine Kurzansicht mit Trinkfenster, Kritikern, Preis und direkten Aktionen; von dort öffnen sich vollständige Details. Freie Plätze erlauben neue Erfassung oder Einräumen bestehender Flaschen. Grossfächer zeigen ihren tatsächlichen Inhalt.
- Pro Regal umschaltbare Farbansicht nach Weintyp oder Trinkreife sowie Platz- und Etikettenansicht. Gemeinsame Grossregale erlauben zusätzlich die Zuordnung nach Keller; gemischte Fächer sind entsprechend beschriftet. Unbekannte Trinkfenster werden nicht geschätzt. Zoom und bestehende Lagerkoordinaten bleiben erhalten.
- Im neuen Standard-Dashboard für den Privatkeller stehen Bestand und geschätzter Marktwert gemeinsam oben, inklusive Abdeckung. Individuell bereits angepasste Dashboard-Reihenfolgen werden nicht zurückgesetzt. Flaschengrösse und Menge stehen nun direkt in den Kerndaten der Erfassung; Herkunft, Rebsorten und weitere optionale Angaben bleiben einklappbar. Unsichere Scanergebnisse werden vor der Übernahme sichtbar ausgewiesen.
- Keine Änderung am Datenbankschema, Backupformat oder Paketnamen und keine Änderungen an den realen Bestandsdaten. 3D-Ansicht und optionaler Dunkelmodus bleiben spätere Etappen.

**Vor dem APK-Update:** Android-Build, Signatur und Gerätetest auf dem Xiaomi prüfen. Tests mit unterschiedlichen Lagerorten, individuellen Notizen und Quellen, gemischten Formaten und Jahrgängen, entnommenen Flaschen, bereits erfassten Etiketten, Grossfächern sowie offenen Trinkfenstern ausführen. Mit einem gesicherten Testbestand auch Mehrfachentnahme, Umlagerung und anschliessende Rückkehr zum Regal sowie Backup/Restore prüfen. Der lokale Java-/SQLite-Test ersetzt keinen Android-Gerätetest.

**Separate Testinstallation (0.39-preview):** CI erstellt zuerst «Kellerklar Test» mit der eigenen Paket-ID `ch.kellerklar.local.preview` und eigenem Android-App-Speicher. Die bisherige App `ch.kellerklar.local` bleibt unverändert und installiert. Das Test-APK ist vorübergehend mit dem CI-Debug-Zertifikat signiert, aber nicht debuggable. Es ist kein reguläres Update; Folge-Builds der Test-App können eine andere Signatur haben. Für den Test gegebenenfalls eine lokale Backupkopie in die separate App importieren. Keine echten Weinbewegungen ausschliesslich in der Test-App erfassen; keine Produktionsdaten oder Schlüssel im öffentlichen Repository. Die reguläre Paket-ID bleibt gleich und benötigt für ein Update weiterhin das bisherige Zertifikat. CI prüft Paket-ID und Name beider APKs vor dem jeweiligen Upload.

### 0.40-alpha – systematische Weinrecherche ohne Backupexport

- Ein zentraler Recherchebereich öffnet den ausgewählten Keller, beim Gesamtbestand bevorzugt den Privatkeller. Fortschritt zeigt vollständige Wein-/Jahrgang-/Format-Identitäten, offene Aufgaben und nach bestätigter Recherche zurückgestellte Aufgaben. Flaschen ohne eindeutige Identität werden separat gezählt.
- Der nächste Auftrag enthält bis zu zwölf noch offene Weinidentitäten: Priorität für überschrittene oder bald endende belegte Fenster, danach ältere Jahrgänge mit unbekanntem Fenster. Alter dient nur zur Reihenfolge, nicht zur Schätzung der Trinkreife. Der Nutzer kann die Auswahl ändern oder einzelne Weine jederzeit erneut recherchieren.
- Der Auftrag wird auf Wunsch direkt mit ChatGPT geteilt oder kopiert. Er enthält ausschliesslich Weinidentitäten ohne Mengen, Lagerplätze, Kaufpreise, Fotos oder private Notizen. Die bisherige kostenfreie manuelle Übergabe bleibt erhalten; keine neue kostenpflichtige API und keine unbemerkten automatischen Webanfragen.
- Ergebnisdateien können direkt aus Androids Dateiauswahl geöffnet werden (max. 150'000 Zeichen), alternativ wird die Zwischenablage angeboten. Kein komplettes Backup erforderlich. Vor Speicherung Auswahl und Belege prüfen. Auch explizite Antworten ohne belegte Treffer sind bestätigbar, ohne Weindaten zu verändern.
- Bestätigte Teilresultate und bestätigte fehlende Treffer werden im lokalen UI-Verlauf standardmässig 90 Tage zurückgestellt. Vollständige Angaben ergeben sich aus den tatsächlichen Weindaten, nicht aus einem Klick auf «Recherche vorbereiten». Die Rückstellung gilt pro aktiver Flaschen-ID und Weinidentität; neue oder korrigierte Einträge bleiben recherchierbar. Bei Wiederherstellung eines Backups wird der lokale Durchlauf zurückgesetzt, recherchierte Weindaten bleiben im normalen Backup vorhanden. Rückstellungsstatus ist kein Inventarbestand und bisher nicht Teil des Backupformats.
- Die Übernahme bleibt atomar, identitätsgenau und bewahrt bestehende persönliche Trinkfenster sowie Kaufpreise und Lagerorte. Kein neues Schema. Eine echte vollautomatische Online-Recherche braucht gesondert gewählte Quellen bzw. einen autorisierten Web-Recherche-API-Zugang mit expliziter Kostenkontrolle; nicht Teil dieses Builds.

**Praxistest:** Nächsten Auftrag starten, Auswahl ändern und teilen; aus ChatGPT zurückkehren, sowohl kopierte JSON-Antwort als auch Datei öffnen. Vorhandene Bewertungen, neue Werte, fehlende Treffer und fremde IDs prüfen. Bestätigen und nächsten Auftrag kontrollieren. Neue identische Flasche zu einem bereits zurückgestellten Wein hinzufügen; diese muss erneut in die offene Recherche gelangen. Alte Flaschen und andere Keller unverändert lassen.

### 0.41-alpha – Sammelimport und leichter lesbarer Bestand

- Eine Recherchedatei kann über den zentralen Import, direkt aus der Android-Dateiauswahl oder per Öffnen/Teilen einer JSON-Datei eingelesen werden. Ein Import akzeptiert bis zu 2'000 Identitäten und 4 Mio. Zeichen. Ein Forschungsexport bleibt auf überschaubare Aufträge begrenzt.
- Die Vorschau zeigt gewählten Keller, passende Identitäten, physische Flaschen, tatsächliche Änderungen und nicht zugeordnete IDs. Alle belegten Treffer sind standardmässig ausgewählt. Per «Alle übernehmen» werden sie gemeinsam gespeichert. Jede Auswahl und vollständige Quellen bleiben optional prüfbar; fehlende Treffer werden nicht automatisch zurückgestellt.
- Wiederholter Import derselben Daten ist idempotent; Notizen, Kaufpreise, Fotos, Lagerorte, persönliche und bestehende Trinkfenster bleiben unverändert. Eine einzelne Preisreferenz überschreibt keine vorhandene Marktwertschätzung; ältere Preisstände ersetzen keine neueren. Die Änderung erfolgt in einer SQLite-Transaktion mit Identitäts- und Bestandsprüfung.
- Rechercheübersicht und Startseite zeigen getrennte Abdeckung nach Weinidentität (Kritik, Trinkfenster, Preisreferenzen, Marktwertschätzungen). Der standardmässige Privatkeller-Aufbau bringt die Recherche weiter nach oben; individuelle Reihenfolgen bleiben erhalten.
- Bestandslisten haben grössere Etiketten, separate Ergebnisanzahl und gleich grosse Ansichts-/Auswahlaktionen, besser lesbare Rechercheangaben und klar gekennzeichnete Preisreferenzen. Keine Änderungen an Schema, Lagerkoordinaten oder Backupformat.
- Neue Regressionstests decken einen Sammelimport mit 178 synthetischen Positionen und 356 Flaschen, Grössenlimit, BOM, Mehrfachimporte, Duplikate, abweichende Keller und Bestandsschutz ab. Produktivdaten und Signaturschlüssel gehören nicht ins Repository. Gerätetest und Update-Signaturprüfung sind vor Auslieferung erforderlich.

### 0.42 – Marktwert und einheitlicher Updatepfad

- Bestand: Marktwert und Kaufpreis je Flasche auf-/absteigend, geschätzter Gesamtmarktwert der sichtbaren Weinposition, Differenz zum Kaufpreis in CHF und Prozent, Marktpotenzial-Indikator. Unvollständige Angaben immer am Ende. Gruppierte Einträge werden nach ihrem Mittelwert bzw. ihrer Summe sortiert. Keine Datenbankänderung für die Berechnung.
- Startseite: im Modul Marktwert je drei wertvollste Weine und die höchsten Potenzial-Indikatoren; Antippen springt zum Detail oder zur sortierten Liste. Der Indikator nutzt explizite 100-Punkte-Kritikerwerte (60 %) und bis zu 20 verbleibende Jahre belegtes Trinkfenster (40 %). Marktwert muss vorliegen. Keine Renditeprognose, keine implizite Umrechnung anderer Skalen. Nachfrage, Seltenheit und historische Preise fehlen.
- Keine separat installierbare Preview mehr im Build. Einziger Paketname: ch.kellerklar.local. CI liefert einen technischen Signierungseingang, kein freigegebenes Update. Nur mit dem bestehenden Produktionszertifikat signiertes APK als reguläres Update bereitstellen. Update auf dem Xiaomi erst nach verifiziertem Backup.
- Migration vom bisher separaten Kellerklar Test: vollständiges JSON-Backup mit Fotos aus beiden Apps getrennt exportieren; Bestand, Regale, Fotos und Dateigrösse prüfen. Neueren vollständigen Bestand erst nach erfolgreichem signierten Update in der Original-App wiederherstellen; Wiederherstellung ersetzt Bestand (keine automatische Zusammenführung). Sind beide Bestände verändert worden, zuerst den Konflikt klären. Modell und App-Daten der Original-App beim In-Place-Update bzw. DB-Import nicht löschen. Testinstallation erst deinstallieren, wenn der vollständige Bestand in der Original-App geprüft ist.

### 0.43 – Statistik-Hotfix und Preisrecherche

- Verteilung der Weintypen ist auf sechs kanonische Kategorien und einen Sammeltyp für unbekannte Angaben begrenzt; alle Diagrammfarben werden defensiv indiziert. Keine Änderung an den Weindaten.
- Marktwertschätzungen und zusätzliche einzelne Angebotspreise erscheinen separat samt Preisabdeckung. Eine neue Preis-Sortierung nutzt den geschätzten Marktwert, sonst den Einzelbeleg; die jeweilige Basis wird beschriftet. Die Marktwertsumme bleibt ausschliesslich die Summe belegter Schätzungen.
- Preisrecherche hat eine eigene Warteschlange, unabhängig von kürzlich recherchierten Bewertungen/Trinkfenstern, und bevorzugt Positionen ohne jeden Preis. Exakte internationale Händlerangebote dürfen bei fehlenden Schweizer Treffern mit transparent dokumentierter CHF-Umrechnung berücksichtigt werden. Keine künstlichen Marktwerte aus Einzelangeboten.
- Kein Schemawechsel, kein separater Test-App-Build. Ausschliesslich APK mit dem ab 0.42 festgelegten dauerhaften Zertifikat installieren.


### 0.44 – direkte Auswahl und vereinfachter Sammelimport (Praxistest ausstehend)

- In Liste und Galerie per «Auswählen» oder langem Drücken direkt Weinpositionen markieren. Die untere Auswahlleiste zeigt Anzahl der Weine und physischen Flaschen, ermöglicht «Alle/Keine» (maximal 100 Positionen) und öffnet die vorhandenen Mehrfachaktionen. Abbruch bzw. Android-Zurück beendet die Auswahl; Änderung der Suche, Filter, Gruppierung oder des Kellers hebt sie auf, damit keine versteckten Datensätze bearbeitet werden.
- Antippen und Ankreuzen ändern nur die UI-Auswahl. Schreibvorgänge erfolgen erst über die vorhandenen bestätigten Mehrfachaktionen. Kein Schema- oder Backupwechsel.
- Importvorschau zeigt die tatsächliche Zahl zu aktualisierender Flaschen, wählt nur Änderungen voraus und kennzeichnet bereits aktuelle Einträge. Eine passende andere Sammlung wird nur vorgeschlagen, wenn keine Dateiposition im gewählten Keller und sämtliche Treffer eindeutig in einer anderen Sammlung liegen. Mehrdeutige Ziele müssen bewusst ausgewählt werden. Die Vorschau verlangt weiterhin eine explizite Übernahme und nutzt die bestehende transaktionale Aktualisierung.
- Gerätetest: Einzel- und Mehrfachauswahl in Liste und Galerie, alle/keine, weitere Ergebnisse, Abbruch/Zurück, Filteränderung, Kellerwechsel und unterschiedliche Flaschenmengen prüfen. Dieselbe grosse Recherchedatei zweimal importieren; zweite Vorschau muss keine neuen Änderungen vorauswählen. Import mit falschem Keller sowie mehreren passenden Kellern testen. Freigabe nur mit dauerhaftem Produktionszertifikat und geprüftem Backup.
