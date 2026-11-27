import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("java")
    id("dev.architectury.loom") version("1.13.469")
    id("architectury-plugin") version("3.4.164")
    kotlin("jvm") version("2.2.20")
}

group = "com.bittersnack"
version = property("mod_version") as String

architectury {
    platformSetupLoomIde()
    fabric()
}

// Automated in-game tests (Fabric GameTest). Not part of the released jar.
val gametest: SourceSet = sourceSets.create("gametest") {
    compileClasspath += sourceSets.main.get().compileClasspath + sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().runtimeClasspath + sourceSets.main.get().output
}

loom {
    silentMojangMappingsLicense()
    splitEnvironmentSourceSets()

    mods {
        register("bittersnack") {
            sourceSet("main")
            sourceSet("client")
        }
        register("bittersnack-gametest") {
            sourceSet(gametest)
        }
    }

    runs {
        named("client") {
            client()
            configName = "Bitter Snack Client"
            ideConfigGenerated(true)
            runDir("run")
            vmArg("-Xmx4G")
        }
        named("server") {
            server()
            configName = "Bitter Snack Server"
            runDir("run-server")
        }
        // ./gradlew runGametest : starts a test server, runs every @GameTest, exits non-zero on failure.
        register("gametest") {
            server()
            configName = "Bitter Snack GameTest"
            source(gametest)
            property("fabric-api.gametest")
            property("fabric-api.gametest.report-file", "${layout.buildDirectory.get().asFile}/gametest/report.xml")
            runDir("build/gametest")
        }
    }
}

repositories {
    mavenCentral()
    maven("https://artefacts.cobblemon.com/releases/")
    exclusiveContent {
        forRepository {
            maven("https://api.modrinth.com/maven") { name = "Modrinth" }
        }
        filter {
            includeGroup("maven.modrinth")
        }
    }
}

dependencies {
    minecraft("net.minecraft:minecraft:${property("minecraft_version")}")
    mappings(loom.officialMojangMappings())

    modImplementation("net.fabricmc:fabric-loader:${property("fabric_loader_version")}")
    modImplementation("net.fabricmc.fabric-api:fabric-api:${property("fabric_api_version")}")
    modImplementation("net.fabricmc:fabric-language-kotlin:${property("fabric_kotlin_version")}")

    // Cobblemon: compile against it, ship without it, and run it in the dev client.
    modCompileOnly("com.cobblemon:fabric:${property("cobblemon_version")}")
    modLocalRuntime("com.cobblemon:fabric:${property("cobblemon_version")}")
    // Cobblemon's Showdown needs ICU; the client ships it but the dedicated server doesn't (Cobblemon's build does the same).
    minecraftServerLibraries("com.ibm.icu:icu4j:71.1")
}

sourceSets {
    main {
        kotlin.srcDirs("src/main/kotlin")
    }
    named("client") {
        kotlin.srcDirs("src/client/kotlin")
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
    withSourcesJar()
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

tasks {
    processResources {
        inputs.property("version", project.version)
        filesMatching("fabric.mod.json") {
            expand("version" to project.version)
        }
    }

    compileJava {
        options.release.set(21)
    }

    withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }
}
