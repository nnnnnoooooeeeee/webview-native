import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.jvm")
}

//========== SOURCES ==========
// The phone builder's plain JVM code is compiled in here as well, so the phone
// and the desktop app make APKs with the same code.
val sharedSources = listOf(
    "com/webview/builder/build/ApkWriter.kt",
    "com/webview/builder/build/ManifestPatcher.kt",
    "com/webview/builder/sign/SelfSignedCertificate.kt",
)
val syncSharedSources = tasks.register<Sync>("syncSharedSources") {
    from(rootProject.file("builder/src/main/kotlin")) { include(sharedSources) }
    into(layout.buildDirectory.dir("sharedSources"))
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    sourceSets.named("main") { kotlin.srcDir(syncSharedSources) }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    // Signs the APKs; same version as builder/.
    implementation("com.android.tools.build:apksig:9.0.1")
    implementation("org.json:json:20240303")
    testImplementation("junit:junit:4.13.2")
}

//========== PACKER JAR ==========
// One runnable JAR with everything inside: the desktop app only needs Java to run it.
tasks.jar {
    archiveFileName.set("packer.jar")
    manifest { attributes("Main-Class" to "com.webview.packer.MainKt") }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    from(configurations.runtimeClasspath.map { files -> files.filter { it.name.endsWith(".jar") }.map { zipTree(it) } })
    exclude("META-INF/*.SF", "META-INF/*.RSA", "META-INF/*.DSA", "META-INF/versions/**", "META-INF/maven/**")
    exclude("**/module-info.class", "**/*.kotlin_module", "**/*.kotlin_builtins", "**/*.kotlin_metadata")
    isReproducibleFileOrder = true
    isPreserveFileTimestamps = false
}

//========== DESKTOP TEMPLATE ==========
// build/desktop: packer.jar + template.apk + template.json, everything a fast
// build needs. `python tool/build_apk.py --update-template` copies it to template/.
evaluationDependsOn(":builder")
val prepareTemplate = project(":builder").tasks.named("prepareTemplate")
val desktopTemplate = tasks.register<Sync>("desktopTemplate") {
    from(tasks.jar)
    from(prepareTemplate) {
        include("template/template.apk", "template/template.json")
        eachFile { path = name }
        includeEmptyDirs = false
    }
    into(layout.buildDirectory.dir("desktop"))
}

// The tests build an app from the real template APK.
tasks.test {
    dependsOn(desktopTemplate)
    systemProperty("template.dir", layout.buildDirectory.dir("desktop").get().asFile.path)
    systemProperty("template.icon", rootProject.file("app/template/icon.png").path)
}
