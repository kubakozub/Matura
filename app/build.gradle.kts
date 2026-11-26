import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.compose")
}

val zVoskiem = (project.findProperty("vosk") as String?)?.toBoolean() == true

/**
 * JEDEN MODUL, DWIE PLATFORMY.
 *
 *   src/commonMain   — gra, nauka (SRS), zapis, slownictwo, wszystkie ekrany Compose
 *   src/androidMain  — MainActivity, rozpoznawanie mowy Androida, MediaPlayer/TTS, ToneGenerator
 *   src/iosMain      — MainViewController, SFSpeechRecognizer, AVAudioPlayer/AVSpeechSynthesizer
 *
 * iOS dostaje framework MaturaKit, ktory dolacza projekt iosApp/ (XcodeGen). Budowanie
 * i podpis wymagaja macOS z Xcode — patrz docs/IOS.md.
 */
kotlin {
    compilerOptions {
        // expect/actual na klasach (Sfx, Pronunciation, BuildInfo) — stabilne w praktyce, formalnie Beta.
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }
    androidTarget {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    listOf(iosX64(), iosArm64(), iosSimulatorArm64()).forEach { cel ->
        cel.binaries.framework {
            baseName = "MaturaKit"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
            // LocalLifecycleOwner + ON_STOP (zejscie w tlo konczy nasluch) na obu platformach.
            implementation("org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose:2.8.4")
        }
        androidMain.dependencies {
            implementation("androidx.core:core-ktx:1.13.1")
            implementation("androidx.activity:activity-compose:1.9.3")
            implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
        }
        // Wariant z rozpoznawaniem offline wnosi wlasne zrodla i testy (patrz android {} nizej);
        // wariant domyslny spina rememberGlos() bezposrednio z silnikiem systemowym.
        if (zVoskiem) {
            androidMain { kotlin.srcDir("src/vosk/java") }
            getByName("androidUnitTest") { kotlin.srcDir("src/vosk/test/java") }
        } else {
            androidMain { kotlin.srcDir("src/bezVoska/kotlin") }
        }
    }
}

android {
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }

    /**
     * MODELE OFFLINE SA POZA DOMYSLNYM BUILDEM.
     *
     * Rozpoznawanie offline (Vosk) wazy 82 MB w modelach i zamienia paczke z 17,7 MB w 99,5 MB.
     * To jest polisa dla urzadzen, na ktorych NIE DZIALA zadna usluga rozpoznawania mowy —
     * a nie domyslny tor. Dlatego modele leza w osobnym katalogu zrodel i wchodza do paczki
     * tylko na zadanie:
     *
     *     ./gradlew assembleDebug                 -> ~17,6 MB debug / ~9,1 MB release, silniki systemowe
     *     ./gradlew assembleDebug -Pvosk=true     -> z zapasowym rozpoznawaniem offline (GlosZapasowy + Vosk)
     *
     * W wariancie z -Pvosk=true GlosZapasowy probuje najpierw silnika systemowego, a gdy na
     * telefonie brak uslug mowy albo wszystkie milcza — plynnie przechodzi na VoskVoiceInput
     * (jesli modele sa rozpakowane z src/vosk-assets i telefon nie jest low-RAM).
     */
    if (zVoskiem) {
        // CZTERY architektury libvosk.so to 39 MB w paczce, a telefon uruchamia dokladnie jedna.
        // Zostaja te dwie, ktore wystepuja na prawdziwych telefonach. WYLACZNIE dla buildu
        // z Voskiem: w zwyklym wydaniu jedyna biblioteka natywna to libandroidx.graphics.path.so
        // (10 kB na architekture), wiec obciecie ABI nie oszczedzilo by nic, a ODEBRALO BY
        // aplikacji urzadzenia x86_64 (Chromebooki, tablety) — Google Play filtruje po ABI.
        defaultConfig.ndk.abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        sourceSets.getByName("main").assets.srcDir("src/vosk-assets")
        // Zrodla i testy Voska dochodza w kotlin { sourceSets } — w module multiplatformowym
        // kompilacje Kotlina skladaja zestawy zrodel Kotlina, nie java.srcDir z AGP.
    }

    androidResources {
        // Opus jest juz skompresowany - ponowna kompresja w APK nic nie daje,
        // a kosztuje czas rozpakowania przy kazdym odtworzeniu slowka.
        noCompress += listOf("ogg")
    }

    namespace = "com.matura.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.matura.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 36
        versionName = "0.9.19"

    }

    // Klucz do podpisu wydania czytany jest z keystore.properties, ktorego
    // celowo nie ma w repozytorium. Bez tego pliku buduje sie tylko debug.
    val keystoreProps = Properties().apply {
        val f = rootProject.file("keystore.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }

    signingConfigs {
        if (keystoreProps.containsKey("storeFile")) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // R8 WLACZONE od 0.9.19. Do 0.9.18 bylo wylaczone z uzasadnieniem, ze "wiekszosc
            // rozmiaru to grafika PNG" — audyt 2026-11-20 (perf-build) zmierzyl co innego: PNG to
            // 66 kB, a nieobciety kod (dex) 19,4 MB, czyli 44% paczki. Ten sam kod po R8: 2,4 MB;
            // pobranie z Google Play 14,1 MB -> ok. 8,6 MB. Zapis gry po R8 sprawdzony bajt w bajt
            // (perf-build/evidence-log.txt: identyczne SHA-256 plikow zapisu z R8 i bez).
            //
            // PRZED WYSLANIEM DO PLAY: zainstaluj wydanie na telefonie i przejdz runde kazdego
            // trybu, zapis, edytor zestawow, wymowe i tryb glosowy (docs/IOS.md -> "Kontrola
            // wydania Androida"). R8 usuwa kod siegany przez refleksje, a to widac dopiero w dzialaniu.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // brak keystore.properties -> paczka wychodzi niepodpisana,
            // do podpisania osobno (jarsigner) na maszynie, ktora ma klucz
            signingConfig = signingConfigs.findByName("release")
        }
        debug {
            // Sufiks tylko dla debug: build testowy instaluje sie OBOK wersji ze sklepu
            // (inny applicationId), wiec mozna sprawdzic poprawki bez odinstalowania i
            // bez utraty lokalnych wynikow. Release pozostaje czyste com.matura.app.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        // BuildConfig.DEBUG bramkuje log sciezki glosowej: w buildzie debug chcemy pelny slad
        // (adb logcat -s MaturaVoice), w wersji ze sklepu nie ma lecec linia RMS co pol sekundy.
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    // Biblioteki Compose i serializacji sa w kotlin { sourceSets } wyzej. BOM zostaje
    // WYLACZNIE dla narzedzi testowych Compose, ktore nie maja odpowiednika multiplatformowego.
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")

    // ROZPOZNAWANIE MOWY OFFLINE (VoskVoiceInput). Wlasny mikrofon i wlasny dekoder, bez
    // android.speech.RecognitionService — patrz komentarz na gorze VoskVoiceInput.kt.
    //
    // Wersja 0.3.75, a NIE 0.3.47 z wiekszosci poradnikow: biblioteki 64-bitowe w 0.3.75 sa
    // wyrownane do 16 kB (sprawdzone: LOAD align 0x4000 w arm64-v8a i x86_64), a w 0.3.47 do
    // 4 kB (0x1000). Od Androida 15 Google Play odrzuca paczki bez wyrownania 16 kB, wiec
    // 0.3.47 nie dalaby sie wydac. Apache-2.0; ciagnie za soba net.java.dev.jna:jna:5.18.1.
    // Zaleznosc wchodzi TYLKO z -Pvosk=true, tak samo jak kod i modele: same biblioteki
    // natywne libvosk.so to 19 MB na dwa ABI, a bez modeli nie maja czego rozpoznawac.
    if (zVoskiem) {
        implementation("com.alphacephei:vosk-android:0.3.75")
    }

    testImplementation("junit:junit:4.13.2")
    // UI i warstwa audio testowane bez emulatora (Robolectric renderuje na JVM).
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    // Manifest testowy (ComponentActivity) dla testow Compose/Robolectric w src/androidUnitTestDebug/.
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
