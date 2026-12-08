# Trace Studio

PWA oraz natywna obudowa Android APK (WebView).

## APK
Każdy push zmieniający `android/**` uruchamia GitHub Actions. Gotowy plik APK pojawi się w zakładce Actions jako artefakt `Trace-Studio-APK`.

Aplikacja ładuje stronę HTTPS: https://k1ll3ryt.github.io/TraceStudio/

## Budowa lokalna
Wymagane JDK 17 i Gradle 8.9+:
`cd android && gradle assembleDebug`
