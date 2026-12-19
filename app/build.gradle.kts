plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "io.github.huai_tian.notyourjob"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "io.github.huai_tian.notyourjob"
        minSdk = 27
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            optimization {
                enable = true
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(libs.annotation)
    compileOnly(libs.libxposed.api)
    testImplementation(libs.junit)
}
