# Watch Drift Android App

Android aplikace pro měření odchylky náramkových hodinek z fotografie ciferníku a odpovědi vyhodnocené AI.

## Rozsah MVP

- Vyfotit ciferník hodinek.
- Uložit čas pořízení (EXIF + fallback do metadat aplikace).
- Sdílet obrázek s promptem do WhatsAppu.
- Vložit odpověď z WhatsAppu a zpracovat hodnoty odchylky.
- Ukládat lokální historii (další fáze).

## Technologie

- Kotlin
- Jetpack Compose
- CameraX
- ExifInterface

## Požadavky pro build

- Android Studio Iguana nebo novější
- Android SDK Platform 35
- JDK 17+

## Build a spuštění

1. Otevřete projekt v Android Studiu.
2. Nechte Gradle stáhnout závislosti a dokončit synchronizaci.
3. Spusťte aplikaci na emulátoru nebo zařízení s Androidem 8+.

## Poznámka k VS Code

Repozitář je připravený pro vývoj ve VS Code, ale první kompletní Gradle sync je nejsnazší v Android Studiu.
