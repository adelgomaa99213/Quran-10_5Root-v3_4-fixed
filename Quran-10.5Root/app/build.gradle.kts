plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.quranapp"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.quranapp"
        minSdk = 21
        targetSdk = 34
        versionCode = 6
        versionName = "3.4"
    }

    // مفتاح توقيع تجريبي ثابت: كل بناء على GitHub يُوقَّع بنفس المفتاح فيُثبَّت فوق السابق
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    // توقيع الإصدار النهائي: يُقرأ من أسرار GitHub (متغيرات بيئة) وإن غابت يُستخدم مفتاح debug
    val releaseKeystore = System.getenv("KEYSTORE_PATH")
    if (!releaseKeystore.isNullOrBlank()) {
        signingConfigs.create("release") {
            storeFile = file(releaseKeystore)
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = System.getenv("KEY_ALIAS")
            keyPassword = System.getenv("KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            signingConfig = if (!releaseKeystore.isNullOrBlank()) signingConfigs.getByName("release")
                            else signingConfigs.getByName("debug")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    // ملفات الصوت تُحفظ بلا ضغط (مطلوب للقراءة المباشرة والتمرير داخل الملف)
    androidResources { noCompress.add("opus") }
    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // حفظ الإعدادات ومكان آخر قراءة
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // مشغل الصوت (Offline)
    implementation("androidx.media3:media3-exoplayer:1.3.1")
}
