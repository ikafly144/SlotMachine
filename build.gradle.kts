import xyz.jpenilla.resourcefactory.bukkit.Permission
import com.diffplug.spotless.LineEnding
import xyz.jpenilla.resourcefactory.paper.PaperPluginYaml

plugins {
    java
    jacoco
    alias(libs.plugins.shadow)
    alias(libs.plugins.run.paper)
    alias(libs.plugins.resource.factory.paper)
    alias(libs.plugins.minotaur)
    alias(libs.plugins.spotless)
}

group = "net.sabafly"

val apiVersionProp = providers.gradleProperty("apiVersion").get()
val minecraftVersionsProp = providers.gradleProperty("minecraftVersions")
    .map { raw -> raw.split(",").map(String::trim).filter(String::isNotEmpty) }
val modrinthLoadersProp = providers.gradleProperty("modrinthLoaders")
    .map { raw -> raw.split(",").map(String::trim).filter(String::isNotEmpty) }
val runServerMinecraftVersionProp = providers.gradleProperty("runServerMinecraftVersion").get()

repositories {
    mavenCentral()
    maven {
        name = "papermc-repo"
        url = uri("https://repo.papermc.io/repository/maven-public/")
    }
    maven {
        name = "codemc-releases"
        url = uri("https://repo.codemc.io/repository/maven-releases/")
    }
    maven {
        url = uri("https://jitpack.io")
    }
}

dependencies {
    compileOnly(libs.paper.api)
    compileOnly(libs.packetevents.spigot)
    compileOnly(libs.vault.api)

    implementation(libs.h2)
    implementation(libs.hikaricp)
    implementation(libs.configurate.yaml)

    testImplementation(libs.paper.api)
    testImplementation(libs.packetevents.spigot)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

val targetJavaVersion = libs.versions.java.get().toInt()
java {
    val javaVersion = JavaVersion.toVersion(targetJavaVersion)
    sourceCompatibility = javaVersion
    targetCompatibility = javaVersion
    if (JavaVersion.current() < javaVersion) {
        toolchain.languageVersion.set(JavaLanguageVersion.of(targetJavaVersion))
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(targetJavaVersion)
}


spotless {
    java {
        licenseHeader(
            """
            // SPDX-License-Identifier: GPL-3.0-or-later
            // Copyright (C) 2026 ikafly144
            """.trimIndent()
        )
        trimTrailingWhitespace()
        endWithNewline()
        lineEndings = LineEnding.UNIX
    }
}

tasks.named<Test>("test") {
    useJUnitPlatform()
    finalizedBy(tasks.jacocoTestReport)
}

jacoco {
    toolVersion = "0.8.14"
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required = true
        html.required = true
    }
}

tasks.jacocoTestCoverageVerification {
    dependsOn(tasks.test)
    violationRules {
        rule {
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = "0.66".toBigDecimal()
            }
            limit {
                counter = "BRANCH"
                value = "COVEREDRATIO"
                minimum = "0.56".toBigDecimal()
            }
        }
    }
}

tasks.check {
    dependsOn(tasks.jacocoTestReport, tasks.jacocoTestCoverageVerification)
}

paperPluginYaml {
    name = "SlotMachine"
    main = "net.sabafly.slotmachine.SlotMachine"
    apiVersion = apiVersionProp
    foliaSupported = true
    authors = listOf("ikafly144")

    dependencies {
        server.register("packetevents") {
            required = true
            load = PaperPluginYaml.Load.BEFORE
        }
        server.register("Vault") {
            required = true
            load = PaperPluginYaml.Load.BEFORE
        }
    }

    permissions {
        register("slotmachine.play") {
            description = "Use slot machines"
            default = Permission.Default.TRUE
        }
        register("slotmachine.purchase") {
            description = "Use prize and exchange menus"
            default = Permission.Default.TRUE
        }
        register("slotmachine.admin") {
            description = "All SlotMachine administrative permissions"
            default = Permission.Default.OP
            children = mapOf(
                "slotmachine.wand" to true,
                "slotmachine.setting" to true,
                "slotmachine.place" to true,
                "slotmachine.reload" to true,
                "slotmachine.give" to true,
                "slotmachine.command.prize_menu" to true,
                "slotmachine.command.exchange" to true,
                "slotmachine.prize_menu.others" to true,
                "slotmachine.exchange.others" to true,
                "slotmachine.medal" to true,
                "slotmachine.ball" to true,
                "slotmachine.machine" to true
            )
        }
        register("slotmachine.wand") {
            description = "Use the SlotMachine admin wand and config menu"
            default = Permission.Default.OP
        }
        register("slotmachine.setting") {
            description = "Use the SlotMachine setting wand"
            default = Permission.Default.OP
        }
        register("slotmachine.place") {
            description = "Use the SlotMachine placer item"
            default = Permission.Default.OP
        }
        register("slotmachine.reload") {
            description = "Reload SlotMachine configuration and messages"
            default = Permission.Default.OP
        }
        register("slotmachine.give") {
            description = "Give SlotMachine admin items"
            default = Permission.Default.OP
        }
        register("slotmachine.command.prize_menu") {
            description = "Open the prize menu via command"
            default = Permission.Default.OP
        }
        register("slotmachine.command.exchange") {
            description = "Open the exchange menu via command"
            default = Permission.Default.OP
        }
        register("slotmachine.prize_menu.others") {
            description = "Open prize menu for other players"
            default = Permission.Default.OP
        }
        register("slotmachine.exchange.others") {
            description = "Open exchange menu for other players"
            default = Permission.Default.OP
        }
        register("slotmachine.medal") {
            description = "All SlotMachine medal management permissions"
            default = Permission.Default.OP
            children = mapOf(
                "slotmachine.medal.list" to true,
                "slotmachine.medal.get" to true,
                "slotmachine.medal.add" to true,
                "slotmachine.medal.remove" to true,
                "slotmachine.medal.set" to true
            )
        }
        register("slotmachine.medal.list") {
            description = "List all stored medal balances"
            default = Permission.Default.OP
        }
        register("slotmachine.medal.get") {
            description = "View a player's stored medal balance"
            default = Permission.Default.OP
        }
        register("slotmachine.medal.add") {
            description = "Add stored medals to a player"
            default = Permission.Default.OP
        }
        register("slotmachine.medal.remove") {
            description = "Remove stored medals from a player"
            default = Permission.Default.OP
        }
        register("slotmachine.medal.set") {
            description = "Set a player's stored medal balance"
            default = Permission.Default.OP
        }
        register("slotmachine.ball") {
            description = "All SlotMachine ball management permissions"
            default = Permission.Default.OP
            children = mapOf(
                "slotmachine.ball.list" to true,
                "slotmachine.ball.get" to true,
                "slotmachine.ball.add" to true,
                "slotmachine.ball.remove" to true,
                "slotmachine.ball.set" to true
            )
        }
        register("slotmachine.ball.list") {
            description = "List all stored ball balances"
            default = Permission.Default.OP
        }
        register("slotmachine.ball.get") {
            description = "View a player's stored ball balance"
            default = Permission.Default.OP
        }
        register("slotmachine.ball.add") {
            description = "Add stored balls to a player"
            default = Permission.Default.OP
        }
        register("slotmachine.ball.remove") {
            description = "Remove stored balls from a player"
            default = Permission.Default.OP
        }
        register("slotmachine.ball.set") {
            description = "Set a player's stored ball balance"
            default = Permission.Default.OP
        }
        register("slotmachine.machine") {
            description = "All SlotMachine machine management permissions"
            default = Permission.Default.OP
            children = mapOf(
                "slotmachine.machine.list" to true,
                "slotmachine.machine.remove" to true
            )
        }
        register("slotmachine.machine.list") {
            description = "List installed slot machines"
            default = Permission.Default.OP
        }
        register("slotmachine.machine.remove") {
            description = "Remove an installed slot machine"
            default = Permission.Default.OP
        }
    }
}

tasks.shadowJar {
    archiveFileName.set("SlotMachine-${project.version}.jar")
    from(rootProject.file("LICENSE")) {
        into("META-INF")
    }
    relocate("com.zaxxer.hikari", "net.sabafly.slotmachine.libs.hikari")
    relocate("org.spongepowered.configurate", "net.sabafly.slotmachine.libs.configurate")
}

val versionLower = project.version.toString().lowercase()
val modrinthVersionType = when {
    "-alpha" in versionLower -> "alpha"
    "-beta" in versionLower || "-rc" in versionLower -> "beta"
    else -> "release"
}

modrinth {
    token.set(providers.environmentVariable("MODRINTH_TOKEN"))
    projectId.set(providers.environmentVariable("MODRINTH_PROJECT_ID"))
    versionNumber.set(project.version.toString())
    versionName.set("SlotMachine ${project.version}")
    versionType.set(modrinthVersionType)
    uploadFile.set(tasks.shadowJar)
    gameVersions.set(minecraftVersionsProp)
    loaders.set(modrinthLoadersProp)
    changelog.set(providers.environmentVariable("RELEASE_CHANGELOG").orElse(""))
    dependencies {
        required.project("packetevents")
    }
}

tasks.runServer {
    minecraftVersion(runServerMinecraftVersionProp)

    downloadPlugins {
        github("MilkBowl", "Vault", "1.7.3", "Vault.jar")
        modrinth("packetevents", "2.15.0+spigot")
        modrinth("emeraldbank", "1.2.5")
        modrinth("luckperms", "v5.5.71-bukkit")
    }
}
