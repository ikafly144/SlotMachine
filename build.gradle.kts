import xyz.jpenilla.resourcefactory.bukkit.Permission
import xyz.jpenilla.resourcefactory.paper.PaperPluginYaml

plugins {
    java
    alias(libs.plugins.shadow)
    alias(libs.plugins.run.paper)
    alias(libs.plugins.resource.factory.paper)
}

group = "net.sabafly"
version = "0.2.0-SNAPSHOT"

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

tasks.named<Test>("test") {
    useJUnitPlatform()
}

paperPluginYaml {
    name = "SlotMachine"
    main = "net.sabafly.slotmachine.SlotMachine"
    apiVersion = "26.1"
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
            description = "Manage slot machines and medals"
            default = Permission.Default.OP
            children = mapOf(
                "slotmachine.admin.wand" to true,
                "slotmachine.admin.setting" to true,
                "slotmachine.admin.place" to true
            )
        }
        register("slotmachine.admin.wand") {
            description = "Use the SlotMachine admin wand"
            default = Permission.Default.OP
        }
        register("slotmachine.admin.setting") {
            description = "Use the SlotMachine setting wand"
            default = Permission.Default.OP
        }
        register("slotmachine.admin.place") {
            description = "Use the SlotMachine placer item"
            default = Permission.Default.OP
        }
    }
}

tasks.shadowJar {
    archiveFileName.set("SlotMachine.jar")
    relocate("com.zaxxer.hikari", "net.sabafly.slotmachine.libs.hikari")
    relocate("org.spongepowered.configurate", "net.sabafly.slotmachine.libs.configurate")
}

tasks.runServer {
    minecraftVersion("26.3")

    downloadPlugins {
        github("MilkBowl", "Vault", "1.7.3", "Vault.jar")
        modrinth("packetevents", "2.15.0+spigot")
        modrinth("emeraldbank", "1.2.5")
        modrinth("luckperms", "v5.5.71-bukkit")
    }
}
