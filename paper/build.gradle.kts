import java.io.File

plugins {
    id("java")
    id("com.gradleup.shadow")
}

group = "bro.maks"
version = "1.0.0"

val paperVersion = "26.4"
val serverDirectory = rootProject.layout.projectDirectory.dir("server/paper-$paperVersion")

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
    compileOnly("io.papermc.paper:paper-api:$paperVersion.build.67-alpha")

    implementation(project(":common"))
    runtimeOnly("org.postgresql:postgresql:42.7.12")

    testImplementation(platform("org.junit:junit-bom:5.10.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
}

val deployPlugin by tasks.registering(Copy::class) {
    group = "minecraft"
    description = "Install YourMusic in the local Paper $paperVersion server."
    from(tasks.shadowJar.map { it.archiveFile.get().asFile })
    into(serverDirectory.dir("plugins"))
    rename { "YourMusic.jar" }
}

tasks.register<Exec>("runServer") {
    group = "minecraft"
    description = "Build the plugin and start the local Paper development server."
    dependsOn(deployPlugin)

    val toolsDirectory = rootProject.layout.projectDirectory.dir("server/tools").asFile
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
    archiveFileName.set("mc-your-music-paper-$paperVersion-${project.version}.jar")
    mergeServiceFiles()
    filesMatching("META-INF/services/**") {
        duplicatesStrategy = DuplicatesStrategy.INCLUDE
    }
}
