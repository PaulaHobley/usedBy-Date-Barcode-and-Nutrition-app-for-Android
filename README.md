# Use By Date for Android

An open-source Android app designed to help people read printed food dates, identify packaged foods by barcode, and explore nutrition information.

**Development status: public testing.** Printed-date recognition is still experimental, particularly on dotted, faint, reflective or curved packaging.

## Get the app

Download an APK from [GitHub Releases](https://github.com/PaulaHobley/usedBy-Date-Barcode-and-Nutrition-app-for-Android/releases). Android 8.0 or later is required.

Allow camera access when prompted. Barcode product lookup needs an internet connection; printed-text recognition runs on the phone.

## Date scanning

- Recognises use-by, best-before, packed-on and other supported date labels.
- Attempts automatic focus and zoom, checks different text orientations, and can re-read an enlarged area around a date clue.
- Uses repeated readings before accepting a result.
- Gives completed date announcements priority over positioning guidance and stops guidance after a result is accepted.
- Provides **Repeat last date** and retains the last recognised date as accessible text on the result and home screens.
- Lets users save complete dates locally. If the label is unclear, the user must choose it before saving.
- Announces readings requiring character correction as **Possible** and requires confirmation when saving.

The scanner does not invent missing years or turn partial readings into complete dates. Reading a date does not establish whether food is safe to eat.

## Accessibility and feedback

Automatic speech uses Android's text-to-speech engine independently of a particular screen reader. Accessibility text remains available for screen readers and braille services. The app avoids deliberately sending a duplicate accessibility announcement when direct speech succeeds.

Search sounds and vibration pulses indicate scanning progress, with a distinct capture cue. Sound and vibration have separate settings. Light, dark and system themes are available.

Automatic camera adjustments are intended to reduce precise manual positioning, although some positioning prompts remain.

## Barcodes and nutrition

Barcode lookup uses [Open Food Facts](https://world.openfoodfacts.org/) to provide product names, available nutrition information, Nutri-Score and NOVA explanations, and comparisons with alternatives in the selected country. Foods can be saved locally.

Community-maintained product data can be incomplete or incorrect. Retailer listings are not live stock checks. An ordinary product barcode lookup does not supply the printed date on an individual package.

## Diagnostic mode

**Diagnostic mode (testing only)** is off by default and can be enabled in the date-scanning screen.

It records local details about recognised text, parsing decisions, focus and zoom, result acceptance, and speech requests and completion. It also speaks incomplete readings with the explicit introduction **Partial reading, testing only**, followed by **Not validated**.

Diagnostic partial readings cannot be saved as confirmed dates. Logs remain in the app's private storage, have bounded retention, and are not automatically uploaded. They can contain text seen by the camera.

## Testing and known limitations

The 4 December 2026 development build was tested on a Samsung SM-S911B running Android 17 with BackTalk enabled:

- All 35 computer-based parser, tracking, geometry and zoom checks passed.
- All 26 parser cases rerun on the phone passed.
- On-phone tests confirmed speech-engine completion, suppression of late guidance, accessible last-date text and live camera OCR activity.
- Of 53 synthetic image fixtures, 44 met their expected parsing outcomes. All nine remaining failures involved dotted print.

The image fixtures are synthetic text examples, not photographs of the tester's cans. Personal can photographs are excluded from public test material.

These results are not a real-product accuracy estimate. Braille hardware, other screen readers and other phones still need testing.

### Manual package testing

The following results were reported by the tester on 4 December 2026:

- **Yoghurt:** the Android app found the date but not its label. The tester's iPhone app found both.
- **Milk:** the Android app found the date but not its label. No comparison result was reported for this package.
- **Large can:** the Android app did not find the date; the tester's iPhone app did.
- **Small can:** none of the apps tried, including Zuzanka, found the date.

These are individual observations, not a controlled comparison or a measured accuracy rate. Exact products, printed text, app versions and scan conditions were not recorded with the report. The results show that recognising a date and identifying its label need to be evaluated separately. Missing labels and difficult can stamps remain priorities for improvement.

Earlier public testing reported the phone sleeping during scanning and rotation returning the app to its home screen. Those scenarios remain open and require fixing.

The produce-photo feature checks brightness, glare and blur only. **It does not assess freshness or identify spoiled food. This has not yet been manually tested. No produce freshness model is included.**

## Building and contributing

The development build was built with Gradle 9.8.2, Android Gradle Plugin 9.5.0 and Android SDK Platform 37.1. Dependency versions are declared in the Gradle files.

Run `gradle assembleDebug` from the project root using the matching build tools. The Windows helper script depends on locally configured tool paths.

Regression checks are in `reference tests`. Android instrumentation tests and synthetic OCR fixtures are in `app/src/androidTest`.

Useful issue reports include the app version, phone and Android version, screen reader, printed date and label, and what the app announced. Share diagnostic logs or packaging photographs only when you are comfortable doing so and have permission to share them.

## Licence and data sources

App source is licensed under the [MIT License](LICENSE).

Open Food Facts data has separate licences: the Open Database License for the database and the Database Contents License for individual contents. See its [licensing and attribution guidance](https://openfoodfacts.github.io/openfoodfacts-server/api/tutorials/license-be-on-the-legal-side/).
