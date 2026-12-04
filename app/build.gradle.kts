plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.jetbrains.kotlin.android)
    alias(libs.plugins.jetbrains.kotlin.compose)
    // app/google-services.json is required to build and is gitignored.
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.brian.shoppinglist"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.brian.shoppinglist"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "1.3.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)

    val composeBom = platform(libs.compose.bom)
    implementation(composeBom)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)

    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.coil.compose)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.json)
}

// Android's android.jar ships org.json stubs that throw in local unit tests.
// The real org.json jar has to sit in front of android.jar on the test classpath.
tasks.withType(org.gradle.api.tasks.testing.Test::class.java).configureEach {
    val incoming = classpath
    classpath = objects.fileCollection().from(
        incoming.elements.map { locations ->
            val list = locations.map { it.asFile }
            val json = list.filter { it.name.startsWith("json-") && it.name.endsWith(".jar") }
            val androidJars = list.filter { it.name == "android.jar" }
            if (json.isEmpty() || androidJars.isEmpty()) {
                list
            } else {
                json + list.filter { file -> file !in json && file !in androidJars } + androidJars
            }
        }
    )
}
