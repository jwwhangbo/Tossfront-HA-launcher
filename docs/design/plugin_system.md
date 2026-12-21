# Implementation Plan: Compile-Time Drop-In Plugin System

Specification reference: [plugin_system.md](file:///home/lg/Projects/tossfront_custom_launcher/docs/specs/plugin_system.md)

## Target Module Architecture

```mermaid
flowchart TD
    PT[":plugins:public_transit_times\n(and any /plugins/<id>)"] --> API[":plugin-api"]
    PT --> TDS[":core-tds"]
    APP[":app\n(Launcher Shell + Home Assistant Core)"] --> PT
    APP --> API
    APP --> TDS
    BL["build-logic\n(id: tossfront.launcher.plugin)"] -. configures .-> PT
```

---

## Phase 1: Gradle Build Logic & `:core-tds` Extraction

### 1.1 Version Catalog & Root Gradle Setup
* **[libs.versions.toml](file:///home/lg/Projects/tossfront_custom_launcher/gradle/libs.versions.toml)**
  * Add `android-library = { id = "com.android.library", version.ref = "agp" }` under `[plugins]`.
  * Add `android-gradlePlugin = { group = "com.android.tools.build", name = "gradle", version.ref = "agp" }` and `compose-gradlePlugin = { group = "org.jetbrains.kotlin", name = "compose-compiler-gradle-plugin", version.ref = "kotlin" }` under `[libraries]` for `build-logic`.
* **[build.gradle.kts](file:///home/lg/Projects/tossfront_custom_launcher/build.gradle.kts)**
  * Register `alias(libs.plugins.android.library) apply false`.
* **`build-logic/` Composite Build (`tossfront.launcher.plugin`)**
  * Create `build-logic/settings.gradle.kts` and `build-logic/build.gradle.kts` exposing convention plugin `tossfront.launcher.plugin`.
  * Automatically applies `com.android.library`, `org.jetbrains.kotlin.plugin.compose`, and `org.jetbrains.kotlin.plugin.serialization`, and sets:
    * `android.namespace = "com.jwwhangbo.tossfront_custom_launcher.plugins.${project.name}"`
    * `android.resourcePrefix = "${project.name}_"`
    * `compileSdk = 37`, `minSdk = 33`, `JavaVersion.VERSION_11`, `buildFeatures.compose = true`
    * Default dependencies on `project(":core-tds")`, `project(":plugin-api")`, Compose BOM/UI/Material3/Tooling, Coroutines, and Serialization.
  * Result: a drop-in `/plugins/<id>/build.gradle.kts` needs only:
    ```kotlin
    plugins {
        id("tossfront.launcher.plugin")
    }
    ```

### 1.2 Extract `:core-tds` Without Breaking `:app` Imports
* Create `core-tds/build.gradle.kts` (`namespace = "com.jwwhangbo.tossfront_custom_launcher.core.tds"`).
* **Move files verbatim (preserving package names `com.jwwhangbo.tossfront_custom_launcher.ui.theme` and `.ui.components`)**:
  * `ui/theme/`: `TdsColors.kt`, `TdsModifiers.kt`, `TdsShapes.kt`, `TdsTypography.kt`, `Theme.kt`
  * `ui/components/`: `TdsButton.kt`, `TdsCard.kt`, `TdsIcons.kt`, `TdsListRow.kt`, `TdsPill.kt`, `TdsPreviews.kt`, `TdsSliders.kt`, `TdsSubPageTopBar.kt`, `TdsTextField.kt`
  * `res/font/`: `pretendard_variable.ttf`, `tossface.ttf`
  * `res/drawable/`: all 16 `ic_tds_*.xml` vector drawables
  * `res/values/strings.xml`: `action_back` (`뒤로 가기`)
* Update only the 3 `R` imports inside `:core-tds` (`TdsTypography.kt`, `TdsIcons.kt`, `TdsSubPageTopBar.kt`) to `com.jwwhangbo.tossfront_custom_launcher.core.tds.R`. Zero Home Assistant files in `:app` need import edits.
* **Extend & Add TDS Components in `:core-tds`**:
  1. **Open Icon Overloads (`TdsIcons.kt`, `TdsButton.kt`, `TdsTextField.kt`)**: Add `Painter` and `ImageVector` overloads alongside `TdsIconAsset` so plugins can render their own vector icons without editing `:core-tds`.
  2. **`TdsSwitch.kt`**: TDS pill toggle switch (`#3182F6` active track, `TdsTheme.colors.chip` inactive track, animated thumb, 48dp minimum touch target, `Role.Switch` semantics).
  3. **`TdsPluginScaffold.kt`**: Standard full-screen subpage wrapper for plugin routes:
     ```kotlin
     @Composable
     fun TdsPluginScaffold(
         title: String,
         onBackClick: () -> Unit,
         modifier: Modifier = Modifier,
         subtitle: String? = null,
         tabularSubtitle: Boolean = false,
         applySystemBarPadding: Boolean = true,
         trailing: (@Composable RowScope.() -> Unit)? = null,
         content: @Composable ColumnScope.() -> Unit,
     )
     ```
     Applies `TdsTheme.colors.canvas`, optional status/navigation bar insets, `TdsSubPageTopBar`, and `BackHandler(onBack = onBackClick)` so top-bar Back and system Back stay unified across internal plugin stacks.
  4. **`TdsSectionHeader.kt`**: Reusable section title + optional `TdsStatusBadge` + optional trailing action slot for consistent Home section headers.

---

## Phase 2: `:plugin-api` Module & Contracts

Create `plugin-api/build.gradle.kts` (`namespace = "com.jwwhangbo.tossfront_custom_launcher.plugin.api"`, `consumerProguardFiles("consumer-rules.pro")`).

### 2.1 Shared Logging Promotion
* Move [AppLogger.kt](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/core/log/AppLogger.kt) (keeping package `com.jwwhangbo.tossfront_custom_launcher.core.log`) into `:plugin-api` so both `:app` and plugins share it without import churn.
* Expand `LogRedactor` to redact `api_key`, `apikey`, `service_key`, `servicekey`, `client_secret`, `secret`, `password`, and runtime-registered `SecretText` values.

### 2.2 Core Kotlin Interfaces (`com.jwwhangbo.tossfront_custom_launcher.plugin.api`)

```kotlin
/**
 * Supports either raw Kotlin strings (quick prototyping) or Android @StringRes IDs from strings.xml.
 */
@Immutable
sealed interface PluginText {
    data class Raw(val value: String) : PluginText
    data class Resource(@param:StringRes val resId: Int, val formatArgs: List<Any> = emptyList()) : PluginText

    companion object {
        fun of(value: String): PluginText = Raw(value)
        fun of(@StringRes resId: Int, vararg args: Any): PluginText = Resource(resId, args.toList())
    }
}

@Composable
fun PluginText.asString(): String = when (this) {
    is PluginText.Raw -> value
    is PluginText.Resource -> if (formatArgs.isEmpty()) {
        stringResource(resId)
    } else {
        stringResource(resId, *formatArgs.toTypedArray())
    }
}

@Immutable
data class PluginDescriptor(
    val id: String,
    val displayName: PluginText,
    val description: PluginText,
    val version: String = "0.1.0",
    val iconEmoji: String = "🧩",
    val defaultEnabled: Boolean = true,
    val order: Int = 100,
) {
    /** Convenience constructor for raw String prototyping. */
    constructor(
        id: String,
        displayName: String,
        description: String,
        version: String = "0.1.0",
        iconEmoji: String = "🧩",
        defaultEnabled: Boolean = true,
        order: Int = 100,
    ) : this(id, PluginText.Raw(displayName), PluginText.Raw(description), version, iconEmoji, defaultEnabled, order)

    /** Convenience constructor for strings.xml @StringRes IDs. */
    constructor(
        id: String,
        @StringRes displayNameRes: Int,
        @StringRes descriptionRes: Int,
        version: String = "0.1.0",
        iconEmoji: String = "🧩",
        defaultEnabled: Boolean = true,
        order: Int = 100,
    ) : this(id, PluginText.Resource(displayNameRes), PluginText.Resource(descriptionRes), version, iconEmoji, defaultEnabled, order)
}

interface LauncherPlugin {
    val descriptor: PluginDescriptor

    /** Called once at app startup regardless of enabled state (bind stores/config). */
    fun initialize(hostContext: PluginHostContext) {}

    /** Called with a fresh SupervisorJob scope each time the plugin becomes active/enabled. */
    fun onStart(pluginScope: CoroutineScope) {}

    /** Called right before the active pluginScope is cancelled when disabled or quarantined. */
    fun onStop() {}

    /** Called after the user triggers "Reset Plugin Data" in Settings so in-memory caches clear. */
    fun onResetData() {}

    /** Declarative settings schema rendered inside the host-owned Plugin Settings subpage. */
    fun settingsSchema(): List<PluginSettingItem> = emptyList()

    /** Home section rendered on HomeScreen when enabled. Must not use unbounded vertical LazyColumn / fillMaxHeight(). */
    @Composable
    fun HomeSection(uiContext: PluginUiContext)

    /** Chrome-free full-screen destination; wrap each internal sub-route in TdsPluginScaffold. */
    @Composable
    fun FullScreenContent(
        initialDestination: String,
        uiContext: PluginUiContext,
        onExit: () -> Unit,
    ) {}
}
```

### 2.3 `PluginHostContext`, Storage, & Declarative Settings Schema

```kotlin
interface PluginHostContext {
    val pluginId: String
    val logger: AppLogger
    /** True only when MainActivity is STARTED, display is interactive (screen on), and Home tab is selected. */
    val isHomeInteractive: StateFlow<Boolean>
    val settingsValues: PluginSettingsReader
    val secretStore: PluginSecretStore

    /** Resolves an Android @StringRes from the merged APK resources for non-Composable code. */
    fun getString(@StringRes resId: Int, vararg formatArgs: Any): String

    /** Shares AppContainer's connection pool with pingInterval=0, call timeout, bounded Dispatcher, and pluginId tag. */
    fun newHttpClientBuilder(): OkHttpClient.Builder

    /** Process-wide cached DataStore backed by long-lived appScope under files/datastore/plugins/<pluginId>/. */
    fun <T> dataStore(
        fileName: String,
        serializer: Serializer<T>,
    ): DataStore<T>

    fun showSnackbar(message: String)
    fun showSnackbar(@StringRes resId: Int, vararg formatArgs: Any) = showSnackbar(getString(resId, *formatArgs))
}

@Immutable
data class PluginUiContext(
    val applySystemBarPadding: Boolean,
    val openFullScreen: (destination: String) -> Unit,
    val openPluginSettings: () -> Unit,
)
```

* **`PluginSettingItem` (sealed interface — labels accept `PluginText` with overloaded `String` and `@StringRes Int` constructors)**:
  * `SectionHeader(val id: String, val title: PluginText)`
  * `Toggle(val key: String, val title: PluginText, val subtitle: PluginText? = null, val defaultValue: Boolean = false)`
  * `TextInput(val key: String, val title: PluginText, val subtitle: PluginText? = null, val placeholder: PluginText = PluginText.Raw(""), val defaultValue: String = "", val validate: (String) -> String? = { null })` — commits on explicit Save / IME Done, showing inline validation errors.
  * `SecretText(val key: String, val title: PluginText, val subtitle: PluginText? = null, val placeholder: PluginText = PluginText.Raw(""), val validate: (String) -> String? = { null })` — masked UI with reveal/clear controls; persisted exclusively in `PluginSecretStore` (Android Keystore AES-GCM) and auto-registered with `LogRedactor`.
  * `SingleSelect(val key: String, val title: PluginText, val subtitle: PluginText? = null, val options: List<SelectOption>, val defaultValue: String, val variant: SingleSelectVariant = SingleSelectVariant.Pill)` (where `SelectOption(val value: String, val label: PluginText)` also provides `String` and `@StringRes` constructors)
    * `SingleSelectVariant.Dropdown` places the selector beside the title when the widest option fits and below it otherwise. Both variants store the selected option’s string value.
  * `NavigationRow(val id: String, val title: PluginText, val subtitle: PluginText? = null, val badgeText: PluginText? = null, val destination: String)` — escape hatch opening `AppRoute.PluginScreen(pluginId, destination)` (accessible even while the plugin is disabled so users can pre-configure stops/accounts).
  * `ActionRow(val id: String, val title: PluginText, val subtitle: PluginText? = null, val actionLabel: PluginText, val onTrigger: suspend () -> Result<String>)` — async action button (e.g., connection/API key check).
* **`FakePluginHostContext`**: Pure-Kotlin in-memory implementation shipped in `:plugin-api` (with an optional map of `resId -> String` / fallback `"res:$resId"` for `getString`) so plugins can run `@TossFrontScreenPreview` and JVM unit tests without mocking Android Keystore, DataStore, or Android `Resources`.
* **`consumer-rules.pro`**: Preserves `LauncherPlugin` implementations and `kotlinx.serialization` generated serializers under R8 optimization.

---

## Phase 3: Configuration-Cache-Safe `/plugins/<id>` Discovery & Codegen

* **[settings.gradle.kts](file:///home/lg/Projects/tossfront_custom_launcher/settings.gradle.kts)**
  * `includeBuild("build-logic")`, `include(":app", ":core-tds", ":plugin-api")`.
  * Scan `rootDir.resolve("plugins")` if present:
    * Ignore hidden dot-files (`.DS_Store`, `.gitkeep`) and a top-level `README.md`.
    * For every directory `<id>`:
      1. Validate `<id>` matches `^[a-z][a-z0-9_]*$` and is not a Kotlin keyword; otherwise throw `GradleException` with a clear naming fix message.
      2. Require `plugins/<id>/build.gradle.kts` and `plugins/<id>/src/main/(java|kotlin)/com/jwwhangbo/tossfront_custom_launcher/plugins/<id>/PluginEntrypoint.kt`; otherwise throw `GradleException` naming the missing expected file.
      3. Call `include(":plugins:$id")`.
* **[app/build.gradle.kts](file:///home/lg/Projects/tossfront_custom_launcher/app/build.gradle.kts)**
  * Depend on `project(":core-tds")`, `project(":plugin-api")`, and every discovered `:plugins:<id>` subproject.
  * Register `@CacheableTask abstract class GeneratePluginRegistryTask : DefaultTask()` taking `@get:Input abstract val pluginIds: ListProperty<String>` and `@get:OutputDirectory abstract val outputDir: DirectoryProperty`.
  * Wire into AGP 9 variant sources via `androidComponents { onVariants { variant -> variant.sources.java?.addGeneratedSourceDirectory(taskProvider, GeneratePluginRegistryTask::outputDir) } }`.
  * Emits `com.jwwhangbo.tossfront_custom_launcher.plugin.GeneratedPluginRegistry` with `fun createPlugins(): List<LauncherPlugin>` sorted deterministically by `(descriptor.order, descriptor.id)`.

---

## Phase 4: Host Runtime, Safety Guards, & UI Integration in `:app`

### 4.1 Backup Exclusions & Per-Plugin Storage/Crypto
* **[backup_rules.xml](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/res/xml/backup_rules.xml)** & **[data_extraction_rules.xml](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/res/xml/data_extraction_rules.xml)**: Add `<exclude domain="file" path="datastore/plugins" />` alongside `datastore/ha_system_store.json`.
* **`app/.../plugin/AndroidPluginSecretStore.kt`**: Wraps `AndroidKeystoreTokenCipher(keyAlias = "plugin_${pluginId}_aes_gcm_v1")` (leaving Home Assistant's `"ha_oauth_aes_gcm_v1"` untouched) backed by `files/datastore/plugins/<pluginId>/_secrets.json`, degrading cleanly on `GeneralSecurityException` and exposing `wipeAll()` (deleting both file and Keystore entry) for "Reset Plugin Data".

### 4.2 `PluginRuntimeManager` (`app/.../plugin/PluginRuntimeManager.kt`)
* Persists host plugin registry metadata (`enabledByPluginId`, fault state / startup breadcrumbs) in `files/datastore/plugins/_host_registry.json` (`ignoreUnknownKeys = true`).
* Tracks per-plugin runtime status:
  * `Disabled`
  * `Active`
  * `Faulted(lastError: String, failedAtEpochMs: Long, crashCount: Int)`
* **Enable/Disable & Fault Circuit Breaker**:
  * On enable: writes a startup breadcrumb, creates a fresh `CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineName("plugin:$id") + exceptionHandler)`, calls `plugin.onStart(scope)`, and clears the startup breadcrumb once startup succeeds.
  * Uncaught coroutine exceptions or 2 consecutive uncompleted startup breadcrumbs trip the plugin to `Faulted` (cancelling its scope and hiding its Home card while keeping Home Assistant and Settings operational).
  * On disable: calls `plugin.onStop()`, cancels the active scope, hides Home section, keeps files/secrets intact.
  * On `resetPluginData(pluginId)`: stops active scope if running, deletes `files/datastore/plugins/<pluginId>/` + Keystore alias `plugin_<id>_aes_gcm_v1`, resets declarative field values to schema defaults, calls `plugin.onResetData()`, and restarts if enabled.
* **Diagnostics Ring Buffer**: Captures last 20 redacted `WARN`/`ERROR` log lines per `pluginId` (active in both debug and release builds) for display on the Plugin Settings subpage.
* **Isolated HTTP Builder**: `okHttpClient.newBuilder().pingInterval(0, TimeUnit.MILLISECONDS).callTimeout(15, TimeUnit.SECONDS).dispatcher(pluginDispatcher).addInterceptor(pluginAttributionInterceptor)`.

### 4.3 Navigation & Screen Updates in `:app`
* **[AppContainer.kt](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/AppContainer.kt)**: Instantiate `pluginRuntimeManager` using `GeneratedPluginRegistry.createPlugins()`.
* **[AppRoutes.kt](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ui/navigation/AppRoutes.kt)**:
  * Add `@Serializable data class PluginSettings(val pluginId: String) : AppRoute`
  * Add `@Serializable data class PluginScreen(val pluginId: String, val destination: String = "") : AppRoute`
* **[HomeScreen.kt](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ui/screens/home/HomeScreen.kt)**:
  * Below the Home Assistant section, iterate over `activePlugins` wrapped in `key(plugin.descriptor.id) { plugin.HomeSection(uiContext) }` with no artificial height ceiling so multi-card plugin sections grow naturally while keeping plugin recompositions isolated.
* **[SettingsScreen.kt](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ui/screens/settings/SettingsScreen.kt)**:
  * Delete `TransitSettingsCard()`.
  * Add `PluginsSettingsCard` (rendered whenever `installedPlugins.isNotEmpty()`) showing one `TdsListRow` per plugin (emoji container, `displayName`, `description`, and `TdsStatusBadge`: `사용 중` / `꺼짐` / `오류`) routing to `AppRoute.PluginSettings(pluginId)`.
* **`PluginSettingsScreen.kt` (new in `app/.../ui/screens/settings/`)**:
  * Renders `TdsSubPageTopBar` (`displayName`, `v<version>`), master **플러그인 사용** `TdsSwitch` card, fault error banner + collapsible recent diagnostic log card (when errors exist), declarative `PluginSettingItem` controls, and bottom **"플러그인 데이터 초기화"** reset button with confirmation dialog.
* **[LauncherApp.kt](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ui/navigation/LauncherApp.kt)**:
  * Compute and push `isHomeInteractive` (`Lifecycle.State.STARTED` + screen interactive state via `PowerManager` / screen broadcast receiver + `currentTab == MainTab.Home`) to `PluginRuntimeManager`.
  * Register `composable<AppRoute.PluginSettings>` and `composable<AppRoute.PluginScreen>` (hiding `LauncherTopBar` and `LauncherBottomBar`, with safe pop fallback if `pluginId` is missing).

---

## Phase 5: Minimal `/plugins/public_transit_times` Skeleton

Create `plugins/public_transit_times/`:
* `build.gradle.kts`: 3-line `plugins { id("tossfront.launcher.plugin") }`.
* `src/main/res/values/strings.xml`: `public_transit_times_*`-prefixed Korean labels.
* `src/main/java/com/jwwhangbo/tossfront_custom_launcher/plugins/public_transit_times/PluginEntrypoint.kt`:
  * `descriptor`: uses `@StringRes` constructor (`id = "public_transit_times"`, `displayNameRes = R.string.public_transit_times_name`, `descriptionRes = R.string.public_transit_times_description`, `iconEmoji = "🚌"`, `defaultEnabled = true`).
  * `settingsSchema()` (using `R.string.public_transit_times_*` `@StringRes` constructors):
    * `SecretText(key = "transit_api_key", titleRes = R.string.public_transit_times_setting_api_key, ...)`
    * `SingleSelect(key = "refresh_interval_sec", titleRes = R.string.public_transit_times_setting_interval, options = [30s, 60s], defaultValue = "30")`
    * `Toggle(key = "show_subway", titleRes = R.string.public_transit_times_setting_show_subway, defaultValue = true)`
    * `Toggle(key = "show_bus", titleRes = R.string.public_transit_times_setting_show_bus, defaultValue = true)`
    * `NavigationRow(id = "manage_stops", titleRes = R.string.public_transit_times_setting_manage_stops, destination = "stops")`
  * `HomeSection`: Renders `TdsSectionHeader("대중교통 도착 정보")` + TDS summary placeholder card reflecting whether the API key/stops are configured and offering quick navigation to `"stops"` or plugin settings, while observing `hostContext.isHomeInteractive` in its `onStart` job.
  * `FullScreenContent`: Demonstrates a 2-step plugin-owned internal route stack (`"stops"` list placeholder → `"add_stop"` sub-page placeholder) wrapped in `TdsPluginScaffold`, proving top-bar Back and system Back pop `"add_stop"` → `"stops"` → `onExit()`.

---

## Phase 6: Verification Plan

1. **Unit Tests (`./gradlew testDebugUnitTest`)**:
   * `PluginRuntimeManagerTest`: verifies enable → disable → re-enable creates fresh `CoroutineScope`, keeps `DataStore` alive across toggles without singleton crashes, trips `Faulted` circuit breaker on uncaught plugin coroutine exception, and wipes only target plugin storage on `resetPluginData`.
   * `LogRedactorTest`: verifies redaction of `apiKey`, `serviceKey`, `secret`, and dynamic `SecretText` values.
   * `PublicTransitTimesPluginTest`: verifies skeleton initialization and declarative settings binding against `FakePluginHostContext`.
2. **Configuration Cache & Discovery Tests**:
   * Run `./gradlew assembleDebug` twice to verify Gradle Configuration Cache hit/reuse.
3. **Release R8 Verification (`./gradlew assembleRelease`)**:
   * Confirm R8 optimization + shrinking succeeds across `:app`, `:core-tds`, `:plugin-api`, and `:plugins:public_transit_times`.
