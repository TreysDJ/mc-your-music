plugins {
    java
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

repositories {
    mavenCentral()
}

dependencies {
    compileOnly("org.jetbrains:annotations:26.0.2-1")
    implementation("org.xerial:sqlite-jdbc:3.51.3.0")
    implementation("org.apache.commons:commons-compress:1.28.0")
    implementation("org.tukaani:xz:1.10")
    implementation("org.gagravarr:vorbis-java-core:0.8")
    implementation("com.fasterxml.jackson.core:jackson-databind:2.17.2")
}
