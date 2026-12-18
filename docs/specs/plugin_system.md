# Compile-Time Drop-In Plugin System

* **Author:** Jongwook Whangbo
* **Date:** 2026-12-18

## Reviewer Status

| Reviewer Lens | Status |
| :--- | :--- |
| `egm-design` (Architecture, Quotas & Fault Isolation) | completed |
| `egm-codebase-details` (Observability & Release Diagnostics) | completed |
| `egm-zoom-out` (Simplicity, YAGNI & Codebase Reuse) | completed |
| `egm-comprehension` (UX & Developer Ergonomics) | completed |
| `egm-implementation-readiness` (Migration & Compatibility) | completed |
| `egm-inventive-catalyst` (Contradiction Resolution) | completed |
| `egm-structural` (Document Layout) | not run (stopped by user) |

---

## Overview

`tossfront_custom_launcher` currently wires all UI screens, routes, and services inside a single `:app` module around Home Assistant. Adding new features (starting with Korean Public Transit arrival times, and later extensions by the author or contributors who clone the repository) currently requires editing [AppContainer.kt](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/AppContainer.kt), [LauncherApp.kt](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ui/navigation/LauncherApp.kt), [AppRoutes.kt](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ui/navigation/AppRoutes.kt), [HomeScreen.kt](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ui/screens/home/HomeScreen.kt), and [SettingsScreen.kt](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ui/screens/settings/SettingsScreen.kt).

This design introduces a **compile-time drop-in plugin system**:
1. **Shared Foundation Modules:** Extract Toss Design System tokens and components (`:core-tds`) plus plugin contracts (`:plugin-api`) out of `:app` so plugin modules can render native Compose TDS UI without circular Gradle dependencies. Home Assistant stays untouched inside `:app` as built-in core, and the hardcoded `TransitSettingsCard` placeholder in [SettingsScreen.kt](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ui/screens/settings/SettingsScreen.kt#L340-L375) is removed.
2. **Convention-Based Drop-In Discovery:** Dropping a `snake_case` Gradle module into `/plugins/<id>` implementing `com.jwwhangbo.tossfront_custom_launcher.plugins.<id>.PluginEntrypoint : LauncherPlugin` causes Gradle to include the module, link it into `:app`, and emit `GeneratedPluginRegistry.kt` at build time (no reflection, `ServiceLoader`, or runtime APK/DEX loading).
3. **Host Services & Enable/Disable Lifecycle:** Enabled plugins receive a `PluginHostContext` exposing scoped storage, credential encryption, a shared-pool HTTP client builder, logging, snackbar dispatch, and a lifecycle coroutine scope. Toggling a plugin off removes its Home sections and cancels background jobs while keeping saved credentials and settings on disk.
4. **Uniform UI & Routing Surfaces:**
   - **Home Tab:** Keeps its `Column` + `verticalScroll` layout; enabled plugins render bounded summary card sections below Home Assistant.
   - **Settings Tab:** Displays a single **"Plugins"** list card that routes to a host-rendered Plugin Settings subpage containing [TdsSubPageTopBar.kt](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ui/components/TdsSubPageTopBar.kt), a host-owned **Enable Plugin** toggle, and plugin-declared settings rendered from a typed field schema (including a navigation/action row escape hatch for interactive setup flows).
   - **Full-Screen Plugin Routes:** `:app` provides a generic `PluginScreen(pluginId, destination)` route that hides `LauncherTopBar` and `LauncherBottomBar`, provides consistent subpage top-bar chrome, and lets each plugin manage its own multi-step flows.

---

## Caught Bugs & Codebase Traps (Must Fix in Design)

The 6 review lenses audited the current codebase and caught concrete bugs that would break the launcher if implemented naively:

### 1. Navigation & UI Traps

* **Split-Brain Back Button Between Host `TdsSubPageTopBar` and Plugin Sub-Routing (Blocker/Major):**
  In [LauncherApp.kt](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ui/navigation/LauncherApp.kt#L208-L388), no existing screen wraps [TdsSubPageTopBar.kt](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ui/components/TdsSubPageTopBar.kt#L27-L83) at the outer `NavHost` level because subpages need dynamic `title`, `subtitle`, `tabularSubtitle`, and `trailing` action slots. If `:app` wraps a static `TdsSubPageTopBar` outside a plugin's internal sub-router, tapping the top-left Back arrow pops the entire `PluginScreen` off `:app`'s `NavController` even when the user is 3 steps deep inside the plugin—diverging from Android system Back (`BackHandler`).
  * **Resolution (Locked):** `:app`'s `PluginScreen(pluginId, initialDestination)` acts solely as a chrome-free full-screen container (hiding `LauncherTopBar` and `LauncherBottomBar`, applying system bar insets, and passing `onExitPlugin: () -> Unit`), while `:core-tds` exports `TdsPluginScaffold` (wrapping `TdsSubPageTopBar` + `BackHandler` helpers) so each plugin manages its own internal sub-route stack and binds `title`, `subtitle`, `trailing`, and back behavior directly to its active screen.
* **Closed `TdsIconAsset` Enum & Missing `TdsSwitch` Block `:core-tds` Extraction (Major):**
  * [TdsIcons.kt](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ui/components/TdsIcons.kt#L26-L43) hardcodes a closed `enum class TdsIconAsset` with 16 Home-Assistant/shell icons, and `TdsIcon`, `TdsCircleIconButton`, and [TdsTextField.kt](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ui/components/TdsTextField.kt#L41) only accept `TdsIconAsset`. Plugins cannot render bus, subway, or custom vector icons without `Painter` / `ImageVector` / `@DrawableRes` overloads.
  * `:app` currently has **no `TdsSwitch` toggle component** in `ui/components/` (required for both the master Enable Plugin toggle and boolean declarative settings fields).
  * [TdsSubPageTopBar.kt](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ui/components/TdsSubPageTopBar.kt#L20-L45) imports `com.jwwhangbo.tossfront_custom_launcher.R.string.action_back`, and `com.android.library` is not yet declared in [libs.versions.toml](file:///home/lg/Projects/tossfront_custom_launcher/gradle/libs.versions.toml#L41-L44). Moving `ic_tds_*` drawables and `action_back` into `:core-tds` while keeping the Kotlin package names `com.jwwhangbo.tossfront_custom_launcher.ui.theme` and `.ui.components` avoids import churn in Home Assistant screens.
* **Nested Scroll Rule & 1Hz Recomposition Churn on `HomeScreen` (Major):**
  [HomeScreen.kt](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ui/screens/home/HomeScreen.kt#L76-L83) uses `Column(Modifier.verticalScroll(...))`. Host rendering wraps each plugin section in `key(plugin.id)` with no artificial height ceiling (documenting in `LauncherPlugin` KDoc that unbounded vertical `LazyColumn` / `fillMaxHeight()` belong in `FullScreenContent`), and keeps plugin state collection inside each plugin's child composable so 1-second transit countdown ticks do not recompose Home Assistant tiles.
* **Zero-Plugin & Disabled-Plugin UI Edge Cases (Major/Nit):**
  * With `TransitSettingsCard` removed and Public Transit deferred, `:app` initially compiles with 0 plugins (unless a sample plugin is bundled); `SettingsScreen` must hide the `"Plugins"` card (or show an explicit empty state) when `GeneratedPluginRegistry` is empty.
  * Users must be able to configure a plugin's settings and open its setup `PluginScreen` **while the plugin is still disabled**, before turning it on for the Home screen.
  * Navigating to `PluginScreen(pluginId, destination)` for a removed, unknown, or faulted `pluginId` must show a fallback state or pop cleanly instead of rendering a blank screen with hidden top/bottom bars.

### 2. Lifecycle, Storage & Security Traps

* **Dead `CoroutineScope` on Re-Enable (Blocker):**
  If `PluginHostContext` exposes a single `CoroutineScope` property and cancels it when the user toggles a plugin Off, that scope becomes permanently dead (`isActive == false`). Toggling the plugin back On silently fails to start any jobs.
  * **Resolution:** Pass a fresh `CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineName("plugin:$id") + exceptionHandler)` into `plugin.onStart(activeScope)` on every enable transition and cancel it on `onStop()`.
* **`DataStore` Singleton Crash Across Disable/Re-Enable Cycles (Blocker):**
  The codebase uses typed `DataStoreFactory.create` ([HaLocalStore.kt](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ha/store/HaLocalStore.kt#L316-L330)), which enforces one active instance per file process-wide. Creating a `DataStore` inside a plugin's cancellable `CoroutineScope` permanently kills its internal actor when disabled, and creating a new instance on re-enable crashes with `IllegalStateException: There are multiple DataStores active for the same file`.
  * **Resolution:** Host maintains a process-wide `DataStore` cache keyed by `(pluginId, storeName)` backed by [AppContainer.kt](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/AppContainer.kt#L32)'s long-lived `appScope`.
* **Android Cloud Backup Brick & Shared Keystore Key in `TokenCipher` (Blocker):**
  [AndroidManifest.xml](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/AndroidManifest.xml#L10-L12) sets `android:allowBackup="true"`, while [backup_rules.xml](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/res/xml/backup_rules.xml#L8-L10) and [data_extraction_rules.xml](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/res/xml/data_extraction_rules.xml#L6-L13) only exclude `datastore/ha_system_store.json`. If encrypted plugin files are backed up and restored onto a device without the hardware-bound `AndroidKeyStore` key, `TokenCipher.decrypt()` permanently throws `AEADBadTagException`. Also, [TokenCipher.kt](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ha/store/TokenCipher.kt#L19-L26) currently hardcodes `"ha_oauth_aes_gcm_v1"`.
  * **Resolution:** Store all plugin files under `files/datastore/plugins/<pluginId>/`, exclude `datastore/plugins` in both backup XML files, keep Home Assistant's `"ha_oauth_aes_gcm_v1"` untouched, instantiate per-plugin Keystore aliases (`plugin_<id>_aes_gcm_v1`) or AES-GCM AAD binding, add a first-class `SecretText` field type to the declarative settings schema (commit on Save/Done, not per keystroke), and add a host **"Reset Plugin Data"** button on each plugin's settings subpage.

### 3. Always-On Kiosk Quota, Networking & Crash-Loop Traps

* **24/7 API Quota Drain & Home Assistant `OkHttpClient` Starvation (Blocker/Major):**
  As a countertop `CATEGORY_HOME` launcher, polling plugins running 24/7 while enabled will exhaust Korean transit API daily quotas (`1,000–10,000` calls/day) while the screen is asleep or parked on another tab. Additionally, [AppContainer.kt](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/AppContainer.kt#L38-L42) sets `.pingInterval(30, TimeUnit.SECONDS)` for Home Assistant's WebSocket and shares one `Dispatcher` (`maxRequestsPerHost = 5`).
  * **Resolution:** Expose `isHomeInteractive: StateFlow<Boolean>` on `PluginHostContext` (true only when Activity is `STARTED`, display is interactive, and Home tab is visible) so plugins pause background polling while preserving warm cached state on resume. Configure the plugin `OkHttpClient.Builder` with `.pingInterval(0, TimeUnit.MILLISECONDS)`, default call timeouts, and an isolated/bounded `Dispatcher` so hung plugin requests never starve Home Assistant WebSockets.
* **`CATEGORY_HOME` Crash-Loop Quarantine & Release Diagnostics (Blocker):**
  * Because plugins run in-process and `enabled = true` persists on disk, an uncaught plugin exception on startup or Home rendering can boot-loop the system home launcher, locking the user out of Settings. Add a host crash circuit breaker (`CoroutineExceptionHandler` + startup render breadcrumb) that auto-pauses a repeatedly crashing plugin into a `Faulted` state with an error badge in Settings while keeping Home Assistant working.
  * [AppLogger.kt](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/core/log/AppLogger.kt#L52-L67) drops 100% of logs in release builds (`if (!isDebuggable) return`), and `LogRedactor` only scrubs OAuth keys (`access_token`, `refresh_token`, `code`, `token`, `Bearer`), missing `apiKey`, `api_key`, `serviceKey`, and `secret`. Wrap plugin loggers with `pluginId` tags, extend `LogRedactor` (including active `SecretText` values), and keep a tiny bounded in-memory ring buffer of recent `WARN`/`ERROR` entries per plugin visible on its Settings subpage even in release APKs.

### 4. Gradle Build Discovery & Configuration Cache Traps

* **Configuration Cache, Name Validation & R8 Shrinking (Major):**
  * [gradle.properties](file:///home/lg/Projects/tossfront_custom_launcher/gradle.properties#L18-L20) enables `org.gradle.configuration-cache=true`. Scanning `/plugins/<id>` and generating `GeneratedPluginRegistry.kt` must use configuration-cache-safe inputs so adding or removing a plugin folder deterministically regenerates the registry.
  * Fail Gradle sync immediately with a clear error message if a non-dot folder under `/plugins/` violates `^[a-z][a-z0-9_]*$`, collides with a Kotlin keyword, or lacks `build.gradle.kts` / `PluginEntrypoint`—never skip broken plugin folders silently.
  * Provide a `build-logic` Gradle convention plugin (e.g., `id("tossfront.launcher.plugin")`) that wires `com.android.library`, `compileSdk = 37`, `minSdk = 33`, Compose, `:core-tds`, `:plugin-api`, derived `namespace`, and `resourcePrefix = "<id>_"` so drop-in plugins need only a few lines of Gradle config and cannot silently overwrite each other's Android resources.
  * Verify R8 release shrinking (`./gradlew assembleRelease`, see [app/build.gradle.kts](file:///home/lg/Projects/tossfront_custom_launcher/app/build.gradle.kts#L24-L30)) with consumer ProGuard rules if `kotlinx.serialization` is used across `:plugin-api` and plugin modules.

---

## Goals vs. Non-Goals

* **In-Scope Goals:**
  * Extract `:core-tds` (theme, components, open icon overloads, new `TdsSwitch`, preview annotations) and `:plugin-api` (plugin contract, `PluginHostContext`, declarative settings schema + escape-hatch row, `FakePluginHostContext` for previews/tests).
  * Keep Home Assistant in `:app` untouched and remove the hardcoded `TransitSettingsCard` from [SettingsScreen.kt](file:///home/lg/Projects/tossfront_custom_launcher/app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ui/screens/settings/SettingsScreen.kt#L112).
  * Implement configuration-cache-safe `/plugins/<id>` Gradle discovery, convention plugin setup, and `GeneratedPluginRegistry.kt` generation.
  * Build host lifecycle management (enable/disable state persistence, fresh per-activation `CoroutineScope`, `appScope`-cached per-plugin `DataStore`, isolated `TokenCipher`, `isHomeInteractive` signal, fault quarantine, and per-plugin data reset).
  * Wire bounded plugin sections into `HomeScreen`, the `"Plugins"` list + declarative Plugin Settings subpage into `SettingsScreen`, and full-screen `PluginScreen(pluginId, destination)` navigation into `LauncherApp`.
* **Out-of-Scope Non-Goals:**
  * Runtime sideloading of external plugin APKs, dynamic DEX loading, or cross-process IPC sandboxing.
  * Migrating built-in Home Assistant code into `/plugins/home_assistant`.
  * Public Transit API selection, station search UX, and live arrival polling implementation (deferred to the first real plugin milestone).
  * Cross-plugin event buses or Automation tab integration (deferred with the Automation tab).

---

## Alternatives Weighed

* **Runtime External APK / Dynamic DEX Plugin Loader:** Rejected by author: requires custom UI serialization instead of direct Jetpack Compose `TdsCard` rendering, runs into Android 13+/14+ dynamic code loading restrictions, and adds unnecessary complexity when plugins are compiled from `/plugins/<id>` at build time.
* **Java `ServiceLoader` Reflection Discovery:** Rejected by author: enforcing a strict folder and `PluginEntrypoint` naming convention allows simple build-time registry generation without reflection or `META-INF/services` R8 stripping edge cases.
* **Migrating Home Assistant into `/plugins/home_assistant`:** Rejected by author: core Home Assistant functionality is already complete and stable in `:app`; keeping it in core avoids high-risk churn.
* **Switching `HomeScreen` to a Multi-Section `LazyColumn`:** Rejected by author: keeping `HomeScreen` as a `Column` + `verticalScroll` (`ScrollView + VStack`) stays simpler for countertop dashboard sections, using full-screen routes for long virtualized lists.
* **Plugin-Injected Root `SettingsScreen` Cards:** Rejected by author: replaced with a single `"Plugins"` list card routing to a standardized per-plugin settings subpage with a master Enable/Disable toggle.
* **Free-Form `@Composable` Plugin Settings Subpage (Flagged by `egm-zoom-out`):** Weighed against declarative field schemas (`egm-zoom-out` noted that `@Composable SettingsContent()` using `:core-tds` rows avoids building a host form renderer). Author selected declarative scalar fields (`Toggle`, `Text`, `SecretText`, `Select`) plus a `Navigation/Action` escape-hatch row to enforce strict visual uniformity across plugin settings pages while still allowing custom interactive subpages.

---

## Key Decisions (Locked for Implementation)

1. **Drop-in convention:** `/plugins/<id>` (`snake_case`) exposing `com.jwwhangbo.tossfront_custom_launcher.plugins.<id>.PluginEntrypoint : LauncherPlugin`, compiled into `GeneratedPluginRegistry.kt` via configuration-cache-safe Gradle discovery.
2. **Core preservation:** Home Assistant stays in `:app`; `TransitSettingsCard` is deleted; `:core-tds` keeps existing UI package names to minimize `:app` diffs.
3. **Disable behavior:** Toggling a plugin off hides its Home section and cancels its active `CoroutineScope` jobs while preserving saved settings and encrypted credentials on disk (with an explicit "Reset Plugin Data" button for manual wipe).
4. **Settings structure:** Root `SettingsScreen` shows a `"Plugins"` list card → host-rendered Plugin Settings subpage (`TdsSubPageTopBar` + Enable toggle + declarative fields including `SecretText` and `Navigation/Action` escape-hatch rows).
5. **Full-screen plugin routing:** `:app` pushes `PluginScreen(pluginId, initialDestination)` as a chrome-free full-screen container (hiding `LauncherTopBar` and `LauncherBottomBar`), and plugins manage their own internal route stack using `TdsPluginScaffold` (`TdsSubPageTopBar` + `BackHandler`) from `:core-tds`.
6. **End-to-end validation skeleton:** Ship a minimal `/plugins/public_transit_times` skeleton alongside the plugin infrastructure to validate Gradle auto-discovery, Settings declarative fields + escape-hatch navigation, Home card rendering, and `assembleRelease` end-to-end.
