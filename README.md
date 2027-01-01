# Velowind

Weather for cycling, as data fields on the Hammerhead Karoo 3.

## Fields (version 0.1)

| Field | What it shows |
|---|---|
| Wind gauge | Wind speed in the middle of a tick ring. An arc and dot show where the wind hits you, from your heading at the top. Orange = headwind, green = tailwind. Gusts beside it on wide fields. |
| Headwind / tailwind | One number: how much of the wind is against you (orange) or behind you (green), in km/h. |
| Total wind speed | One number: the whole wind in km/h, whatever its direction. No colour, because orange and green mean head and tail. |
| Rain next 2 h | "30 min" under RAIN IN, orange under 30 min and red under 15, with the total in mm. Below it a bar for each 15 minutes, darker blue for heavier rain. |
| Route forecast (WIND AHEAD) | Wind and rain on the road still ahead, starting where you are, with the distance to go and your arrival time. |

### Double fields

Two values in one field: the main value big and in its colour, a smaller second value beside it. On small fields the unit and some words get shorter so both values fit.

| Field | Main value | Beside it |
|---|---|---|
| Double · Headwind + gusts | Headwind (orange) or tailwind (green) | Gusts |
| Double · Next rain + amount | Minutes until rain (red under 15, orange under 30) | Rain expected in the next 2 h, mm |
| Double · Feels like + air | Feels-like temperature | Air temperature |
| Double · Daylight left + ETA | Daylight left: green if you arrive 30+ min before dark, orange within 30 min, red after dark | Arrival time (sunset time without a route) |
| Double · Speed + headwind | Your speed (from the Karoo) | Headwind or tailwind |
| Double · Power + headwind | Your power (from the Karoo) | Headwind or tailwind |
| Double · To destination + rain | Distance to the finish (needs a route) | Minutes until rain |
| Double · ETA + sunset | Arrival time (needs a route) | Sunset time |

### Wind you feel

Forecasts give the wind 10 m above the ground. Velowind shows about 65% of it, roughly what you feel on a bike, gusts included. The wind gauge shows one number: the part of the wind against you (orange, HEAD), behind you (green, TAIL) or from the side (white by night, black by day, CROSS), whichever is strongest. You are the chevron in the middle; the arrow is the wind blowing across you.

### Power zone + wind

3-second power on a background in your power zone colour (Z1 grey, Z2 blue, Z3 green, Z4 yellow, Z5 orange, Z6 red, Z7 purple), with the headwind or tailwind in a dark pill beside it. The zones come from your Karoo rider profile.

### Karoo look

Every field uses the Karoo's layout: icon top left, title top right, main number bottom right, in the Karoo's font (IBM Plex Sans Condensed). Numbers fill the field like the Karoo's. A second value sits under the title with a small label (GUST, AIR, ETA). Only in low fields across the whole screen does it stand bottom left. The field's size decides this, never the value, so nothing moves while you ride. Where the wind is paired with speed or power, a small arrow shows where it blows. Long titles wrap onto two lines, like the Karoo's own.

The idea of pairing two values in one field comes from [Karoo Doppio](https://github.com/alex-sysmetica/karoo-doppio); Velowind's double fields are its own design and code.

Colours follow the Karoo's day/night mode.

## How the data updates

- The relative wind direction is worked out on the Karoo from its GPS heading every second, so it follows every turn without internet.
- Weather comes from [Open-Meteo](https://open-meteo.com) (free for non-commercial use) every 10 minutes, or after 5 km. The Karoo downloads it over Wi-Fi or through the phone running the Hammerhead Companion app.
- Without a connection the fields keep the last forecast. After 30 minutes an orange clock takes the icon's place, with the time of that forecast where it fits. After 2 hours the weather shows "--" with that time: no "Dry" and no wind from a forecast that has run out. Sunset stays. The route forecast gets the clock after an hour.

## Install on the Karoo

Every push to `main` builds the app on GitHub Actions and attaches `app-release.apk` to the **latest** release.

- **Repository public:** in the Hammerhead Companion app on your phone, use *Sideload app* with the APK link from the release page.
- **Repository private:** download the APK from the release (or from the build's artifacts) and install it with `adb install -r app-release.apk` while the Karoo is connected over USB.

Then on the Karoo: Profiles → choose a profile → Pages → add a field → Velowind.

## Build locally

You need the Android SDK and a GitHub token with `read:packages` (Hammerhead publishes the Karoo library on GitHub Packages). Put in `~/.gradle/gradle.properties`:

```
gpr.user=YOUR_GITHUB_USER
gpr.key=YOUR_TOKEN
```

Then run `./gradlew assembleRelease`.

The signing key `app/velowind-dev.keystore` is a development key kept in the repository, so new builds install over old ones. Replace it before publishing the app to others.

## Credits

Built on Hammerhead's [karoo-ext](https://github.com/hammerheadnav/karoo-ext) (Apache 2.0). Fonts: IBM Plex Sans Condensed, © 2017 IBM Corp., SIL Open Font License 1.1 (`app/src/main/assets/licences/IBM-Plex-OFL.txt`). The Gradle wrapper comes from Hammerhead's extension template.
