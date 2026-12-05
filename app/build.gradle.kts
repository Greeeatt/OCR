import java.io.File
import java.net.URL

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.greeeatt.ocr"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.greeeatt.ocr"
        minSdk = 23
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions { animationsDisabled = true }
    packaging {
        resources { excludes += setOf("META-INF/AL2.0", "META-INF/LGPL2.1") }
    }
}

val modelRevision = "87416418657359cb625c412a48b6e1d6d41c29bd"
val modelAssets = layout.projectDirectory.dir("src/main/assets/tessdata")
val modelNames = listOf("eng.traineddata", "rus.traineddata")
val downloadOcrModels by tasks.registering {
    val outputsList = modelNames.map { modelAssets.file(it) }
    outputs.files(outputsList)
    outputs.upToDateWhen {
        outputsList.all { it.asFile.isFile && it.asFile.length() > 3_000_000L }
    }
    doLast {
        val dir = modelAssets.asFile
        check(dir.exists() || dir.mkdirs()) { "Cannot create OCR assets directory" }
        modelNames.forEach { modelName ->
            val output = File(dir, modelName)
            if (output.isFile && output.length() > 3_000_000L) return@forEach
            val url = "https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/" +
                modelRevision + "/" + modelName
            val temporary = File(dir, modelName + ".part")
            val connection = URL(url).openConnection().apply {
                connectTimeout = 30_000
                readTimeout = 120_000
                setRequestProperty("User-Agent", "LensText-Android-Build")
            }
            connection.getInputStream().use { input ->
                temporary.outputStream().buffered().use { out -> input.copyTo(out) }
            }
            check(temporary.length() > 3_000_000L) { "Incomplete OCR model: " + modelName }
            if (output.exists()) output.delete()
            check(temporary.renameTo(output)) { "Cannot place OCR model: " + modelName }
        }
    }
}
tasks.named("preBuild").configure { dependsOn(downloadOcrModels) }

dependencies {
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("com.google.android.material:material:1.13.0")
    implementation("androidx.exifinterface:exifinterface:1.4.2")
    val cameraVersion = "1.5.3"
    implementation("androidx.camera:camera-camera2:$cameraVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraVersion")
    implementation("androidx.camera:camera-view:$cameraVersion")
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.9.0")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:core:1.6.1")
}
