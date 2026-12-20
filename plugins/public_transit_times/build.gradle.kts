import java.util.Properties

plugins {
    id("tossfront.launcher.plugin")
}

val localProperties = providers.fileContents(rootProject.layout.projectDirectory.file("local.properties"))
    .asText.orElse("").get()
val debugTransitKey = Properties().apply { load(localProperties.reader()) }
    .getProperty("TRANSIT_API_KEY").orEmpty().trim()

android {
    buildFeatures.buildConfig = true
    defaultConfig {
        buildConfigField("String", "TRANSIT_API_KEY", "\"\"")
    }
    buildTypes.named("debug") {
        // Both the raw and URL-encoded data.go.kr keys are safe in a Java string literal.
        require(debugTransitKey.matches(Regex("[A-Za-z0-9%_+/=-]*"))) {
            "TRANSIT_API_KEY must be an unquoted data.go.kr key in local.properties"
        }
        buildConfigField("String", "TRANSIT_API_KEY", "\"$debugTransitKey\"")
    }
}

dependencies {
    testImplementation(libs.okhttp.mockwebserver)
}
