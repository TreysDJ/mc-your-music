import java.io.File

plugins {
    id("java")
    id("com.gradleup.shadow") version "9.4.2"
}

group = "bro.maks"
version = "1.0.0"

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

repositories {
    mavenCentral()
    maven {
        name = "papermc"
        url = uri("https://repo.papermc.io/repository/maven-public/")
    }
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:26.4.build.67-alpha")

    implementation("org.xerial:sqlite-jdbc:3.51.3.0")
    runtimeOnly("org.postgresql:postgresql:42.7.12")
    implementation("org.apache.commons:commons-compress:1.28.0")
    implementation("org.tukaani:xz:1.10")
    implementation("org.gagravarr:vorbis-java-core:0.8")
    implementation("com.fasterxml.jackson.core:jackson-databind:2.17.2")

    testImplementation(platform("org.junit:junit-bom:5.10.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
}

tasks.register<Copy>("deployPlugin") {
    from(tasks.shadowJar.map { it.archiveFile.get().asFile })
    into(layout.projectDirectory.dir("server/plugins"))
    rename { "YourMusic.jar" }
}

tasks.build {
    dependsOn("deployPlugin")
}

tasks.register<Exec>("runServer") {
    group = "minecraft"
    description = "Build the plugin and start the local Paper development server."
    dependsOn(tasks.build)

    val serverDirectory = layout.projectDirectory.dir("server")
    val toolsDirectory = serverDirectory.dir("tools").asFile
    val pathKey = environment.keys.firstOrNull { it.equals("PATH", ignoreCase = true) } ?: "PATH"
    val searchPath = listOfNotNull(toolsDirectory.absolutePath, environment[pathKey]?.toString())
        .joinToString(File.pathSeparator)
    environment(pathKey, searchPath)

    workingDir(serverDirectory)
    executable("java")
    args("-Xms1G", "-Xmx2G", "-jar", "yourmusic.jar", "--nogui")
    standardInput = System.`in`
}

tasks.test {
    useJUnitPlatform()
}

tasks.shadowJar {
    archiveFileName.set("mc-your-music-paper-26.4-${project.version}.jar")
    mergeServiceFiles()
    filesMatching("META-INF/services/**") {
        duplicatesStrategy = DuplicatesStrategy.INCLUDE
    }
}
