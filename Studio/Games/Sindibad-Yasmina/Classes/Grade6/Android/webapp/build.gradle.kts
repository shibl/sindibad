plugins { alias(libs.plugins.android.application) }

android {
    namespace = "org.sindibad.android.web"
    compileSdk = 37
    buildToolsVersion = "37.0.0"
    defaultConfig {
        applicationId = "org.sindibad.android.web"
        minSdk = 28
        targetSdk = 37
        versionCode = 1
        versionName = "0.12.1-web"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    androidResources.noCompress += "pdf"
}

abstract class BundleWebGame : DefaultTask() {
    @get:InputDirectory abstract val web: DirectoryProperty
    @get:InputDirectory abstract val docs: DirectoryProperty
    @get:InputFile abstract val stagingScript: RegularFileProperty
    @get:OutputDirectory abstract val assetsOut: DirectoryProperty
    @get:OutputDirectory abstract val resOut: DirectoryProperty

    @TaskAction
    fun bundle() {
        val process = ProcessBuilder("node", stagingScript.get().asFile.absolutePath,
            assetsOut.get().asFile.absolutePath, resOut.get().asFile.absolutePath).inheritIO().start()
        check(process.waitFor() == 0) { "The Grade 6 web game could not be bundled. Use Node 22.18 or later." }
    }
}

val bundleWeb = tasks.register<BundleWebGame>("bundleWebGame") {
    web.set(layout.projectDirectory.dir("../../Web"))
    docs.set(layout.projectDirectory.dir("../../docs"))
    stagingScript.set(layout.projectDirectory.file("tools/stage.mjs"))
    assetsOut.set(layout.buildDirectory.dir("generated/webGame/assets"))
    resOut.set(layout.buildDirectory.dir("generated/webGame/res"))
}

androidComponents.onVariants { variant ->
    variant.sources.assets?.addGeneratedSourceDirectory(bundleWeb, BundleWebGame::assetsOut)
    variant.sources.res?.addGeneratedSourceDirectory(bundleWeb, BundleWebGame::resOut)
}

tasks.withType<Test>().configureEach { useJUnitPlatform() }
dependencies {
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}
