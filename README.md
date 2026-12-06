# One Game Booster

Android game launcher and settings companion for Samsung Galaxy A55 and other Android devices. No root required.

## Included in v1
- One UI-inspired dark interface
- Target FPS profile selector: 30 / 60 / 90 / 120
- Launcher-app list with one-tap launch
- Shortcuts to Android display, battery-saver, and app settings
- Remembers the selected target FPS profile

## Important limitations
The FPS selector stores a **target profile only**. A normal third-party app without root or privileged system access cannot force another game's internal FPS cap, overclock the GPU, or guarantee 120 FPS. The display shortcut opens Android settings; choose the highest refresh rate available there. Actual FPS depends on the game, device temperature, graphics settings, and system policy.

The app does not kill background processes or claim fake FPS measurements. It uses Android's launcher activity visibility rather than requesting broad package access.

## Build APK
Every push to main starts GitHub Actions. Open Actions, select the latest Build One Game Booster APK run, and download the One-Game-Booster-debug artifact after the build succeeds.
