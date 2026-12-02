# Third-party licenses

GRAPE2TV is a fork of CleanYourTV and stays under the MIT License of the upstream project (see [LICENSE](LICENSE)). It is **not** an all-rights-reserved project. The notices of the upstream author are kept unchanged.

The third-party components below keep their own copyright and license. This list is a good-faith summary and may not name every transitive dependency; run
`./gradlew app:dependencies` (Android) or `npm ls` (web) for the exact tree.

| Component | License | Copyright holder |
|---|---|---|
| CleanYourTV by Gathin (https://github.com/Gathin23/cleanyourtv) — upstream of this fork | MIT | Gathin — notice kept in [LICENSE](LICENSE) |
| Outfit typeface (app/src/main/res/font/outfit.ttf) | SIL OFL 1.1 | The Outfit Project Authors — see [FONT-LICENSE-OFL.txt](FONT-LICENSE-OFL.txt) |
| Fluent Emoji 3D (Halloween skin pictures) | MIT | Microsoft Corporation — see [ICONS-LICENSE-FLUENT-EMOJI.txt](ICONS-LICENSE-FLUENT-EMOJI.txt) |
| AndroidX recyclerview 1.3.2, dynamicanimation 1.0.0 | Apache-2.0 | The Android Open Source Project / Google |
| Gradle Wrapper | Apache-2.0 | Gradle, Inc. |
| JUnit 4.13.2 (tests only, not distributed) | EPL-1.0 | JUnit contributors |

Apache-2.0: full text in [LICENSES/Apache-2.0.txt](LICENSES/Apache-2.0.txt). Licensed under the Apache License, Version 2.0; you may not use these files except in compliance with the License. Software is distributed on an "AS IS" BASIS, without warranties or conditions of any kind.

## External services (not bundled)

The app calls the services below over the network. No code or data from them is bundled; use is subject to each
provider's own terms, and API keys are supplied by the user where required.

- Open-Meteo (weather, geocoding), ipwho.is (approximate location)
- Wikimedia API, Bing daily image, picsum.photos (wallpapers and captions)
