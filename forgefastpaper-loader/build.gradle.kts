plugins {
    java
}

group = "gg.drak.forgefastpaper"
version = providers.gradleProperty("loaderVersion").getOrElse("1.0.0")

// Minecraft version the loader asks for by default, read from the ForgeFastPaper build.
val mcVersion = providers.fileContents(layout.projectDirectory.file("../build.gradle")).asText.map { text ->
    Regex("""(?m)^\s*MC_VERSION\s*=\s*'([^']+)'""").find(text)?.groupValues?.get(1) ?: "1.20.1"
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(17)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = Charsets.UTF_8.name()
    // Java 8 bytecode: any JVM can start the loader and be told which Java ForgeFastPaper needs.
    options.release = 8
    options.compilerArgs.add("-Xlint:-options")
}

tasks.compileTestJava {
    options.release = 17
}

tasks.test {
    useJUnitPlatform()
}

tasks.jar {
    archiveFileName = "forgefastpaperloader.jar"
    inputs.property("mcVersion", mcVersion)
    manifest {
        attributes(
            "Main-Class" to "gg.drak.forgefastpaper.loader.ForgeFastPaperLoader",
            "Implementation-Title" to "ForgeFastPaper Loader",
            "Implementation-Version" to project.version,
            "ForgeFastPaper-Minecraft-Version" to mcVersion.get(),
        )
    }
}
