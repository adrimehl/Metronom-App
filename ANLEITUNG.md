# Metronom – Android-App

## Installation auf dem Handy

1. **Android Studio** installieren (developer.android.com/studio).
2. Diese ZIP entpacken und in Android Studio **File → Open** den Ordner `Metronom` wählen.
   Beim ersten Öffnen lädt Android Studio Gradle und die Bibliotheken herunter (einige Minuten).
   Falls es ein Update für das Android-Gradle-Plugin vorschlägt: annehmen.
3. Auf dem Handy den **Entwicklermodus** aktivieren:
   Einstellungen → Über das Telefon → 7× auf «Build-Nummer» tippen.
   Dann in den Entwickleroptionen **USB-Debugging** einschalten.
4. Handy per USB anschliessen, Verbindung auf dem Handy erlauben.
5. In Android Studio oben das Handy auswählen und auf den grünen **Run**-Knopf ▶ klicken.
   Die App wird installiert und bleibt danach auf dem Handy.

Alternative ohne Kabel: **Build → Build App Bundle(s) / APK(s) → Build APK(s)**,
die Datei `app/build/outputs/apk/debug/app-debug.apk` aufs Handy kopieren und dort öffnen
(Installation aus unbekannten Quellen erlauben).

## Funktionen

- Tempo 30–240 BPM: Regler, ±1/±5, Tempobezeichnungen, Tap-Tempo
- Taktart 2/4, 3/4, 4/4, 6/8 mit betontem ersten Schlag, oder ohne Akzent
- Metronom-Klick, läuft auch bei gesperrtem Bildschirm weiter (Stopp über die Benachrichtigung)
- Pendel und Schlagpunkte zur Anzeige, Bildschirm bleibt an, solange die App offen ist und läuft
- Einstellungen werden gespeichert

## Ohne Android Studio: über GitHub
Jede Änderung im Repository baut automatisch eine neue `Metronom.apk`
(Reiter **Actions**, ca. 3–4 Minuten). Herunterladen unter **Releases** und auf dem Handy öffnen.
Neue Versionen installieren sich als Update (fester Signatur-Schlüssel `app/metronom.keystore`).
Repository darum privat halten.
