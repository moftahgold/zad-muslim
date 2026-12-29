import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

val signing = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use(::load)
}

android {
    namespace = "com.zadalmuslim.app"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.zadalmuslim.app"
        minSdk = 23
        targetSdk = 36
        versionCode = 2
        versionName = "1.1.0"
        // The app speaks Arabic only, so translations of the libraries are left out.
        androidResources.localeFilters += "ar"
        // Where the newer list of muezzins is. Empty leaves the app with the list it came with. See tools/muezzins.md.
        buildConfigField("String", "MUEZZINS", "\"${providers.gradleProperty("muezzins").getOrElse("")}\"")
    }

    signingConfigs {
        if (signing.isNotEmpty()) {
            create("release") {
                storeFile = rootProject.file(signing.getProperty("storeFile"))
                storePassword = signing.getProperty("storePassword")
                keyAlias = signing.getProperty("keyAlias")
                keyPassword = signing.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    androidResources {
        // Read straight from the installed app, page by page, so it must not be compressed.
        noCompress += "mus"
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            test.maxHeapSize = "3g"
            // Android 6 is tested with an older Robolectric: gradlew testDebugUnitTest -Probolectric=4.14.1 --tests '*Android6Test'
            if (!project.hasProperty("robolectric")) test.filter.excludeTestsMatching("*Android6Test")
            // For example: -Dscreens=home,alerts -Dlooks=day
            for (name in listOf("screens", "looks", "pages")) System.getProperty(name)?.let { test.systemProperty(name, it) }
        }
    }

    packaging {
        resources.excludes += setOf("META-INF/*.version", "META-INF/**/LICENSE.txt", "DebugProbesKt.bin", "kotlin/**")
    }
}

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.compose.bom))
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.lifecycle)
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)

    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric) {
        (project.findProperty("robolectric") as String?)?.let { old -> version { strictly(old) } }
    }
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.compose.ui.test)
}
