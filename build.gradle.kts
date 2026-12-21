plugins {
    java
}

group = property("group").toString()
version = property("version").toString()

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(property("java_version").toString().toInt()))
    }
}

val hytaleServerJar = file(
    System.getenv("APPDATA") + "/Hytale/install/release/package/game/latest/Server/HytaleServer.jar"
)

dependencies {
    compileOnly(files(hytaleServerJar))
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
}

tasks.named<Jar>("jar") {
    archiveBaseName.set("shatter-storage")
    archiveVersion.set(project.version.toString())
}
