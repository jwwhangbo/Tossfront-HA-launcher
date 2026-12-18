pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "tossfront_custom_launcher"
include(":app")
include(":core-tds")
include(":plugin-api")

val pluginIdRegex = Regex("^[a-z][a-z0-9_]*$")
val reservedPluginIds = setOf(
    "abstract", "as", "assert", "boolean", "break", "byte", "case", "catch", "char", "class",
    "const", "continue", "default", "do", "double", "else", "enum", "extends", "false", "final",
    "finally", "float", "for", "fun", "goto", "if", "implements", "import", "in", "instanceof",
    "int", "interface", "is", "long", "native", "new", "null", "object", "package", "private",
    "protected", "public", "return", "short", "static", "strictfp", "super", "switch",
    "synchronized", "this", "throw", "throws", "transient", "true", "try", "typealias", "typeof",
    "val", "var", "void", "volatile", "when", "while",
)

val pluginsRootDir = rootDir.resolve("plugins")
if (pluginsRootDir.isDirectory) {
    pluginsRootDir.listFiles()
        ?.filter { entry ->
            !entry.name.startsWith(".") &&
                !entry.name.equals("README.md", ignoreCase = true) &&
                entry.isDirectory
        }
        ?.sortedBy { it.name }
        ?.forEach { pluginDir ->
            val pluginId = pluginDir.name
            if (!pluginIdRegex.matches(pluginId) || pluginId in reservedPluginIds) {
                throw GradleException(
                    "Invalid plugin directory name '$pluginId' under /plugins. " +
                        "Plugin IDs must be valid snake_case identifiers matching ^[a-z][a-z0-9_]*$ " +
                        "and cannot be Kotlin/Java keywords.",
                )
            }
            val buildFile = pluginDir.resolve("build.gradle.kts")
            if (!buildFile.isFile) {
                throw GradleException(
                    "Plugin '$pluginId' is missing required build script: " +
                        "plugins/$pluginId/build.gradle.kts",
                )
            }
            val entrypointRelPath =
                "com/jwwhangbo/tossfront_custom_launcher/plugins/$pluginId/PluginEntrypoint.kt"
            val javaEntrypoint = pluginDir.resolve("src/main/java/$entrypointRelPath")
            val kotlinEntrypoint = pluginDir.resolve("src/main/kotlin/$entrypointRelPath")
            if (!javaEntrypoint.isFile && !kotlinEntrypoint.isFile) {
                throw GradleException(
                    "Plugin '$pluginId' is missing required entrypoint file: " +
                        "plugins/$pluginId/src/main/java/$entrypointRelPath " +
                        "(or src/main/kotlin/$entrypointRelPath)",
                )
            }
            include(":plugins:$pluginId")
        }
}
