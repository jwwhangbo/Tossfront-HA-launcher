# Toss Front Launcher — Plugin Authoring Guide (`SKILLS.md`)

Guide for building compile-time drop-in plugins under `/plugins/<id>` for `tossfront_custom_launcher` (Toss Front 1st Gen, 7" portrait `800×1280`, `minSdk = 33`, `targetSdk = 37`, Jetpack Compose + Toss Design System).

Reference implementation: [`public_transit_times/PluginEntrypoint.kt`](public_transit_times/src/main/java/com/jwwhangbo/tossfront_custom_launcher/plugins/public_transit_times/PluginEntrypoint.kt)
Architecture & spec: [`../docs/specs/plugin_system.md`](../docs/specs/plugin_system.md) · [`../docs/design/plugin_system.md`](../docs/design/plugin_system.md)

---

## 1. What Can Be Built

A plugin can contribute up to four surfaces without editing `:app`, `settings.gradle.kts`, or `:core-tds`:

1. **Home Section (`LauncherPlugin.HomeSection`)**
   - Free-form Jetpack Compose UI rendered below the built-in Home Assistant section on the Home tab whenever the plugin is enabled.
   - Receives `PluginUiContext` (`applySystemBarPadding`, `openFullScreen(destination)`, `openPluginSettings()`).
2. **Declarative Settings (`LauncherPlugin.settingsSchema`)**
   - Rendered automatically inside the host-owned **Plugin Settings** subpage (`Settings → Plugins → <Plugin>`), alongside the host-owned **Enable/Disable** switch, fault/diagnostic log viewer, and **Reset Plugin Data** action.
   - Supported `PluginSettingItem` types (all accept raw `String` or `@StringRes Int`):
     - `SectionHeader` — visual group title
     - `Toggle` — boolean `TdsSwitch`
     - `TextInput` — single-line input with inline validation and explicit Save / IME Done commit
     - `SecretText` — masked input (show/hide/clear) persisted in per-plugin Android Keystore AES-GCM and auto-registered with `LogRedactor`
     - `SingleSelect` — one choice from a list of `SelectOption` entries. Set `defaultValue` to an option’s stable string `value`. Both variants store that value, so you can change the presentation without migrating settings.
       - `SingleSelectVariant.Pill` (default) shows all options as pills that wrap across rows.
       - Pass `variant = SingleSelectVariant.Dropdown` for a menu. The host places it beside the title when the widest localized label fits. If space is tight or any label contains a newline, the menu field spans the full width below the title. The host measures all labels at the current font scale, so switching options keeps the layout stable.
     - `Date` — calendar date picker stored as ISO-8601 `YYYY-MM-DD` (read via `settingsValues.getLocalDate` / `localDateFlow`)
     - `Time` — clock time picker (`is24Hour`) stored as ISO-8601 `HH:mm` (read via `settingsValues.getLocalTime` / `localTimeFlow`)
     - `DateTime` — 2-step date + time picker (`is24Hour`) stored as ISO-8601 `YYYY-MM-DDTHH:mm` (read via `settingsValues.getLocalDateTime` / `localDateTimeFlow`)
     - `NavigationRow` — escape hatch launching `FullScreenContent(destination)` (accessible even while the plugin is disabled so users can pre-configure before enabling)
     - `ActionRow` — async button (`suspend () -> Result<String>`) whose result displays in the host snackbar
3. **Full-Screen Subpages (`LauncherPlugin.FullScreenContent`)**
   - Chrome-free full-screen route (`LauncherTopBar` and `LauncherBottomBar` hidden).
   - Plugins own their internal back stack (e.g., list → search/add → detail) and call `onExit()` when popping the root destination.
4. **Host Services (`PluginHostContext`, passed to `initialize`)**
   - `isHomeInteractive: StateFlow<Boolean>` — `true` only when `MainActivity` is `STARTED`, the display is on/interactive, and the Home tab is selected.
   - `settingsValues: PluginSettingsReader` — reactive `StateFlow`/`Flow` access to declarative settings.
   - `secretStore: PluginSecretStore` — per-plugin encrypted key-value store (`plugin_<id>_aes_gcm_v1`).
   - `dataStore(fileName, serializer)` — process-wide cached `DataStore<T>` under `files/datastore/plugins/<id>/` backed by the host's long-lived `appScope`.
   - `newHttpClientBuilder()` — shares the host connection pool with `pingInterval = 0`, 15s call timeout, bounded plugin `Dispatcher`, and `pluginId` request tagging.
   - `logger: AppLogger` — auto-tagged `Plugin.<id>.<tag>`, auto-redacted via `LogRedactor`, and captures the last 20 `WARN`/`ERROR` entries into the Plugin Settings diagnostics card even in release builds.
   - `getString(@StringRes resId, vararg args)` and `showSnackbar(...)`.

---

## 2. Required Module Structure & Conventions

Gradle auto-discovers every directory under `/plugins/` and generates `GeneratedPluginRegistry` at build time. A build fails fast if any of these requirements are violated:

1. **Directory name (`<id>`)**:
   - Must match `^[a-z][a-z0-9_]*$` (`snake_case`) and must not be a Kotlin/Java keyword.
2. **Build script**:
   - `/plugins/<id>/build.gradle.kts` must exist and apply the convention plugin:
     ```kotlin
     plugins {
         id("tossfront.launcher.plugin")
     }
     ```
   - This automatically configures `com.android.library`, Compose, `kotlinx.serialization`, `namespace = "com.jwwhangbo.tossfront_custom_launcher.plugins.<id>"`, `resourcePrefix = "<id>_"`, `minSdk = 33`, `compileSdk = 37`, Java 11, and dependencies on `:core-tds`, `:plugin-api`, Compose, Coroutines, Serialization, and JUnit.
   - Add extra third-party libraries inside `dependencies { ... }` only when your plugin specifically needs them.
3. **Entrypoint class**:
   - File: `/plugins/<id>/src/main/java/com/jwwhangbo/tossfront_custom_launcher/plugins/<id>/PluginEntrypoint.kt` (or `src/main/kotlin/...`).
   - Class: `class PluginEntrypoint : LauncherPlugin` with a **public no-arg constructor**.
   - `descriptor.id` must match the directory name `<id>`.
4. **Resources (`src/main/res/`)**:
   - Prefix every XML resource name (`strings.xml`, drawables, etc.) with `<id>_` (enforced by `resourcePrefix`).
   - Prefer `@StringRes` constructors on `PluginDescriptor` and `PluginSettingItem` for localized Korean copy; raw `String` constructors are supported for quick prototyping.

---

## 3. Rules & Guardrails to Follow

### Lifecycle & Coroutines
- Start all background work inside `onStart(pluginScope)` using **only** the `pluginScope` passed into that call.
- A **fresh** `SupervisorJob` scope is passed on every enable cycle and cancelled on disable. Never store a cancelled scope or create unmanaged `GlobalScope` / standalone `CoroutineScope` jobs.
- Release ephemeral state in `onStop()` and clear in-memory caches in `onResetData()`.
- Keep `initialize(hostContext)` fast and synchronous (bind `hostContext` and lazy handles only; defer I/O to `onStart`).

### Always-On Kiosk Power & Network Discipline
- Gate all polling loops and periodic refresh jobs on `hostContext.isHomeInteractive` (e.g., `collectLatest { interactive -> if (interactive) pollLoop() }`) so network calls pause when the screen is off or another tab is active.
- Create HTTP clients via `hostContext.newHttpClientBuilder().build()`. Avoid constructing standalone `OkHttpClient()` instances.

### Storage, Secrets, & Logging
- Store API keys, tokens, and credentials exclusively via `PluginSettingItem.SecretText` / `hostContext.secretStore`. Never store secrets in `TextInput`, `DataStore`, or hardcoded constants.
- Pass simple file names to `hostContext.dataStore(fileName, serializer)` (e.g., `"stops.json"`). Path separators (`/`, `\`), `..`, `_host_registry.json`, and `_secrets.json` are rejected.
- Always log through `hostContext.logger` (never `android.util.Log` or `println`) so secrets are scrubbed and `WARN`/`ERROR` logs surface in Plugin Settings diagnostics.

### UI & Toss Design System (`:core-tds`)
- **Home layout**: `HomeScreen` uses `Column(Modifier.verticalScroll(...))`. Compose `HomeSection` with bounded layouts (`Column`, `Row`, `TdsCard`, `TdsSectionHeader`). Never place an unbounded vertical `LazyColumn` or `Modifier.fillMaxHeight()` inside `HomeSection`.
- **Full-screen routes**: Wrap every screen inside `FullScreenContent` with `TdsPluginScaffold(title = ..., onBackClick = ..., applySystemBarPadding = uiContext.applySystemBarPadding)` so the top-bar Back button and Android system Back gesture stay unified across your internal stack.
- **TDS consistency**:
  - Use `TdsTheme.colors`, `TdsTheme.typography`, `TdsTheme.shapes`, and `TdsTheme.spacing`.
  - Apply `.tabular()` on `TextStyle` for live clocks, countdowns, and numeric metrics.
  - Keep interactive touch targets `>= 48dp` for countertop touch ergonomics.
  - Use `TdsIcon(painter = ...)` or `TdsIcon(imageVector = ...)` for plugin-specific icons rather than modifying `TdsIconAsset` in `:core-tds`.
  - Add `@TossFrontScreenPreview` / `@TdsComponentPreview` previews backed by `FakePluginHostContext`.

### Fault Isolation & R8
- Uncaught exceptions in `pluginScope`, synchronous throws in `initialize`/`onStart`, or 2 consecutive uncompleted startups automatically quarantine the plugin into `Faulted` state so the launcher never boot-loops. Handle expected network/parse failures gracefully and log via `hostContext.logger.w(...)`.
- Keep `@Serializable` models inside `com.jwwhangbo.tossfront_custom_launcher.plugins.<id>` so `:plugin-api`'s `consumer-rules.pro` preserves their serializers under R8.

---

## 4. Authoring & Verification Checklist

1. Create `/plugins/<id>/build.gradle.kts`, `src/main/res/values/strings.xml`, and `PluginEntrypoint.kt`.
2. Write JVM unit tests under `/plugins/<id>/src/test/...` using `FakePluginHostContext` (verify descriptor, `settingsSchema()`, `isHomeInteractive` polling behavior, and `onStop()`/`onResetData()`).
3. Verify every check passes before finishing:
   - `./gradlew :plugins:<id>:testDebugUnitTest` — plugin unit tests pass.
   - `./gradlew assembleDebug` (run twice) — plugin is auto-registered in `GeneratedPluginRegistry.kt` and Gradle Configuration Cache is reused on the second run.
   - `./gradlew assembleRelease` — `lintVitalRelease` and R8 shrinking/optimization succeed cleanly.
