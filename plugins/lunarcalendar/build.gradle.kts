// Tiện ích Lịch âm. Chỉ SDK chuẩn, giao diện dựng View trong code; thêm thư viện phải hỏi trước (R-SDK-01)
plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.personalextension.lunarcalendar"
    // Mọi tài nguyên của tiện ích bắt đầu bằng lunar_ để không trùng tên khi gộp vào một APK (R-RES-01)
    resourcePrefix = "lunar_"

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
}

dependencies {
    implementation(project(":core:api"))

    // Chỉ dùng khi chạy test trên máy build: org.json trong android.jar chỉ là bản rỗng
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
