plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    // 若你放了 firebase 的 google-services.json，再打開下面這行
    // id("com.google.gms.google-services")
}

android {
    namespace = "com.example.guardiandrive"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.guardiandrive"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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

    buildFeatures {
        viewBinding = true
        dataBinding = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")

    // --- 這行改成依賴你的 distance 模組 ---
    implementation(project(":distance"))
    // -------------------------------------

    // (可留可拿掉) Firebase/Google Sign-In：若沒有 google-services.json，建議先拿掉或先註解
    // implementation("com.google.firebase:firebase-auth-ktx:22.3.1")
    // implementation("com.google.android.gms:play-services-auth:21.0.0")

    implementation("androidx.navigation:navigation-fragment-ktx:2.7.7")
    implementation("androidx.navigation:navigation-ui-ktx:2.7.7")
    implementation("androidx.activity:activity-ktx:1.9.0")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
}
