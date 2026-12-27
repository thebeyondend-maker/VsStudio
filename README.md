# VsStudio

Android IDE project built with Jetpack Compose, Kotlin and a C++17 engine.

```text
VsStudio/
├── app/
│   └── src/
│       └── main/
│           ├── AndroidManifest.xml
│           ├── java/com/mobileide/
│           │   ├── MainActivity.kt
│           │   ├── IdeViewModel.kt
│           │   ├── core/Engine.kt
│           │   └── ui/Screens.kt
│           └── cpp/
│               ├── CMakeLists.txt
│               ├── engine.hpp
│               ├── engine.cpp
│               └── jni.cpp
├── gradle/wrapper/
├── .github/workflows/build.yml
├── build.gradle.kts
├── settings.gradle.kts
└── gradle.properties
```