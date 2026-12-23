// What the release build reads from CI (its version and signing key), kept apart from tv/build.gradle.kts so it's unit-tested:
//   ./gradlew -p buildSrc test
plugins { `kotlin-dsl` }
repositories { mavenCentral() }
dependencies { testImplementation("junit:junit:4.13.2") }
