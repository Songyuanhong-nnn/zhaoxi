# 朝夕 Zhaoxi

<div align="center">

<img src="../assets/img/cover-16x9.jpg" alt="朝夕 Zhaoxi" width="100%" />

**Ein Satz wird zum Zeitplan, Fokus wie in einer kleinen Stadt, jeder Tag dein eigenes Werk.**  
Local-first App für Planung, Gewohnheiten und Fokus: natives Android + Web-PWA + Windows-Desktop.

[![Release](https://img.shields.io/github/v/release/Songyuanhong-nnn/zhaoxi?color=0E7C74&label=release)](https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest)
[![Platform](https://img.shields.io/badge/platform-Android%208.0%2B%20%C2%B7%20Web%20%C2%B7%20Windows-2BC0AE)](https://songyuanhong-nnn.github.io/zhaoxi/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF)](https://kotlinlang.org)

**Sprachen / Languages:**
[简体中文](../../README.md) · [English](../../README.en.md) · [日本語](../../README.ja.md) · [한국어](../../README.ko.md) · **Deutsch** · [Français](fr.md) · [Español](es.md) · [Русский](ru.md)

[APK herunterladen](https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest) · [Web-App öffnen](https://songyuanhong-nnn.github.io/zhaoxi/webapp/) · [Website](https://songyuanhong-nnn.github.io/zhaoxi/) · [Changelog](https://github.com/songyuanhong-nnn/zhaoxi/blob/main/CHANGELOG.md)

</div>

---

## Was ist das

Zhaoxi ist eine **local-first** Planungs- und Fokus-App. Ein Satz genügt: vier deterministische Tore zerlegen ihn in Hausaufgabe / Prüfung / Meeting / Aufgabe samt Datum und Uhrzeit. Heute, Kalender, Fokus und Ich arbeiten zusammen; alle Daten bleiben auf dem Gerät – ohne Anmeldung, auch offline.

- **Ein-Satz-Erfassung**: Tore für Zeit, Ziel, Typ und Erinnerung; Umgangssprache, relative Daten, Zeiträume, Fristen
- **Heute & Kalender**: Tagesagenda, Wochenleiste, Monatskalender, intelligente Planung, getrennte Haushaltskasse
- **Gewohnheiten & Widget**: Gewohnheitskalender + 4×4-Widget zum Einchecken ohne App
- **Fokus · Pixelstadt**: Werkstatt-Timer bringt Münzen; 8 generative Bewohner mit Tagesablauf, Gedächtnis und Gesprächen
- **Stundenplan & Prüfungen**: integriertes Offline-OCR liest Stundenplanraster und Prüfungsbögen aus Fotos
- **Werkzeuge**: Vokabeln, tägliche englische Nachrichten, Matrixrechner, Bildschirmübersetzer, Tagebuch
- **Fernsteuerung & Dateitransfer**: Trackpad-Fernsteuerung und Foto-/Video-/Dokumenttransfer über dasselbe WLAN, Hotspot oder Bluetooth
- **Optionales KI & MCP**: eigenes OpenAI-kompatibles Modell oder Smartphone-Assistent liest/schreibt Termine per MCP

## Hauptfunktionen

| Modul | Funktion |
|---|---|
| Erfassung | Vier Tore (Zeit / Ziel / Typ / Erinnerung) für Sprache, relative Daten, Zeiträume, Fristen |
| Heute & Kalender | Agenda nach Dringlichkeit, Wochenleiste, Monatsansicht, intelligente Planung, Kasse |
| Gewohnheiten & Widget | Gewohnheits-Tags und Kalender; 4×4-Widget mit Spaltenwechsel und Bestätigung |
| Fokus · Stadt | Werkstatt-Timer für Münzen; 8 Bewohner mit Gedächtnis, Tagesablauf, Chat, Sympathie; gemeinsamer Fokus |
| Stundenplan & Prüfungen | Offline-OCR für Raster und Prüfungsbögen; Kurse und Prüfungen erscheinen in Kalender und Heute |
| Werkzeuge | Handy-Fernsteuerung & Transfer, Vokabeln, Nachrichten, Matrixrechner, Übersetzer, Tagebuch |
| Dateitransfer | Eigener Kanal (TCP 47812 / Bluetooth), bis 2 GB, SHA-256 geprüft, in beide Richtungen |
| Update & Backup | GitHub-Release-Prüfung und Installation in der App; JSON-Export / -Import |

## Neu in v2.14.3

- **22 Feste weltweit, 14 chinesische Feste zuerst**: Frühlingsfest, Laternenfest, Qingming, Drachenboot, Mittherbst usw. plus 8 internationale Feste. Eingebauter **genauer Mondkalender & Sonnenzeitpunkte 2020–2060** (inkl. Schaltmonate, alle 14.952 Tage geprüft), eigene Dekorationen und Segenswünsche, Vorschau im Festival-Menü.
- **Kein Clipping mehr & Tiefensortierung**: Straßen überqueren keine Gebäude oder Felder mehr; Figuren laufen korrekt hinter Häusern; Kollisionen ergänzt, hohe Textkontraste (WCAG ≥ 4,5).
- **Querformat gegen Fehltipps geschützt**: nur Joystick und Aktionsknopf steuern die Figur, Tippen auf die Karte bewegt sie nicht.
- **Angelspiel neu: Pose beobachten**: statt Dauerklicken jetzt Bissfenster & Qualitätszonen (36 %/27 %/19 %/12 %); **17 Fischarten** verkaufen, essen oder Freunden schenken (auch im Web).
- Weihnachtsmütze für alle, Konfetti, Lebkuchen & Geburtstagstorte; Karte über dem Timer. **290** JUnit-Tests grün.

## Download & Nutzung

### Download

| Plattform | Weg | Hinweis |
|---|---|---|
| Android | [`zhaoxi-v2.14.3.apk`](https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest) | Android 8.0+, arm64-v8a, ca. 19.1 MB, Offline-OCR enthalten |
| Windows | `zhaoxi-pc-v2.14.3.exe` (Releases) | Doppelklick startet dieselbe Web-App im Edge-/Chrome-App-Fenster |
| iPhone / iPad | Web-App öffnen → Teilen → Zum Home-Bildschirm | PWA, offline nutzbar; natives Gehäuse via iOS-Quellpaket in Xcode signieren |
| Beliebiges System | Web-App im Browser öffnen | Plattformübergreifende PWA; teilt den WLAN-Fokusraum mit Android |

### In drei Schritten starten

1. Installieren und öffnen; erste Rechteprüfung abschließen (Benachrichtigungen / exakte Alarme / Hintergrund – auch später)
2. Orange „＋“ unten antippen, einen Satz eingeben, Ergebnis prüfen und in den Plan übernehmen
3. Unter „Ich → Werkzeuge“ Gewohnheitskalender, Widget, Vokabeln, Fernsteuerung und Transfer öffnen

## Screenshots

| Heute | Ich · Werkzeuge | Fokus |
|---|---|---|
| <img src="../assets/img/shot-today.jpg" width="240" /> | <img src="../assets/img/shot-me.jpg" width="240" /> | <img src="../assets/img/shot-focus.jpg" width="240" /> |

## Sonstiges

- **Daten & Datenschutz**: Standardmäßig bleibt alles auf dem Gerät. KI und MCP sind optional; JSON-Backup für Gerätewechsel.
- **Plattformgrenzen**: Erzwungener Fokus im Web ist durch die Browser-Sandbox begrenzt (Tab-Wechsel wird protokolliert). iOS ist PWA oder selbst signierte Quelle. HarmonyOS NEXT kann kein Android-APK installieren.
- **Build**: `gradle :app:testDebugUnitTest` führt 290 Unit-Tests aus; `gradle :app:assembleRelease` baut das APK. Web-App in `webapp/` (Node 18+, `node webapp/server.mjs` startet einen LAN-Raum).
- **Stack**: JDK 21 · Gradle 8.13 · AGP 8.12 · Kotlin 2.2 · Jetpack Compose; minSdk 26, targetSdk 35.
- **Changelog**: Alle Änderungen in [CHANGELOG.md](https://github.com/songyuanhong-nnn/zhaoxi/blob/main/CHANGELOG.md). Aktuelle Version: v2.14.3.

---

Autor: Banana · [GitHub](https://github.com/Songyuanhong-nnn)
