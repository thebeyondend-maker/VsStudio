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
│           │   ├── core/
│           │   │   ├── Engine.kt
│           │   │   ├── Runner.kt
│           │   │   └── Toolchain.kt
│           │   └── ui/
│           │       ├── Screens.kt
│           │       ├── RunScreen.kt
│           │       ├── Console.kt
│           │       ├── Terminal.kt
│           │       └── Theme.kt
│           └── cpp/
│               ├── CMakeLists.txt
│               ├── engine.hpp
│               ├── engine.cpp
│               ├── jni.cpp
│               ├── tools.cpp
│               ├── edit.cpp
│               ├── shell.cpp
│               ├── check.c
│               └── check.h
├── gradle/wrapper/
├── .github/workflows/build.yml
├── build.gradle.kts
├── settings.gradle.kts
└── gradle.properties
```

## Language support

The editor provides syntax highlighting and project templates for Web, Python, Lua, C,
C++, Kotlin, Java, JavaScript, TypeScript, Rust, Go, Shell, Ruby, PHP, Swift, R and C#.

C and C++ use a cached local Clang toolchain: it is downloaded and unpacked once, then
reused for every build. Java/Kotlin and other external runtimes can be launched through
Termux when the Termux app and `RUN_COMMAND` integration are installed.