// Tiện ích Khoanh tìm (Circle to Search): giữ vùng kích hoạt → chụp màn hình → khoanh → Google Lens / Gemini
plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.personalextension.circlesearch"
    // Mọi tài nguyên của tiện ích bắt đầu bằng circle_ để không trùng tên khi gộp vào một APK (R-RES-01)
    resourcePrefix = "circle_"

    compileSdk = 35

    defaultConfig {
        minSdk = 26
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

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation(project(":core:api"))
    implementation(project(":core:ui"))

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    // FileProvider: chia sẻ ảnh vùng khoanh cho Lens/Gemini mà không cần quyền bộ nhớ
    implementation("androidx.core:core:1.13.1")

    testImplementation("junit:junit:4.13.2")
}
