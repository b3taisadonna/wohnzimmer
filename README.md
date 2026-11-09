# Wohnzimmer

Persönliches Fernsehen für Android TV. Eine Quelle, ein Bildschirm.

Anders als OwnTV gibt es keine Profile, keine Aufnahme, kein Multiview, kein Stalker-Portal und kein Kinder-PIN. Du bringst eine M3U-Playlist oder Xtream-Zugangsdaten mit. Die Beispiele (Deutsche Welle, NASA TV, gemeinfreie Kurzfilme) laufen ohne Anmeldung.

## Bedienung

- OK spielt ab
- Lange OK merkt einen Eintrag
- Bei Live wechseln Hoch und Runter den Sender
- Zurück verlässt den Player oder die Folgenliste

Zugangsdaten bleiben in der App auf dem Gerät.

## Installieren

`Wohnzimmer.apk` auf den Fernseher kopieren (USB, „Send files to TV“ oder die Downloader-App) und unbekannte Quellen erlauben. Die App erscheint im TV-Launcher unter Wohnzimmer.

## Bauen

Android SDK 34 und JDK 17.

```bash
export ANDROID_HOME=/opt/android-sdk
gradle assembleRelease
```

Das APK liegt danach unter `app/build/outputs/apk/release/`.
