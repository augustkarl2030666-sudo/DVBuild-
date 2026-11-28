import java.util.Properties
import java.security.MessageDigest

plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
val neoCvLock=Properties().apply{rootProject.file("tools/opencv.lock.properties").inputStream().use{load(it)}}
val neoCvAar=rootProject.file(".local-tools/opencv/opencv-${neoCvLock.getProperty("version")}.aar")
check(neoCvAar.isFile){"Run python tools/build-apk.py to prepare verified OpenCV"}
val neoCvDigest=MessageDigest.getInstance("SHA-256").apply{
    neoCvAar.inputStream().use{stream->val bytes=ByteArray(1024*1024);while(true){val n=stream.read(bytes);if(n<0)break;update(bytes,0,n)}}
}.digest().joinToString(""){"%02x".format(it)}
check(neoCvDigest==neoCvLock.getProperty("aar.sha256")){"OpenCV SHA-256 mismatch; refusing dependency resolution"}
android {
    namespace = "de.dartvision.neo"
    compileSdk = 36
    buildToolsVersion = "35.0.0"
    defaultConfig {
        applicationId = "de.dartvision.neo.dev"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0-foundation-alpha"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { viewBinding = false }
}
kotlin {
    jvmToolchain(17)
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}
dependencies {
    implementation(files(neoCvAar)) // Official AAR; verified in Python and again before Gradle resolves it.
    implementation(project(":engine"))
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("androidx.camera:camera-camera2:1.6.2")
    implementation("androidx.camera:camera-lifecycle:1.6.2")
    implementation("androidx.camera:camera-view:1.6.2")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
}
