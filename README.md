# NxyAnticheat

![Build](https://github.com/DEIN-NAME/NxyAnticheat/actions/workflows/build.yml/badge.svg)

Serverseitiges AntiCheat für **Paper 1.21.11** (Java 21). Ersetze oben `DEIN-NAME` durch deinen
GitHub-Namen, damit der Build-Status angezeigt wird.

## Installation

1. [PacketEvents](https://modrinth.com/plugin/packetevents) (mindestens 2.11.0) in `plugins/` legen.
2. `NxyAnticheat.jar` in `plugins/` legen.
3. Optional: LuckPerms.
4. Server starten, `plugins/NxyAnticheat/config.yml` anpassen, `/nxyac reload`.

**Empfehlung für den Start:** `punishments.enabled: false` setzen und ein paar Tage nur die
Meldungen beobachten. Die Schwellenwerte sind Startwerte und müssen zu deinem Server passen.

## Jar bauen lassen (GitHub)

1. Neues Repository auf GitHub anlegen.
2. Den **Inhalt** dieses Ordners hochladen (`pom.xml` liegt im Wurzelverzeichnis), Branch `main`.
   Der Ordner `.github` ist versteckt und muss mit hochgeladen werden.
3. Tab **Actions** → letzter Lauf → unter *Artifacts* `NxyAnticheat` herunterladen (ZIP mit der Jar).

Releases: `git tag v1.0.0 && git push origin v1.0.0`, oder Actions → *NxyAnticheat Release* →
*Run workflow* (Version `1.0.<Laufnummer>`).

Lokal: `mvn -B clean verify`, Ergebnis in `target/NxyAnticheat.jar`.

## Befehle und Rechte

| Befehl | Wirkung | Recht |
|---|---|---|
| `/nxyac vl <Spieler>` | Verstoßpunkte ansehen | notify |
| `/nxyac alerts` | eigene Meldungen an/aus | notify |
| `/nxyac version` | Version und Build-Nummer | notify |
| `/nxyac check <Spieler>` | Beobachtungsphase neu starten | admin |
| `/nxyac fakebase <Spieler> [remove]` | Fake-Base erzeugen/entfernen | admin |
| `/nxyac reload` | Config neu laden | admin |

Meldungen gehen an OPs sowie an `nxyanticheat.notify`, `nxyanticheat.admin` und `nxyanticheat.*`.
LuckPerms: `/lp group mod permission set nxyanticheat.notify true`

`nxyac.bypass` nimmt einen Spieler von allen Checks aus. Er hat bewusst ein anderes Präfix, damit
`nxyanticheat.*` niemanden freistellt. Achtung: Das LuckPerms-Recht `*` schließt den Bypass ein.

## Was das Plugin kann und was nicht

- Ein Server kann **keine Dateien und keine installierten Mods** eines Clients lesen. Der
  Join-Check wertet nur Verhalten aus.
- **Freecam** an sich sendet nichts an den Server. Erkennbar sind nur unmögliche Interaktionen.
- **Fake-Basen** sind reine Block-Pakete an einen Spieler. Die Welt bleibt unverändert. Eine
  Reaktion darauf ist ein Hinweis, kein Beweis, und führt nie zu einer Strafe.
- **XRay, Freecam, AimAssist, AutoClicker** sind Heuristiken. Standardmäßig nur Meldungen.
- Kein AntiCheat erkennt alles. Fehlalarme sind möglich, besonders bei Lag, Bedrock-Spielern
  (Geyser) und Plugins, die Bewegung oder Kampf verändern. Gib solchen Spielern `nxyac.bypass`
  oder passe die Checks an.

### Gegen XRay zusätzlich empfohlen

Paper hat ein eingebautes Anti-Xray, das Erze gar nicht erst an den Client schickt. In
`config/paper-world-defaults.yml`:

```yaml
anticheat:
  anti-xray:
    enabled: true
    engine-mode: 2
```

## Freiwillige Client-Integration

Eine Client-Mod kann beim Join auf dem Plugin-Kanal `nxyac:client` ihre Mod-IDs als
UTF-8-Text, durch Komma getrennt, senden. Treffer aus `client-integration.flagged-mods` werden
Staff gemeldet. Diese Angaben kann jeder Client fälschen.

## Logs

`plugins/NxyAnticheat/logs/`: `violations.log`, `fakebase.log`, `punishments.log`, `client.log`

## Projektstruktur

```
src/main/java/de/nxy/anticheat/
  check/      Movement, Combat, World, XRay, Freecam, Packets
  core/       Konfiguration, VL, Alerts, Strafen, Logs
  data/       Spielerzustand
  fakebase/   virtuelle Basen
  listener/   Verbindung und Pakete
  join/ client/ command/ util/
```
