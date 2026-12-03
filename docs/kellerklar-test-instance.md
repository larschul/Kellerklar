# Kellerklar 0.1 – private Testinstanz

Basis: Cellarion-Fork, AGPL-3.0. Geprüfter Anwendungscommit: `a3d99281f9fadc6592ff1012e3ce26082756a29e`, [CI-Lauf](https://github.com/larschul/Kellerklar/actions/runs/47109078789). Der Testbranch ergänzt nur Deployment-Konfiguration und Anleitung. Kein Release, kein Merge in main. Docker-Laufzeit der neuen Konfiguration noch nicht geprüft.

## Phase A: lokaler Funktionstest (Windows)

Voraussetzungen: Git, laufendes Docker Desktop mit Linux-Containern, genügend freier Speicher und Arbeitsspeicher (8 GB RAM auf dem Host als vorsichtiger Ausgangspunkt). Nicht parallel zu einer anderen lokalen Cellarion-Instanz starten: die Original-Compose-Datei enthält feste Containernamen.

In PowerShell in einem geeigneten lokalen Ordner ausführen:

```powershell
git clone --branch kellerklar/test-instance-v0.1 --single-branch https://github.com/larschul/Kellerklar.git Kellerklar-Test
cd Kellerklar-Test
docker compose version
docker info
```

Nur beim ersten Start eine lokale .env erzeugen. Bestehende Schlüssel nie überschreiben:

```powershell
if (-not (Test-Path .env)) {
    function New-Secret {
        $bytes = New-Object byte[] 32
        $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
        try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
        return ([BitConverter]::ToString($bytes)).Replace('-', '').ToLowerInvariant()
    }
    @(
        "JWT_SECRET=$(New-Secret)"
        "MEILI_MASTER_KEY=$(New-Secret)"
        "UMAMI_DB_PASSWORD="
        "UMAMI_APP_SECRET="
    ) | Set-Content -Encoding ascii .env
}
docker compose -f docker-compose.yml -f docker-compose.kellerklar-test.yml config --quiet
docker compose -f docker-compose.yml -f docker-compose.kellerklar-test.yml up -d --build
docker compose -f docker-compose.yml -f docker-compose.kellerklar-test.yml ps
```

Prüfen: http://localhost:8088/api/health und http://localhost:8088 im Browser. Mit eigenem Testkonto anmelden bzw. registrieren. Keine Demo-Konten anlegen. Keine echten Bestandsdaten eingeben, bevor Backup und Wiederherstellung geprüft wurden.

Diese Konfiguration bindet ausschliesslich die Weboberfläche an 127.0.0.1:8088. Backend, Datenbank und Suche werden nicht direkt veröffentlicht. Das separate Docker-Netzwerk ersetzt das externe web-Netz des Originals. Cookie-Secure ist ausschliesslich für diesen lokalen HTTP-Test deaktiviert. **Nicht auf LAN oder Internet umstellen, ohne HTTPS und sichere Cookies zu konfigurieren.** Kein Port-Forwarding am Router.

## Abnahme

- [ ] Alle fünf Kerndienste starten; Health-Endpunkt erreichbar.
- [ ] Registrierung, Anmeldung, Abmeldung und erneute Anmeldung.
- [ ] Testwein mit Jahrgang anlegen, zwei einzelne Flaschen einlagern.
- [ ] Regal definieren, Plätze zuweisen, Flasche umziehen.
- [ ] Trinkfenster 2026–2035; ausgewogen 2029–2032, gereift 2032–2035.
- [ ] Wechsel der Präferenz allein speichert nichts; Übernahme ändert nur Höhepunktfelder; Abbrechen bewahrt alte Werte.
- [ ] Nach Speichern/Neuladen und Container-Neustart bleiben Einträge erhalten.
- [ ] Entnahme und Export prüfen, dann vollständiges Backup und Wiederherstellung separat testen.

Zum Stoppen ohne Löschen der Daten:
```powershell
docker compose -f docker-compose.yml -f docker-compose.kellerklar-test.yml down
```
Kein `down -v` verwenden. Die Mongo-, Bild- und Suchindex-Volumes bleiben bestehen. Für echte Daten zusätzlich regelmässige konsistente Sicherung der Mongo-Daten und Bilder sowie geschützte Sicherung der .env einrichten und Rücksicherung erproben. CSV allein ist kein vollständiges Backup. Niemals .env, Datenbank oder Schlüssel auf GitHub hochladen.

## Phase B: Android

Nach erfolgreichem lokalem Test einen privaten HTTPS-Zugang (z.B. VPN mit internem HTTPS-Reverse-Proxy) auf dem gewählten Host einrichten. Dann FRONTEND_URL/BACKEND_URL auf den tatsächlich genutzten HTTPS-Ursprung ändern, COOKIE_SECURE=true setzen und Proxy-Topologie/Vertrauen passend konfigurieren. Der Test-Override ist dafür nicht unverändert geeignet. Mit Chrome auf Android die eigene Instanz öffnen und als Web-App installieren, sofern Installierbarkeit bestätigt. Die öffentliche Cellarion-Play-Store-App ist nicht automatisch mit unserem Fork verbunden. Kein eigener APK-Build erforderlich für den ersten PWA-Test.

KI-Etikettenscan und Registry Bridge separat konfigurieren: API-Kosten, Datenübermittlung, Nutzungsbedingungen, Quoten und Zugriffsrechte vor Aktivierung prüfen. Keine Schlüssel im Git-Repository; ohne diese Dienste zunächst manuelle Testweine.
