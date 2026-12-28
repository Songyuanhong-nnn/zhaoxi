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

## Neu in v2.14.0

- **Gemeinsame Pixel-Stadt auf Android, Web und PC**: LAN-Welt hosten oder beitreten (Handy, Browser oder Windows-PC können hosten) sowie Cloud-Raumcodes. Jede Person steuert einen eigenen NPC auf einer 1280×820-Karte mit 12 Ackerfeldern, 58 Interaktionspunkten, Geburtstags-NPCs und exakten Festtagsterminen. Im Web „进入共享世界“ öffnen.
- **Echte GitHub-Star-Prüfung**: öffentliche Abfrage der Star-Liste (nur Lesezugriff) und Identitätsprüfung per temporärem Token (wird nicht gespeichert), serverseitige Doppelprüfung von GitHub-ID und Konto vor +20 Münzen.
- **Fokus & Bedienung**: 12 mischbare Weißrausch-Klänge mit Timer, animiertes 2048 inkl. Gleit-/Merge-Animation, Schulte-Varianten und Ranglisten, neu geordnete Heute-Ansicht, Assistent in Aufgabendetails/Karte/Kasse integriert, sauberer Start ohne Beispielaufgaben, Vergangenheit unter „Verlauf“, Übergangsanimationen überall.
- **Amap-Key-Anleitung für Einsteiger**: 5-Schritte-Anleitung für einen Web-Service-Key mit Live-Test und Fehlercode-Erklärung.

## Neu in v2.14.0

- **Heute & Kalender aufgeräumt**: Wetter + Tagesziel in einer Karte (inkl. Kissen-Erklärung); Heute zeigt nur zwei Karten (nächster Prozess / nächste Aufgabe, Geburtstage zuerst, Erledigtes ausgeblendet, nur Nächstes aufgeklappt); Gesundheit/Englisch/Abendessen als eine einklappbare Karte; Interessen-News; Kalender mit engen Tabs Kalender | Kasse, Verlauf und Handykalender oben rechts.
- **Nomina-Titel & Cloud-AI-Kontingent (Schlüssel nur auf dem Server)**: lokale Titelbereinigung; Agnes-AI-Analyse **2×/Tag pro Nutzer gratis** (lokale Analyse unbegrenzt gratis) und KI-Korrektur bei unsicherer Foto-OCR (<85 %) **4×/Monat gratis** (nur maskierter Text, keine Bilder, Erstattung bei Fehlern). Extracredits per **Einladungscode** oder **Guthabenpaket** (manipulationssicher).
- **Konflikte, Vorab-Erinnerungen & KI-Assistent**: Überschneidungen bestätigen (Behalten/Ersetzen/Löschen), Erinnerungen 10/30 Min, 1 Std, 1 Tag vorher; Teilen, Text verarbeiten, Zwischenablage und KI-Gedächtnis-Prompt.
- **MatrixReducer extern & zwei Fokus-Modi**: Matrix-Tool direkt aus MatrixReducer-Releases installieren (SHA-256); Umschalten zwischen minimalistischer Klassik-Fokus und Stadtmodus (Sofortstart); Weißrauschen ohne Absturz; Foto-Erinnerungen im Gedächtnisarchiv, Profilbild & Name ändern, ruckelfreie Einstellungsanimation. JUnit **267** Tests grün.

## Download & Nutzung

### Download

| Plattform | Weg | Hinweis |
|---|---|---|
| Android | [`zhaoxi-v2.14.0.apk`](https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest) | Android 8.0+, arm64-v8a, ca. 19.0 MB, Offline-OCR enthalten |
| Windows | `zhaoxi-pc-v2.14.0.exe` (Releases) | Doppelklick startet dieselbe Web-App im Edge-/Chrome-App-Fenster |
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
- **Build**: `gradle :app:testDebugUnitTest` führt 267 Unit-Tests aus; `gradle :app:assembleRelease` baut das APK. Web-App in `webapp/` (Node 18+, `node webapp/server.mjs` startet einen LAN-Raum).
- **Stack**: JDK 21 · Gradle 8.13 · AGP 8.12 · Kotlin 2.2 · Jetpack Compose; minSdk 26, targetSdk 35.
- **Changelog**: Alle Änderungen in [CHANGELOG.md](https://github.com/songyuanhong-nnn/zhaoxi/blob/main/CHANGELOG.md). Aktuelle Version: v2.14.0.

---

Autor: Banana · [GitHub](https://github.com/Songyuanhong-nnn)
