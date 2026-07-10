buildscript {
    repositories {
        mavenCentral()
    }
    dependencies {
        classpath("org.postgresql:postgresql:42.7.12")
        classpath("org.flywaydb:flyway-database-postgresql:12.10.0")
    }
}

plugins {
    id("java")
    id("com.gradleup.shadow") version "9.4.2"
    id("org.flywaydb.flyway") version "12.10.0"
}

group = "bro.maks"
version = "0.0.1"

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
    compileOnly("io.papermc.paper:paper-api:26.1.2.build.+")

    implementation(platform("software.amazon.awssdk:bom:2.20.56"))
    implementation("software.amazon.awssdk:s3")
    implementation("org.postgresql:postgresql:42.7.12")
    implementation("com.fasterxml.jackson.core:jackson-databind:2.17.2")
    implementation("com.zaxxer:HikariCP:5.1.0")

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

    workingDir(layout.projectDirectory.dir("server"))
    executable("java")
    args("-Xms1G", "-Xmx2G", "-jar", "paper.jar", "--nogui")
    standardInput = System.`in`
}

tasks.test {
    useJUnitPlatform()
}

flyway {
    url = "jdbc:postgresql://localhost:5433/mydb"
    user = "postgres"
    password = "mysecretpassword"
}