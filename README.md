<div align="center">

<img src="docs/hero.gif" width="600" alt="PIZZA//HACK: animated header with glitch effect">

# PIZZA//HACK

**A pizza discount code scanner for your pocket, with an 8-bit cyberpunk look.**

*It sweeps the web, filters out the noise and pings you when a code shows up for a medium pizza delivered to your door.*

[![Release](https://img.shields.io/github/v/release/JavierIH/pizza_hack?style=for-the-badge&color=ff2bd6&labelColor=07040f)](https://github.com/JavierIH/pizza_hack/releases/latest)
[![License: GPL v3](https://img.shields.io/badge/license-GPLv3-00f0ff?style=for-the-badge&labelColor=07040f)](LICENSE)
[![Android 8+](https://img.shields.io/badge/android-8.0%2B-39ff14?style=for-the-badge&logo=android&logoColor=39ff14&labelColor=07040f)](#install)
[![Kotlin + Compose](https://img.shields.io/badge/kotlin-compose-ffd500?style=for-the-badge&logo=kotlin&logoColor=ffd500&labelColor=07040f)](#build-from-source)

**[Download the APK](https://github.com/JavierIH/pizza_hack/releases/latest)**

</div>

---

```
> TARGET   YOUR CITY [POSTCODE]
> PAYLOAD  MEDIUM PIZZA @ DELIVERY
> UPLINK   coupon sites · deal communities · public channels
> STATUS   SCANNING…  ████████████░░░░  37/65 HITS
```

Pizza discount codes are scattered across coupon sites, forum threads, roundup posts hundreds of lines long and public message channels. Many have expired, are pickup-only, belong to another city, or are for the family size when all you want is a medium.

**PIZZA//HACK goes through all of it for you.** It searches several sources, pulls out every code, drops what doesn't apply to you, merges duplicates and hands you a clean list, sorted and ready to copy.

<div align="center">
<img src="docs/demo.gif" width="360" alt="Demo: code list, location editor and per-chain filter">
</div>

## Features

| | |
|---|---|
| **5 pizza chains** | Telepizza, Domino's, Papa John's, Pizzerías Carlos and Pizza Hut (Spain) |
| **Several sources** | Coupon pages, community deals, roundup threads and public channels, each one can be switched on or off |
| **Automatic classification** | Size (medium / any / other), channel (delivery / pickup) and zone (nationwide / your area / another city) |
| **No duplicates** | The same code or promo coming from several sources shows up once, from the most reliable one |
| **Your location** | Editable city, postcode and region: local deals are tagged `TU ZONA` (your area) |
| **Alerts** | Scans every 4 hours in the background and notifies you of new codes that pass your filters |
| **One tap** | Copy the code, open the deal or find the nearest store of that chain |
| **Memory** | Mark codes as used and they sink to the bottom of the list |

## How it works

```
 ┌──────────────┐   ┌──────────────┐   ┌──────────────┐   ┌──────────────┐
 │ coupon pages │   │  community   │   │   roundup    │   │    public    │
 │              │   │    deals     │   │   threads    │   │   channels   │
 └──────┬───────┘   └──────┬───────┘   └──────┬───────┘   └──────┬───────┘
        └──────────────────┴────────┬─────────┴──────────────────┘
                                    ▼
                         ┌─────────────────────┐
                         │   PARSERS (HTML)    │  title, code, price,
                         └──────────┬──────────┘  expiry and post date
                                    ▼
                         ┌─────────────────────┐
                         │     CLASSIFIER      │  size · channel · zone
                         └──────────┬──────────┘
                                    ▼
                         ┌─────────────────────┐
                         │       DEDUPE        │  same code / near-identical titles
                         └──────────┬──────────┘
                                    ▼
                         ┌─────────────────────┐
                         │  FILTERS + RANKING  │──▶  list  ·  notification
                         └─────────────────────┘
```

Everything runs **on the phone**: no server, no accounts, and nothing about you is sent anywhere. Your location is only stored in the app's preferences.

### Tags

The interface is in Spanish. This is what the tags on each card mean:

| Tag | Meaning |
|---|---|
| `CUPON` `CHOLLO` `RECOPILATORIO` … | Where the code came from: coupon page, community deal, roundup thread, and so on |
| `MEDIANA` `GENERAL` | Valid for medium pizzas, or for the whole menu |
| `NACIONAL` `TU ZONA` `VERIFICAR ZONA` `OTRA ZONA` | Nationwide, your area, check the area, another city |
| `DOMICILIO` `RECOGER/LOCAL` | Delivery, or pickup / eat-in only |
| `✓ OK` | Verified by the source |

Posts from public channels have no expiry date, so the card shows when they were posted instead (in orange once older than 60 days).

## Install

1. Download `pizza-hack-v0.1.apk` from the [latest release](https://github.com/JavierIH/pizza_hack/releases/latest).
2. Open it on your phone and allow installs from unknown sources if asked.
3. Tap **`> TARGET [EDITAR]`** in the header, enter your city, postcode and region, and hit **GUARDAR + SCAN** (save + scan).

Requires Android 8.0 or later.

## Build from source

You need JDK 17 and the Android SDK (API 35).

```bash
git clone https://github.com/JavierIH/pizza_hack.git
cd pizza_hack
./gradlew :app:assembleRelease          # APK in app/build/outputs/apk/release/
./gradlew :app:testDebugUnitTest        # tests against captured real-world HTML
```

Screenshots and GIFs are rendered without an emulator (Robolectric + Roborazzi):

```bash
./gradlew :app:recordRoborazziDebug --tests '*ScreenshotTest*'       # app/screenshots/
README_MEDIA=1 ./gradlew :app:recordRoborazziDebug --tests '*ReadmeMediaTest*'
python3 docs/make_gifs.py                                            # docs/*.gif
LIVE=1 ./gradlew :app:testDebugUnitTest --tests '*LiveScanTest*'     # scan the live sites
```

### Layout

```
app/src/main/java/dev/javierih/pizzahack/
├── data/        parsers, classifier, repository (parallel scan, cache, settings, dedupe), models
├── ui/          Compose screen, neon theme, CRT and glitch effects
├── work/        periodic background scan and notifications
└── MainActivity.kt
```

## Screenshots

<div align="center">
<img src="app/screenshots/01_home.png" width="200" alt="Home">
<img src="app/screenshots/02_dominos_codes.png" width="200" alt="Domino's codes only">
<img src="app/screenshots/04_pizza_hut.png" width="200" alt="Pizza Hut">
<img src="app/screenshots/05_location.png" width="200" alt="Location editor">
</div>

## Disclaimer

A personal project, not affiliated with any of the chains or the sites it reads; their trademarks belong to their owners. The app only reads public pages, just like you would in a browser. A code being listed doesn't mean it works: check the terms and that your local store accepts it.

## License

[GNU General Public License v3.0](LICENSE). You can use, study, modify and share this code; if you distribute a modified version, it must stay under GPL v3 with its source code available.

<div align="center">

```
 ▄▄▄  END OF TRANSMISSION  ▄▄▄
```

</div>
