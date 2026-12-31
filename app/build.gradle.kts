plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp") // prépare la base de données Room
}

// Version façon commune (guide du kit, § 13) : X.Y décidé ici, N = numéro de fabrication GitHub.
val numeroFabrication = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

// Clé de signature : fournie seulement par les secrets GitHub, sur la branche principale.
// Sans elle, l'APK de release n'est pas signé et rien n'est publié.
val fichierCle: String? = System.getenv("KEYSTORE_FILE")?.takeIf { it.isNotBlank() }

android {
    namespace = "io.github.auborddulit.magnumpa"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "io.github.auborddulit.magnumpa"
        minSdk = 29
        // 36 et non 37 : dès 37, Android bloque les serveurs du réseau local (un Nextcloud
        // à la maison, par exemple) sans une autorisation de plus.
        targetSdk = 36
        versionCode = numeroFabrication
        versionName = "0.4.$numeroFabrication"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (fichierCle != null) {
            create("vraieCle") {
                storeFile = file(fichierCle)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (fichierCle != null) signingConfig = signingConfigs.getByName("vraieCle")
        }
        debug {
            // L'app d'essai s'installe à côté de la vraie, sans jamais la remplacer.
            applicationIdSuffix = ".essai"
            versionNameSuffix = "-essai"
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    dependenciesInfo {
        // Pas de bloc de dépendances chiffré par Google (exigence F-Droid).
        includeInApk = false
        includeInBundle = false
    }
    lint {
        // Un texte sans traduction, ou une vraie erreur, arrête la fabrication.
        abortOnError = true
        error += "MissingTranslation"
        // Les versions des bibliothèques sont choisies à la main.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }
    packaging {
        resources.excludes += setOf("META-INF/NOTICE.md", "META-INF/LICENSE.md", "META-INF/versions/9/OSGI-INF/MANIFEST.MF")
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    // La connexion au Nextcloud du kit ; elle apporte ses écrans (kit-compose) et kit-code.
    implementation(project(":kit-nextcloud"))

    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    // La page d'où vient un contact trouvé sur le Web s'ouvre dans le navigateur du téléphone (Apache 2.0, sans service Google).
    implementation("androidx.browser:browser:1.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    // Nextcloud (CalDAV) : les demandes PROPFIND et REPORT, que le client d'Android ne sait pas faire.
    implementation("com.squareup.okhttp3:okhttp:5.5.1")

    // La boîte mail, en lecture seule (IMAP). Le module « imap » seul : aucun code d'envoi (règle 1).
    // Angus Mail : EPL 2.0 avec GPL en licence secondaire, compatible avec la GPL de l'app.
    implementation("org.eclipse.angus:imap:2.0.5")
    runtimeOnly("org.eclipse.angus:angus-activation:2.0.3")

    // Les tâches gardées sur le téléphone, au contenu chiffré.
    // Les passages automatiques, confiés à Android (Apache 2.0). Aucun service Google.
    implementation("androidx.work:work-runtime:2.12.0")
    implementation("androidx.room:room-runtime:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    testImplementation(platform("androidx.compose:compose-bom:2026.12.00"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0") // le temps de l'attente du navigateur
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("com.squareup.okhttp3:okhttp-tls:5.5.1") // faux certificats
    testImplementation("com.squareup.okhttp3:mockwebserver3:5.5.1") // faux Nextcloud
    testImplementation("com.icegreen:greenmail:2.1.18") // faux serveur de mail
    testImplementation("androidx.work:work-testing:2.12.0") // faux planificateur des passages
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// Règle 1 : l'app n'envoie aucun mail. Si une bibliothèque amenait un module d'envoi, la fabrication s'arrête.
val verifierSansEnvoi = tasks.register("verifierSansEnvoi") {
    val fichiers = configurations.named("releaseRuntimeClasspath").flatMap { c ->
        c.incoming.artifactView { lenient(true) }.artifacts.resolvedArtifacts.map { a -> a.map { it.id.componentIdentifier.displayName } }
    }
    doLast {
        val interdits = fichiers.get().filter { m -> listOf(":smtp:", ":angus-mail:", ":jakarta.mail:").any { it in m } }
        check(interdits.isEmpty()) { "Module d'envoi de mail interdit : $interdits" }
    }
}
tasks.named("preBuild") { dependsOn(verifierSansEnvoi) }
