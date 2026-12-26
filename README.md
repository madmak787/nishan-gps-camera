# Nishan (निशान)

A GPS stamp camera for Android 10 and later. No ads, no account.

**Download:** [Nishan.apk](https://github.com/madmak787/nishan-gps-camera/releases/latest/download/Nishan.apk)

## What it does

- **Stamps** each photo with a map, address, coordinates, date and time, GPS accuracy, direction, weather and more. Seven layouts, in English or Hindi. The live preview is what gets saved.
- **Files photos by place**: `Pictures/Nishan/State/Area/Place name`. Name a place once and later photos there use the name.
- **Finds them again** by place, date, search or on a map.
- **Filters and edits**: twelve filters plus light, contrast, colour and warmth. A clean copy is kept, so the stamp can be changed later.
- **Downloads** a selection as a PDF report, ZIP in place folders, Google Earth map (KMZ) or Excel sheet (CSV).
- **Lines up before-and-after shots** by laying the last photo from the same spot over the camera.
- **Works offline**. The address and map are added when you are back online.

## Honest by design

- Time comes from the network or satellites when available, not the phone clock. The app shows which one was used.
- Coordinates cannot be typed in. A mock location is always marked on the stamp.
- Photos are sealed: a SHA-256 of the picture, plus its time and position, signed with a key held by the Android Keystore. *Check a photo* shows if anything changed. Apps that recompress photos, such as WhatsApp, remove the seal, so send the photo as a document.
- A seal shows that a file is unchanged since this phone made it. It is not a legal certificate, and it cannot detect a phone that has been tampered with.

## Permissions

| Permission | Why |
|---|---|
| Camera | Take photos |
| Precise location | Address, map and coordinates, only while the app is open |
| Media location | Read the position inside photos you choose to import |
| Internet | Map pictures, addresses, weather |

## Services used

- Satellite pictures: Esri World Imagery. Check [Esri's terms](https://www.esri.com/en-us/legal/terms/full-master-agreement) before any commercial release.
- Street map: OpenStreetMap, under its [tile usage policy](https://operations.osmfoundation.org/policies/tiles/).
- Weather and air quality: [Open-Meteo](https://open-meteo.com), free for non-commercial use. Position is rounded to about 1 km.
- Addresses: Android's built-in geocoder.
- Fonts: Mukta (Ek Type) and Rajdhani (Indian Type Foundry), SIL Open Font License.

## Build

Pushes to `main` compile the app, run the unit tests, then run the app on an emulator. The latest screens and logs are on the `ci-output` branch. To publish, change `VERSION` and push a commit whose message contains `[release]`. Needs the secrets `NISHAN_KEYSTORE_BASE64` and `NISHAN_KEYSTORE_PASSWORD`.
