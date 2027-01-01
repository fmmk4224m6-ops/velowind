# Velowind: handoff notes

Use this file to continue Velowind work in a new chat. It covers what has been built, the design decisions, and how building and updating work.

## What Velowind is

Velowind is an extension for the Hammerhead Karoo 3 bike computer. It shows wind and weather while you ride:
- wind direction relative to you
- wind speed and gusts
- rain in the next 2 hours
- a route forecast timed to when you reach each part of the route
- extra conditions (sunset, UV, air quality, feels-like temperature, humidity)

It started as a free, more modern replacement for a paid wind app plus Windy.

- Code: https://github.com/fmmk4224m6-ops/velowind (public, branch `main`)
- Design mockups: the "Velowind concept" canvas artifact in Claude, boards Main and V2 to V8
- Current version: 0.1.10 (second draft of the Karoo look)

## How it works

- **Platform:** Android, using Hammerhead's karoo-ext SDK 1.1.10. Every field is drawn as a picture with Android Canvas and refreshed once a second, which is the most the Karoo accepts.
- **Weather:** from Open-Meteo, which is free and needs no key.
  - Current conditions plus rain in 15-minute steps for the next 2 hours.
  - European AQI from Open-Meteo's air-quality API.
  - Requests go through the Karoo's own internet, over Wi-Fi or the phone via the Companion app.
  - Weather refreshes every 10 minutes, or when you have moved more than 5 km.
- **Route forecast:** when you navigate a route, the route line is split into 16 points. Velowind downloads an hourly forecast for each point and uses the one for the time you'll reach it, based on your average speed (25 km/h until you have one). It refreshes every 30 minutes.
- **Ride values from the Karoo:** speed, power, 3-second power, distance to destination, time to destination, and the power zones from the Karoo rider profile.
- **Day and night:** colours follow the Karoo's day/night mode. Night mode has a pure black background.

## Fields (all in the Karoo's field list under Velowind)

| Field | Shows |
|---|---|
| Wind gauge (WIND) | Tick ring with the wind speed in the middle. An arc and dot run from your heading (top) to where the wind comes from. |
| Headwind / tailwind | How much of the wind is against you or behind you. |
| Total wind speed (TOTAL WIND) | The whole wind, no colour. |
| Rain next 2 h (RAIN 2 H) | One bar per 15 minutes, darker blue for heavier rain, with clock times and "Starts in N min". |
| Next rain | Minutes until rain. |
| Sunset | Sunset time, with the daylight left. |
| UV | UV index, with low / moderate / high. |
| Air quality | European AQI, with good / fair / moderate / poor. |
| Feels like | Feels-like temperature, with the air temperature. |
| Humidity | Relative humidity. |
| Route forecast | Wind and rain along the route as smooth gradient curves. An arrow shows your position, the ridden part is dimmed, and 0 / middle / end km are shown. |
| Double · Headwind + gusts | Headwind/tailwind, with the gusts. |
| Double · Next rain + amount | Minutes until rain, with the mm expected in the next 2 h. |
| Double · Feels like + air | Feels-like temperature, with the air temperature. |
| Double · Daylight left + ETA | Daylight left, with the arrival time (sunset time without a route). |
| Double · Speed + headwind | Speed, with the headwind/tailwind. |
| Double · Power + headwind | Power, with the headwind/tailwind. |
| Double · To destination + rain (DIST REMAIN) | Distance to the finish, with minutes until rain. |
| Double · ETA + sunset | Arrival time, with the sunset. |
| Power zone + wind (3S POWER) | 3-second power on the zone colour, with the wind in a dark pill. |

## Design decisions (from the owner's comments)

- **Karoo look (v8):** every field matches the Karoo's own fields.
  - Font: IBM Plex Sans Condensed, bundled under the OFL licence.
  - Layout: icon top-left, title top-right in capitals, main number bottom-right with no unit, second value bottom-left.
  - Long titles wrap onto two lines, using the Karoo's words where they exist (DIST REMAIN, ETA).
  - Second draft (0.1.10): numbers in Regular weight filling the field, titles in Medium at Karoo size. The second value is a small label over its number, bottom left; in narrow fields (under 200 px) it moves under the title. Wind pairs get a small arrow showing where the wind blows.
  - Title text is white at night and black by day. Icons are mint (#7FD3B5 at night, #138A6A by day).
- **Wind colours:** orange means headwind, green means tailwind, white (black by day) means crosswind (60° to 120° off your heading). This applies to the number, the arc and dot, and the words. There is no wind-strength legend.
- **Rain countdown colour:** red under 15 min, orange from 15 to 30 min, green from 30 min.
- **Rain bars:** heavier rain is darker blue and light rain is a lighter blue.
  - Night: #A9C6F6 to #2F6BFF.
  - Day: #C9DAF5 to #1B47B8.
- **Route charts:** continuous gradient lines, a position arrow, and 0 / middle / end km labels. There is no "rain when you get there" text.
- **Wind gauge side text:** shows the side the wind hits you from without the word "from" (e.g. "FRONT RIGHT").
- **Double fields (v6):** the main value is big and in its colour, and the second value is smaller beside it. The idea comes from the Karoo Doppio project, but Velowind's code is its own.
- **Daylight colour:**
  - With a route: green if you arrive 30+ min before sunset, orange within 30 min, red after dark.
  - Without a route: green with 1 h or more of daylight left, otherwise orange.
- **Power zone field (v7):**
  - Uses 3-second power.
  - The whole field fills with the zone colour, with no zone label.
  - Zone colours are the same by day and by night: Z1 #A7B0BB, Z2 #4EA8F5, Z3 #5CCB7E, Z4 #F5D04B, Z5 #F0A04B, Z6 #F0645A, Z7 #B27CF2.
  - Text on the coloured fill is black, and the wind sits in a black pill.
  - Still to do: match these colours to the Karoo's exact zone colours. The owner's photo showed a mint fill, but the zone it belongs to is unknown.

## Version 9 (gauge, rain, route)

- **Wind at bike height:** all wind numbers are 65% of the 10 m forecast (`WindMath.BIKE_HEIGHT_FACTOR`).
- **Wind gauge:** one number only, the head, tail or cross part, whichever is strongest, with HEAD / TAIL / CROSS. The owner asked for no side text ("FROM FRONT RIGHT") and no total wind speed or gusts on the gauge.
- **Rain 2 h:** minutes until rain as the big number, total mm and chance of rain beside it, bars paler when less likely, "now" under the first bar.
- **Route forecast:** standard header, crosswind as a white bar, distance and arrival time at the middle and end, rain strip in short fields.
- **Waiting:** a dimmed "--" in the number's place.
- **Efficiency:** two reused pictures per field, unchanged frames not sent (resent every 30 s), heading smoothed and held under 5 km/h, last weather kept for 30 min across restarts, preview flag per drawing thread.

## Version 10 (design review, January 2027)

- **Honest age:** `FieldState.of` drops a forecast after 2 h; `Palette.age` tells every field. Rain needs a forecast that reaches 2 h ahead (`Weather.knowsRain`); 5 hours are downloaded, 2 are shown, and the first bar is always now.
- **Layout by field size only:** the second value is under the title, or bottom left in low fields across the whole screen. Live numbers pass `sizeFor`, so they keep their size when they gain a digit.
- **Day colours** are at least 6 to 1 on white for orange, green and red.
- **Wind gauge** has its own half-width layout. **Route forecast** shows the road ahead only (`RouteChart.ahead`), with HEAD, TAIL and CROSS written in the chart. Both replace the version 9 drawings.
- **Total wind speed** has no colour. The chance of rain is no longer shown.

## Build, release and update

- **Building:** GitHub Actions builds on every push to `main` (`.github/workflows/build.yml`).
  - It runs the unit tests and builds the release APK.
  - It publishes `app-release.apk` and `manifest.json` to the release tagged `latest`.
  - The version is `0.1.<build number>`.
- **Karoo updates:** the Karoo checks `manifest.json` (its URL is in the AndroidManifest meta-data `MANIFEST_URL`) and offers updates by itself. This needs the repo to stay public.
- **First install:** sideload the APK link with the Hammerhead Companion app, or use `adb install -r app-release.apk`.
- **Signing:** uses a development keystore committed at `app/velowind-dev.keystore`. Replace it before giving the app to other people.
- **Local builds:** need a GitHub token with `read:packages` for the karoo-ext package (`gpr.user` / `gpr.key` or `GPR_USER` / `GPR_KEY`).

## Code map

- `app/src/main/kotlin/com/velowind/`:
  - `VelowindExtension.kt`: the list of fields.
  - `weather/`: Open-Meteo requests, parsing, and the wind maths.
  - `route/`: polyline decoding and the route forecast.
  - `ride/`: Karoo ride values, zones, and pair helpers.
  - `render/`: drawing (`Draw.kt`, `RouteDraw.kt`, `Palette.kt`, `Fonts.kt`, `Icons.kt`).
  - `fields/`: one class per field.
- `app/src/main/res/xml/extension_info.xml`: the fields the Karoo lists.
- `app/src/test/`: unit tests (wind maths, route, pairs, zones).

## Ideas not built yet

- A best-loop direction field (clockwise or anticlockwise, depending on the wind).
- A full wind page.
- Miles and imperial units (everything is metric now).
- Karoo-exact zone colours, and a photo check of v0.1.8 on the device.
- Road testing, planned for after winter.
