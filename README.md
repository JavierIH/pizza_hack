<div align="center">

<img src="docs/hero.gif" width="600" alt="PIZZA//HACK: cabecera animada con efecto glitch">

# PIZZA//HACK

**Escáner de códigos de descuento para pizza, en tu bolsillo y con estética cyberpunk de 8 bits.**

*Rastrea la red, filtra el ruido y te avisa cuando aparece un código para tu pizza mediana a domicilio.*

[![Release](https://img.shields.io/github/v/release/JavierIH/pizza_hack?style=for-the-badge&color=ff2bd6&labelColor=07040f)](https://github.com/JavierIH/pizza_hack/releases/latest)
[![Licencia: GPL v3](https://img.shields.io/badge/licencia-GPLv3-00f0ff?style=for-the-badge&labelColor=07040f)](LICENSE)
[![Android 8+](https://img.shields.io/badge/android-8.0%2B-39ff14?style=for-the-badge&logo=android&logoColor=39ff14&labelColor=07040f)](#-instalación)
[![Kotlin + Compose](https://img.shields.io/badge/kotlin-compose-ffd500?style=for-the-badge&logo=kotlin&logoColor=ffd500&labelColor=07040f)](#-compilar-desde-el-código)

**[⬇ Descargar APK](https://github.com/JavierIH/pizza_hack/releases/latest)**

</div>

---

```
> TARGET   TU CIUDAD [CP]
> PAYLOAD  PIZZA MEDIANA @ DOMICILIO
> UPLINK   chollometro · picodi · discoup · telegram
> STATUS   ESCANEANDO…  ████████████░░░░  37/65 HITS
```

Los códigos de descuento de pizza están repartidos entre webs de cupones, hilos de foros, recopilatorios de cientos de líneas y canales de Telegram. Muchos están caducados, solo valen para recoger, son de otra ciudad o son para la familiar cuando tú quieres una mediana.

**PIZZA//HACK lo revisa todo por ti.** Busca en cuatro fuentes, saca cada código, descarta lo que no te sirve, quita duplicados y te deja una lista limpia, ordenada y lista para copiar.

<div align="center">
<img src="docs/demo.gif" width="360" alt="Demo: lista de códigos, editor de ubicación y filtro por cadena">
</div>

## ⚡ Qué hace

| | |
|---|---|
| 🍕 **5 cadenas** | Telepizza, Domino's, Papa John's, Pizzerías Carlos y Pizza Hut |
| 📡 **4 fuentes** | Chollometro (cupones, chollos y megarecopilatorios), Picodi, Discoup y canales públicos de Telegram |
| 🧠 **Clasificación automática** | Tamaño (mediana / general / otra), canal (domicilio / recoger) y zona (nacional / tu zona / otra ciudad) |
| 🧹 **Sin duplicados** | Fusiona el mismo código o la misma promo aunque venga de varias fuentes, y se queda con la más fiable |
| 📍 **Tu ubicación** | Ciudad, código postal y región editables: las ofertas locales se marcan como `TU ZONA` |
| 🔔 **Avisos** | Revisa cada 4 horas en segundo plano y te notifica los códigos nuevos que pasan tus filtros |
| 📋 **Un toque** | Copia el código, abre la oferta o busca el local de la cadena más cercano |
| ✅ **Memoria** | Marca códigos como usados y bajan al final de la lista |

## 🔍 Cómo funciona

```
 ┌─────────────┐   ┌──────────┐   ┌──────────┐   ┌──────────────┐
 │ Chollometro │   │  Picodi  │   │ Discoup  │   │   Telegram   │
 │ cupones     │   │          │   │          │   │ @chollometro │
 │ chollos     │   │          │   │          │   │ @chollos     │
 │ recopilat.  │   │          │   │          │   │ @descuentos  │
 └──────┬──────┘   └────┬─────┘   └────┬─────┘   └──────┬───────┘
        └───────────────┴──────┬───────┴────────────────┘
                               ▼
                    ┌─────────────────────┐
                    │   PARSERS (HTML)    │  extrae título, código, precio,
                    └──────────┬──────────┘  caducidad y fecha
                               ▼
                    ┌─────────────────────┐
                    │     CLASSIFIER      │  tamaño · canal · zona
                    └──────────┬──────────┘
                               ▼
                    ┌─────────────────────┐
                    │       DEDUPE        │  mismo código / títulos casi iguales
                    └──────────┬──────────┘
                               ▼
                    ┌─────────────────────┐
                    │  FILTROS + ORDEN    │──▶ 📱 lista   🔔 notificación
                    └─────────────────────┘
```

Todo ocurre **en el móvil**: no hay servidor, no hay cuentas y no se envían datos a ningún sitio. Tu ubicación solo se guarda en las preferencias de la app.

### Etiquetas

| Etiqueta | Significado |
|---|---|
| `CUPON` `CHOLLO` `RECOPILATORIO` `PICODI` `DISCOUP` `TELEGRAM` | De dónde salió |
| `MEDIANA` `GENERAL` | Vale para medianas, o para toda la carta |
| `NACIONAL` `TU ZONA` `VERIFICAR ZONA` `OTRA ZONA` | Dónde se puede usar |
| `DOMICILIO` `RECOGER/LOCAL` | Envío a casa, o solo recoger / comer allí |
| `✓ OK` | Verificado por la fuente |

Los mensajes de Telegram no tienen fecha de caducidad, así que en su lugar se muestra cuándo se publicaron (y en naranja si tienen más de 60 días).

## 📲 Instalación

1. Descarga `pizza-hack-v0.1.apk` desde la [última release](https://github.com/JavierIH/pizza_hack/releases/latest).
2. Ábrelo en el móvil y permite instalar apps de origen desconocido si te lo pide.
3. Toca **`> TARGET [EDITAR]`** en la cabecera, pon tu ciudad, código postal y región, y pulsa **GUARDAR + SCAN**.

Necesita Android 8.0 o superior.

## 🛠 Compilar desde el código

Necesitas JDK 17 y el Android SDK (API 35).

```bash
git clone https://github.com/JavierIH/pizza_hack.git
cd pizza_hack
./gradlew :app:assembleRelease          # APK en app/build/outputs/apk/release/
./gradlew :app:testDebugUnitTest        # tests con HTML real capturado
```

Las capturas y los GIF se renderizan sin emulador (Robolectric + Roborazzi):

```bash
./gradlew :app:recordRoborazziDebug --tests '*ScreenshotTest*'       # app/screenshots/
README_MEDIA=1 ./gradlew :app:recordRoborazziDebug --tests '*ReadmeMediaTest*'
python3 docs/make_gifs.py                                            # docs/*.gif
LIVE=1 ./gradlew :app:testDebugUnitTest --tests '*LiveScanTest*'     # escaneo contra las webs reales
```

### Estructura

```
app/src/main/java/dev/javierih/pizzahack/
├── data/
│   ├── ChollometroParser.kt   cupones, búsqueda y recopilatorios de Chollometro
│   ├── OtherParsers.kt        Picodi, Discoup y Telegram
│   ├── Classifier.kt          tamaño, canal, zona y precio a partir de texto libre
│   ├── DealRepository.kt      escaneo en paralelo, caché, ajustes y deduplicado
│   └── Models.kt              Deal, Chain, Zone, Location…
├── ui/                        Compose: pantalla, tema neón, efectos CRT y glitch
├── work/ScanWorker.kt         escaneo periódico y notificaciones
└── MainActivity.kt
```

## 🖼 Capturas

<div align="center">
<img src="app/screenshots/01_home.png" width="200" alt="Inicio">
<img src="app/screenshots/02_dominos_codes.png" width="200" alt="Solo códigos de Domino's">
<img src="app/screenshots/04_pizza_hut.png" width="200" alt="Pizza Hut">
<img src="app/screenshots/05_location.png" width="200" alt="Editor de ubicación">
</div>

## ⚠️ Aviso

Proyecto personal sin relación con ninguna de las cadenas ni con las webs consultadas; sus marcas pertenecen a sus dueños. La app solo lee páginas públicas, como lo harías tú desde el navegador. Que un código aparezca no garantiza que funcione: comprueba las condiciones y que tu local lo acepta.

## 📜 Licencia

[GNU General Public License v3.0](LICENSE). Puedes usar, estudiar, modificar y compartir este código; si distribuyes una versión modificada, tiene que seguir siendo GPL v3 y con el código fuente disponible.

<div align="center">

```
 ▄▄▄  END OF TRANSMISSION  ▄▄▄
```

</div>
