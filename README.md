# Use By Date for Android

An accessible, open-source Android app project for scanning package dates, identifying packaged foods by barcode, comparing product information, and checking whether a produce photo is clear enough to assess.

## Current features

- CameraX live package text scanning with ML Kit OCR.
- A short OCR buffer helps pair a label with a date read in nearby frames.
- The app pauses the camera and speaks the date immediately after confirmation. Use **Hear date again** to replay it or **Keep scanning** to start another scan.
- If a date is found but its label is unclear, the app asks the user to choose the label before saving.
- CameraX and ML Kit barcode scanning, with product lookup through Open Food Facts.
- Spoken Nutri-Score and NOVA meanings, with a fuller explanation on demand.
- Nutrient amounts per 100 grams or 100 millilitres and per serving, when available, with a read-aloud button.
- Higher-rated alternatives in the selected country. The search starts with the most specific category and labels any results from a broader category.
- Retailers are shown when recorded in Open Food Facts. Store records are not live stock checks.
- Saved foods are stored on the device and can be reviewed or removed.
- Light, dark and system themes. Plum and purple colours follow the TrueBearing palette.
- A start sound, repeating search ticks and vibrations, faster pulses when a likely target is detected, and a distinct capture chime and stronger vibration. Sounds and vibrations have separate switches.
- Accessibility announcements and text-to-speech when no screen reader is active.

## Produce photo status

This source currently checks photo brightness, glare and blur locally and gives retake guidance. **It does not contain a produce freshness AI model.** No on-device model has been selected or added yet, so the app must not report whether produce is fresh or spoiled.

## Product data and network use

Barcode recognition runs on the device. Product lookup and product comparisons require an internet connection and use the Open Food Facts database. Product data is community-maintained and can be incomplete or incorrect. Country and retailer records describe database listings. Check with the retailer for stock.

Open Food Facts structured search currently uses its v2 search endpoint because the documented v3 API does not provide structured search. Open Food Facts marks v2 as deprecated, so this integration may need updating as its search service changes.

Open Food Facts database content is licensed under the Open Database License (ODbL), with individual database contents under the Database Contents License. The app identifies Open Food Facts as the source. Review the [Open Food Facts reuse guidance](https://openfoodfacts.github.io/documentation/docs/Product-Opener/api/tutorials/license-be-on-the-legal-side/) before distributing a build.

## Build

Use Gradle 9.6 or newer, Android Gradle Plugin 9.5.0 and Android SDK Platform 37.1. You can open the project in a compatible Android Studio release and let Gradle sync. On Paula's PC, Build and Install.cmd uses the tools already present from the BackTalk build, installs SDK Platform 37.1 if needed, builds a debug APK and installs it on the single authorised USB device. It requires access to the SDK and Maven repositories for the first build.

Camera, product lookup, speech, sound and vibration can be checked on an Android phone after installation.

## Licence

The app source is licensed under the MIT License. Open Food Facts data has its own licences as described above.
