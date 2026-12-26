# Phulwari (फुलवारी)

A photo diary for Anganwadi workers. Each photo carries the work done, the centre, the place on a map, the date and the time. Hindi and English. Android 10 and later. No ads, no account.

**This is not a government app.** It is not connected to Poshan Tracker and sends nothing to it.

**Download:** [Phulwari.apk](https://github.com/madmak787/nishan-gps-camera/releases/latest/download/Phulwari.apk)

## What it does

- **Pick the work, take the photo.** Twelve kinds of work, such as hot cooked meal, pre-school learning, take-home ration, growth check and home visit.
- **Today list** shows which daily work has a photo and which is left.
- **Month report** makes a PDF with a summary table (days, photos, average present) and one photo of each work a day.
- **Stamps** each photo with work, centre name and code, people present, address, coordinates, map, date and time. Seven layouts.
- **Files photos by place and work**: `Pictures/Phulwari/State/Area/Place/Work`, with place, date, map and search views in the app.
- **Hides faces** so photos of children can be shared more safely.
- **Small photos by default**, for slow internet. Works offline and adds the address later.
- **Downloads** a selection as PDF, ZIP, Excel sheet (CSV) or Google Earth map (KMZ).

## Honest by design

- Time comes from the network or satellites when available, not the phone clock. The app shows which one was used.
- Coordinates cannot be typed in. A mock location is always marked on the stamp.
- Photos are sealed: a SHA-256 of the picture, plus its time and position, signed with a key held by the Android Keystore. *Check a photo* shows if the picture changed. Apps that recompress photos, such as WhatsApp, remove the seal, so send the photo as a document.
- A seal shows that a file is unchanged since this phone made it. It is not a legal certificate, and it cannot detect a phone that has been tampered with.
- Hidden faces are averaged into large blocks in the shared photo. The clean copy inside the app still has them, so photos can be edited later. Turn off *Keep a clean copy* to stop keeping it.

## Permissions

| Permission | Why |
|---|---|
| Camera | Take photos |
| Precise location | Address, map and coordinates, only while the app is open |
| Media location | Read the position inside photos you choose to import |
| Internet | Map pictures, addresses, weather |

## Services used

- Satellite pictures: Esri World Imagery. Check [Esri's terms](https://www.esri.com/en-us/legal/terms/full-master-agreement) before wide or commercial distribution.
- Street map: OpenStreetMap, under its [tile usage policy](https://operations.osmfoundation.org/policies/tiles/).
- Location: Google Play services when available, else Android's own GPS.
- Weather and air quality (off by default): [Open-Meteo](https://open-meteo.com), free for non-commercial use.
- Addresses: Android's built-in geocoder.
- Fonts: Mukta (Ek Type) and Rajdhani (Indian Type Foundry), SIL Open Font License.

## Build

Pushes to `main` compile the app, run the unit tests, then run the app on an emulator. The latest screens and logs are on the `ci-output` branch. To publish, change `VERSION` and push a commit whose message contains `[release]`. Needs the secrets `NISHAN_KEYSTORE_BASE64` and `NISHAN_KEYSTORE_PASSWORD`.
