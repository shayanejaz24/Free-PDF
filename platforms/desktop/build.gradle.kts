import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.1.0"
    id("org.jetbrains.compose") version "1.7.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.0"
}

group = "com.freepdf"
version = "1.0.0"

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("org.apache.pdfbox:pdfbox:3.0.3")
}

compose.desktop {
    application {
        mainClass = "com.freepdf.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "FreePDF"
            packageVersion = "1.0.0"
            description = "FreePDF — Privacy-first cross-platform PDF viewer & toolkit"
            vendor = "FreePDF"
            windows {
                menuGroup = "FreePDF"
                upgradeUuid = "9B8C7D6E-5F4A-4B3C-8D2E-1F0A9B8C7D6E"
            }
            macOS {
                bundleID = "com.freepdf.desktop"
            }
        }
    }
}
