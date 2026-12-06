import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.google.gms.google.services)
}

val secretsFile = rootProject.file("secrets.properties")
val secretsProps = Properties().apply {
    if (secretsFile.exists()) {
        secretsFile.inputStream().use { load(it) }
    }
}

fun secretOrDefault(key: String, fallback: String): String {
    val raw = secretsProps.getProperty(key)?.trim()
    return if (!raw.isNullOrEmpty()) raw else fallback
}

android {
    namespace = "com.easysell"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.easysell"
        minSdk = 30
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        vectorDrawables.useSupportLibrary = true
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField(
            "String",
            "CLOUDINARY_CLOUD_NAME",
            "\"${secretOrDefault("CLOUDINARY_CLOUD_NAME", "REPLACE_WITH_CLOUDINARY_CLOUD")}\""
        )
        buildConfigField(
            "String",
            "CLOUDINARY_UPLOAD_PRESET",
            "\"${secretOrDefault("CLOUDINARY_UPLOAD_PRESET", "REPLACE_WITH_UPLOAD_PRESET")}\""
        )
    }

    flavorDimensions += "env"
    productFlavors {
        create("dev") {
            dimension = "env"
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            buildConfigField(
                "String",
                "PAYMENT_API_BASE_URL",
                "\"${secretOrDefault("PAYMENT_API_BASE_URL_DEV", "http://10.0.2.2:3001/")}\""
            )
            buildConfigField(
                "String",
                "STOREFRONT_BASE_DOMAIN",
                "\"${secretOrDefault("STOREFRONT_BASE_DOMAIN_DEV", "store.mmproperty.in")}\""
            )
        }
        create("prod") {
            dimension = "env"
            buildConfigField(
                "String",
                "PAYMENT_API_BASE_URL",
                "\"${secretOrDefault("PAYMENT_API_BASE_URL_PROD", "https://store.mmproperty.in/")}\""
            )
            buildConfigField(
                "String",
                "STOREFRONT_BASE_DOMAIN",
                "\"${secretOrDefault("STOREFRONT_BASE_DOMAIN_PROD", "store.mmproperty.in")}\""
            )
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation(platform(libs.firebase.bom))

    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.activity)
    implementation(libs.constraintlayout)
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")

    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-messaging")
    implementation(libs.google.gms.auth)

    implementation("com.cloudinary:cloudinary-android:3.1.2")
    implementation(libs.glide)
    annotationProcessor(libs.glide.compiler)

    implementation(libs.retrofit.core)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp.logging.interceptor)

    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    implementation("com.github.PhilJay:MPAndroidChart:v3.1.0")

    testImplementation(libs.junit)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
}
