plugins {
    id("com.android.application") version "9.5.3"
}

android {
    namespace = "com.reomusic.rust"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.reomusic.rust"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

val buildRust by tasks.registering(Exec::class) {
    workingDir(rootDir)
    commandLine("bash", "native.sh")
    inputs.files(rootProject.fileTree("core/src"), rootProject.file("core/Cargo.toml"),
        rootProject.file("core/Cargo.lock"), rootProject.file("native.sh"))
    outputs.dir("src/main/jniLibs")
}
tasks.named("preBuild") { dependsOn(buildRust) }
tasks.matching { it.name.startsWith("merge") && it.name.endsWith("JniLibFolders") }
    .configureEach { dependsOn(buildRust) }
