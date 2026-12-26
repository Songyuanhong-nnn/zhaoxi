# Zhaoxi v2.5.2 Benutzerhandbuch

Zhaoxi ist eine offline-first Planungs- und Gewohnheits-App: Ein Satz wird zu geplanten Aufgaben, Gewohnheiten leben in einem Kalender, ein 4×4-Widget bleibt auf dem Startbildschirm und KI läuft nur auf Tippen mit deiner eigenen API.

## 1. Installation und erster Start

Lade die APK herunter (ca. 3.5 MB). Erforderlich ist Android 8.0 oder neuer. Öffne die Datei im Dateimanager und erlaube „Unbekannte Apps installieren“.

Beim ersten Start erscheint eine Berechtigungsprüfung. Sie zeigt nur einen Beispielsatz und legt keine Aufgaben an. Nach „Zhaoxi starten“ ist Heute leer, und drei bearbeitbare Gewohnheiten stehen bereit: Lernen, Sport und Rauchen & Trinken aufhören.


## 2. Berechtigungsprüfung: Benachrichtigungen, exakte Alarme, Hintergrund

Auf dem Startbildschirm oder unter Ich → Berechtigungsprüfung kannst du jeden Punkt prüfen und aktivieren:

- Benachrichtigungen: Aufgaben-Erinnerungen, Hausaufgaben-Fristen und tägliche Check-in-Erinnerung.
- Exakte Alarme: erinnert pünktlich; ohne Freigabe kann Android um 1–3 Minuten verzögern.
- Hintergrund: deaktiviert die Akku-Optimierung, damit geplante Erinnerungen nach einem Neustart wiederhergestellt werden.
Erlaube bei Xiaomi HyperOS / MIUI zusätzlich den Autostart und deaktiviere den Energiesparmodus. Erlaube bei HarmonyOS 2–4 Hintergrundaktivität in den Akku-/App-Start-Einstellungen.


## 3. Smart Capture: ein Satz wird zu Aufgabenkarten

Tippe auf „+“ in der Mitte, gib einen Absatz ein, z. B. „Ich muss die Mathe-Hausaufgaben bis morgen fertig haben; diesen Samstag ist eine Besprechung; am Sonntag muss ich jemandem diese Aufgabe mitteilen“, und tippe auf „Analyse starten“.

Vier Offline-Regeln laufen nacheinander: Zeit (morgen / diesen Samstag / Sonntag / übernächste Woche / Monatsende / 15 Uhr), Person (jemandem mitteilen / mit Betreuer sprechen), Typ (Besprechung / Hausaufgabe / Aufgabe) und Erinnerung (Besprechung 30 Min. vorher, Hausaufgaben 60 Min., Aufgaben 30 Min.; ganztägig um 09:00).

Jede Karte zeigt die erkannte Formulierung, Datum, Uhrzeit, Person, Typ und Konfidenz. „Anpassen“ ändert Titel, Typ, Datum, Uhrzeit, Person und Notizen. „Alle hochladen“ schreibt sie in den Kalender: Aufgaben für heute führen zu Heute zurück, sonst springt der Kalender zum Datum.

Aufgaben ohne Uhrzeit landen heute. „Vor / bis“ gilt als Frist (standardmäßig 23:59).


## 4. Gewohnheitskalender und 4×4-Widget

Tippe oben rechts in Heute auf das Ziel-Symbol oder öffne Ich → Gewohnheitskalender. Wechsle Gewohnheiten über die Reiter; „+“ legt eine eigene Gewohnheit mit Symbol und Farbe an.

Tippe im Monatsraster auf ein Datum und dann unten auf „Einchecken“, um es zu setzen oder zu entfernen. Heute und Vergangenheit sind erlaubt, Zukunft wird blockiert. Serien werden sofort neu berechnet.

Widget hinzufügen: Öffne in der App die Seite „Widget“ und tippe auf „Zum Startbildschirm hinzufügen“. Der Systemdialog zeigt eine 4×4-Vorschau; bestätige. Wenn dein Launcher kein Ein-Tipp-Anheften unterstützt, halte eine leere Stelle gedrückt → Widgets (oder Desktop-Widgets / Fenster-Widgets unter HarmonyOS) → suche „Zhaoxi“ → ziehe es heraus.

Im Widget: Reiter wechselt die Gewohnheit, Tippen auf ein Datum schaltet es direkt um, die untere Taste checkt das gewählte Datum ein (standardmäßig heute), „›“ oder der Monat öffnet den Gewohnheitskalender der App.

Kompatibilität: Android 8.0+ (4×4-Platzierung, Reiterwechsel, Datums-Check-in und Sync auf Android 16 mit Pixel Launcher getestet). Xiaomi HyperOS / MIUI und HarmonyOS 2–4 nutzen dasselbe Standard-AppWidget und sollten funktionieren, wurden aber nicht auf echten Geräten getestet. HarmonyOS NEXT (5.x) führt keine APKs mehr aus und benötigt eine eigene native HAP.


## 5. KI-Agent: eigenes Modell einbinden

Unter Ich → AI Agent gibst du Base URL (z. B. https://api.openai.com/v1 oder einen beliebigen OpenAI-Chat-Completions-kompatiblen Endpunkt), API-Key und Modellnamen ein. Tippe auf „Verbindung testen“ und dann „Speichern“.

Öffne eine Aufgabe → Details → wähle in der AI-Assistant-Karte „Ausführliche Zerlegung“, „Hausaufgaben-Hilfe“ oder „Plan entwerfen“. Das Ergebnis folgt dem Modus: Handlungsschritte und Zeitplan, Konzepterklärung mit Musterlösung oder Meilensteine und Risikopläne.

Datenschutz: Nur beim Tippen werden Titel, Typ, Zeit, Person, Notizen und Originaltext der aktuellen Aufgabe gesendet. Der API-Key bleibt auf dem Gerät, wird nie in Exporte geschrieben und läuft über keine fremden Server. Nur https ist erlaubt; für lokale Tests werden http://10.0.2.2, http://localhost und http://127.0.0.1 akzeptiert.


## 6. Abzeichen, Export und Zurücksetzen

Ich → Abzeichen schaltet dauerhaft 12 Abzeichen nach deiner längsten Serie frei: Einstieg 1 / 3 / 7 Tage; Gewohnheit 15 / 30 / 60 Tage; Langzeit 100 / 180 / 365 Tage; Lebenslang 3 / 5 / 10 Jahre.

Ich → Daten mit einem Tipp exportieren schreibt ein JSON-Backup nach Download/朝夕备份 (Ordner 朝夕备份) mit Aufgaben, Check-ins, Gewohnheiten, Spitzname und täglichen Erinnerungseinstellungen – ohne API-Key.

Alle Daten löschen entfernt Aufgaben, Check-ins, Gewohnheiten, Spitzname, Erinnerungen und KI-Konfiguration und stellt die drei Startgewohnheiten wieder her. Nicht umkehrbar – vorher exportieren.


## 7. Schnellaktionen per Langdruck auf das App-Symbol

Ein langer Druck auf das App-Symbol zeigt vier Schnellaktionen: Intelligente Zerlegung, Heutiger Check-in, Gewohnheitskalender öffnen, Rhythmus & Abzeichen ansehen.

„Heutiger Check-in“ schließt den Tages-Check-in sofort mit Konfetti ab; „Intelligente Zerlegung“ öffnet direkt die Eingabe.



## 8. FAQ

- Widget nicht zu finden? Nutze „Zum Startbildschirm hinzufügen“ auf der Widget-Seite der App. Manche Launcher bündeln Widgets unter Desktop-Widgets / Dienst-Widgets / Fenster-Widgets; die Suche nach „Zhaoxi“ ist schneller. HarmonyOS NEXT unterstützt keine APKs.
- Erinnerungen sind verspätet? Aktiviere Benachrichtigungen, exakte Alarme und Hintergrund; erlaube bei Xiaomi/Huawei Autostart und deaktiviere den Energiesparmodus.
- KI-Aufruf schlägt fehl? Prüfe, ob die Base URL mit https:// beginnt (oder eine lokale Debug-Adresse ist), Key und Modell stimmen und das Netz verfügbar ist.
- Wo liegen meine Daten? Nur im privaten Speicher des Geräts. Deinstallieren löscht sie – vorher exportieren.
- Alte Demo-Aufgaben nach Überinstallation? Die Release-Version löscht alte lokale Daten nicht automatisch; führe einmal „Alle Daten löschen“ unter Ich aus.
- Gibt es eine iOS-Version? Dies ist nur eine Android-APK; iOS bräuchte eine eigene native Swift-App.
