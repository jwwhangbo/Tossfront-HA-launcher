import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

@CacheableTask
abstract class GeneratePluginRegistryTask : DefaultTask() {
    @get:Input
    abstract val pluginIds: ListProperty<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val ids = pluginIds.get().sorted()
        val outRoot = outputDir.get().asFile
        outRoot.deleteRecursively()
        val packageDir = outRoot.resolve("com/jwwhangbo/tossfront_custom_launcher/plugin")
        packageDir.mkdirs()

        val entries = ids.joinToString(separator = "\n") { id ->
            "        com.jwwhangbo.tossfront_custom_launcher.plugins.$id.PluginEntrypoint(),"
        }
        val body = if (entries.isEmpty()) {
            "emptyList()"
        } else {
            "listOf<LauncherPlugin>(\n$entries\n    ).sortedWith(compareBy<LauncherPlugin>({ it.descriptor.order }, { it.descriptor.id }))"
        }

        packageDir.resolve("GeneratedPluginRegistry.kt").writeText(
            """
            |package com.jwwhangbo.tossfront_custom_launcher.plugin
            |
            |import com.jwwhangbo.tossfront_custom_launcher.plugin.api.LauncherPlugin
            |
            |/**
            | * Auto-generated at build time from discovered /plugins/<id> Gradle modules.
            | */
            |object GeneratedPluginRegistry {
            |    fun createPlugins(): List<LauncherPlugin> = $body
            |}
            |
            """.trimMargin(),
        )
    }
}

val discoveredPluginProjects = rootProject.subprojects
    .filter { it.parent?.name == "plugins" }
    .sortedBy { it.name }
val discoveredPluginIds = discoveredPluginProjects.map { it.name }

android {
    namespace = "com.jwwhangbo.tossfront_custom_launcher"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.jwwhangbo.tossfront_custom_launcher"
        minSdk = 33
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

androidComponents {
    onVariants { variant ->
        val taskName = "generate${variant.name.replaceFirstChar { it.uppercaseChar() }}PluginRegistry"
        val generateTask = tasks.register<GeneratePluginRegistryTask>(taskName) {
            pluginIds.set(discoveredPluginIds)
        }
        variant.sources.kotlin?.addGeneratedSourceDirectory(
            generateTask,
            GeneratePluginRegistryTask::outputDir,
        )
    }
}

dependencies {
    implementation(project(":core-tds"))
    implementation(project(":plugin-api"))
    discoveredPluginProjects.forEach { pluginProject ->
        implementation(pluginProject)
    }
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.datastore)
    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}