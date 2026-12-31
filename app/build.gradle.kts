import java.util.Properties

plugins {
    id("com.android.application")
}

// Signierschlüssel liegt außerhalb des Repos: %USERPROFILE%/.omatv/signing.properties
val signingProps = Properties().apply {
    val f = File(System.getProperty("user.home"), ".omatv/signing.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "tv.omatv"
    compileSdk = 36

    defaultConfig {
        applicationId = "tv.omatv"
        minSdk = 26
        targetSdk = 36
        versionCode = providers.gradleProperty("omatv.versionCode").get().toInt()
        versionName = providers.gradleProperty("omatv.versionName").get()
        val listUrl = providers.gradleProperty("omatv.listUrl").getOrElse("")
        buildConfigField("String", "LIST_URL", "\"$listUrl\"")
    }

    buildFeatures {
        buildConfig = true
    }

    signingConfigs {
        if (signingProps.getProperty("storeFile") != null) {
            create("release") {
                storeFile = File(signingProps.getProperty("storeFile"))
                storePassword = signingProps.getProperty("storePassword")
                keyAlias = signingProps.getProperty("keyAlias")
                keyPassword = signingProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

// Die aktuelle Senderliste (site/channels.json) wird als Notfall-Liste in die App gepackt.
abstract class BundleChannelList : DefaultTask() {
    @get:InputFile
    abstract val source: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val out = outputDir.get().asFile
        out.mkdirs()
        source.get().asFile.copyTo(File(out, "channels.json"), overwrite = true)
    }
}

val bundleChannelList = tasks.register<BundleChannelList>("bundleChannelList") {
    source.set(rootProject.layout.projectDirectory.file("site/channels.json"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(bundleChannelList, BundleChannelList::outputDir)
    }
}

dependencies {
    val media3 = "1.11.2"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    implementation("androidx.recyclerview:recyclerview:1.4.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20261213")
}
