plugins {
    id("java")
    id("com.gradleup.shadow") version "9.4.2"
}

group = "bro.maks"
version = "0.0.1"

// Match the recommended runtime for the targeted Paper version.
java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

repositories {
    // Define where Gradle should look for your dependencies
    mavenCentral() // Standard Maven central repository
    maven {
        name = "papermc"
        url = uri("https://repo.papermc.io/repository/maven-public/")
    }
}

dependencies {
    // Define your project's dependencies
    // 'compileOnly' is equivalent to Maven's 'provided' scope
    compileOnly("io.papermc.paper:paper-api:26.1.2.build.+")
    // If your plugin uses other libraries, add them as 'implementation("groupId:artifactId:version")'
    // For example:
    // implementation("com.google.guava:guava:32.1.3-jre")

    implementation(platform("software.amazon.awssdk:bom:2.20.56"))
    implementation("software.amazon.awssdk:s3")

    implementation("com.fasterxml.jackson.core:jackson-databind:2.17.2")
    testImplementation(platform("org.junit:junit-bom:5.10.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
}

// Task to copy the built JAR directly to the local development server.
tasks.register<Copy>("deployPlugin") {
    from(tasks.shadowJar.map { it.archiveFile.get().asFile })
    into(layout.projectDirectory.dir("server/plugins"))
    rename { "YourMusic.jar" }
}

// Make each build deploy the plugin to the local development server.
tasks.build {
    dependsOn("deployPlugin")
}

tasks.register<Exec>("runServer") {
    group = "minecraft"
    description = "Build the plugin and start the local Paper development server."
    dependsOn(tasks.build)

    workingDir(layout.projectDirectory.dir("server"))
    executable("java")
    args("-Xms1G", "-Xmx2G", "-jar", "paper.jar", "--nogui")
    standardInput = System.`in`
}

tasks.test {
    useJUnitPlatform()
}
