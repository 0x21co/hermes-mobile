# Third-party components

Hermes 0x21 is licensed under the [Apache License 2.0](LICENSE). It builds on Hermes Mobile by M57 (Hy4ri), see
[NOTICE](NOTICE). The app links the open source libraries below. The exact versions are pinned in
[`gradle/libs.versions.toml`](gradle/libs.versions.toml). Each library keeps its own license, which you can read in
its repository or Maven artifact.

| Component | License |
| --- | --- |
| AndroidX, Jetpack Compose, Material 3, Navigation3, Room, DataStore, Media3 | Apache License 2.0 |
| Kotlin, kotlinx.coroutines, kotlinx.serialization | Apache License 2.0 |
| OkHttp, Retrofit | Apache License 2.0 |
| Coil | Apache License 2.0 |
| UnifiedPush connector | Apache License 2.0 |
| JSch (mwiede fork) | BSD-style license |
| SQLCipher for Android (Zetetic) | BSD-style license, with the Apache License 2.0 for the Android bindings |
| LaTeX rendering libraries (`io.github.huarangmeng:latex-*`) and the bundled KaTeX fonts | See the upstream repositories |
| LeakCanary (debug builds only) | Apache License 2.0 |

Test-only libraries (JUnit, MockK, Turbine, MockWebServer, Espresso) are not part of the shipped app.

"Hermes" is a name used by Nous Research for Hermes Agent, and "Gemini" is a name used by Google. Both are used only to
describe compatibility.
