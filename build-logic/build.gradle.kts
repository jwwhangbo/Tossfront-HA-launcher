plugins {
    `kotlin-dsl`
}

dependencies {
    implementation(libs.android.gradlePlugin)
    implementation(libs.compose.gradlePlugin)
    implementation(libs.kotlin.serialization.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("launcherPlugin") {
            id = "tossfront.launcher.plugin"
            implementationClass = "com.jwwhangbo.tossfront_custom_launcher.buildlogic.LauncherPluginConventionPlugin"
        }
    }
}
