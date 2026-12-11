plugins {
    base
    id("com.gradleup.shadow") version "9.4.2" apply false
}

tasks.register<Copy>("shadowJar") {
    dependsOn(":paper:shadowJar")
    from({ project(":paper").tasks.named("shadowJar").get().outputs.files })
    into(layout.buildDirectory.dir("libs"))
}

tasks.register("deployPlugin") {
    dependsOn(":paper:deployPlugin")
}

tasks.register("runServer") {
    group = "minecraft"
    description = "Build the plugin and start the local Paper development server."
    dependsOn(":paper:runServer")
}

tasks.build {
    dependsOn(":paper:build")
}
