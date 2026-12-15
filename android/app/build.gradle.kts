plugins {
    id("com.android.application")
}

android {
    namespace = "com.espresso.lab"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.espresso.lab"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            // R8 entfernt ungenutzten Code (vor allem die Kotlin-Standardbibliothek)
            // und Ressourcen-Schrumpfen wirft nicht referenzierte Dateien weg.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Nur fuer lokale Tests: signiert mit dem Debug-Schluessel.
            // Fuer eine Veroeffentlichung einen eigenen Release-Key eintragen.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    lint {
        // In dieser Offline-Umgebung fehlen die Lint-Artefakte, daher laesst sich
        // der Lint-Schritt fuer Release-Builds nicht ausfuehren. Sobald die
        // Artefakte einmal geladen wurden, kann diese Zeile entfernt werden.
        checkReleaseBuilds = false
    }
}
