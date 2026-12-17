# Home Assistant UI Wiring Reference

> **Purpose**: Checklist of all public backend streams and functions exposed by `AppContainer` (`(application as TossFrontLauncherApp).appContainer`) that need to be wired into the upcoming Jetpack Compose UI.  
> **Source Interfaces**:
> - [HaConnectionManager.kt](../../app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ha/api/HaConnectionManager.kt)
> - [HaEntityRegistryRepository.kt](../../app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ha/api/HaEntityRegistryRepository.kt)
> - [HaLightController.kt](../../app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ha/api/HaLightController.kt)

---

## 1. App Startup & Connection Status

Entry point: `val container = (context.applicationContext as TossFrontLauncherApp).appContainer`

| Status | Member (`AppContainer.haConnectionManager`) | Signature | Where to Wire |
| :---: | :--- | :--- | :--- |
| [x] | `initialize()` | `fun initialize()` | Already wired in `TossFrontLauncherApp.onCreate()` to auto-reconnect any saved session at process startup. |
| [x] | `connectionState` | `StateFlow<ConnectionState>` | Global status banner / Settings header (`Disconnected`, `Connecting`, `Authenticating`, `Connected`, `Reconnecting`, `AuthFailed`). Prompt re-login on `AuthFailed`. |
| [x] | `activeServer` | `StateFlow<SavedServer?>` | Settings header & entry guard (check whether a Server is already configured before deciding to auto-start discovery). |

---

## 2. Settings — Server Discovery & OAuth2 Sign-In

Interface: `AppContainer.haConnectionManager` (`HaConnectionManager`)

| Status | Member | Signature | Where to Wire / Notes |
| :---: | :--- | :--- | :--- |
| [x] | `discoveryState` | `StateFlow<DiscoveryState>` | Settings server-discovery list (`Idle`, `Scanning(servers)`, `Completed(servers)`, `Failed(reason)`). |
| [x] | `startDiscovery(timeoutSeconds)` | `fun startDiscovery(timeoutSeconds: Int = 10)` | Call on Settings entry **only when** `activeServer.value == null` / disconnected, and on manual "Scan Again" button tap. |
| [x] | `stopDiscovery()` | `fun stopDiscovery()` | Call when leaving the discovery screen or starting sign-in early. |
| [x] | `startOAuthSignIn(...)` | `suspend fun startOAuthSignIn(serverUrl: String, mdnsUuid: String? = null, initialName: String? = null): Result<OAuthPrompt>` | Triggered when user taps a discovered server or submits a manual LAN URL. Open `OAuthPrompt.authorizeUrl` in Custom Tabs / WebView. Handle `HaAuthException.InvalidUrl` / `NonLocalUrl`. |
| [x] | `awaitOAuthCompletion()` | `suspend fun awaitOAuthCompletion(): Result<SavedServer>` | Launch right after `startOAuthSignIn` succeeds to receive the loopback `127.0.0.1` callback result and transition to connected state. Handle `CallbackTimeout`, `StateMismatch`, `AuthorizationDenied`, `TokenExchangeFailed`, `NetworkError`. |
| [x] | `completeOAuthFromCallbackUri(uri)` | `suspend fun completeOAuthFromCallbackUri(callbackUri: String): Result<SavedServer>` | *(Optional WebView path)* Pass intercepted redirect URL directly if using an in-app WebView; safe alongside loopback due to single-use guard. |
| [x] | `cancelOAuthSignIn()` | `fun cancelOAuthSignIn()` | Call if the user dismisses/cancels the OAuth browser or WebView before completion. |

---

## 3. Settings — Server Profiles & Sign-Out

Interface: `AppContainer.haConnectionManager` (`HaConnectionManager`)

| Status | Member | Signature | Where to Wire / Notes |
| :---: | :--- | :--- | :--- |
| [x] | `savedServerProfiles` | `StateFlow<List<SavedServerProfileSummary>>` | Settings "Saved Servers" list showing `lastKnownName`, `lastKnownUrl`, `pinnedCount`, `savedEntityMetadataCount`, and `isActiveServer`. |
| [x] | `signOut()` | `suspend fun signOut()` | Settings "Disconnect / Sign Out" action (revokes token, keeps saved profiles & local `{ name, area }`). |
| [x] | `purgeServerProfile(serverId)` | `suspend fun purgeServerProfile(serverId: String)` | Per-profile "Delete Profile" button in Settings (signs out first if active, then removes profile). |
| [x] | `clearAllData()` | `suspend fun clearAllData()` | Settings "Reset All Home Assistant Data" destructive action (with confirmation dialog). |

---

## 4. Entity Discovery & Filter Settings (Whitelist / Blacklist)

Interface: `AppContainer.haEntityRegistryRepository` (`HaEntityRegistryRepository`)

| Status | Member | Signature | Where to Wire / Notes |
| :---: | :--- | :--- | :--- |
| [x] | `fetchDiscoveredEntities()` | `suspend fun fetchDiscoveredEntities(): Result<List<HaDiscoveredEntity>>` | Call on Entity Discovery screen open and pull-to-refresh. Render `isSupported == false` entities as greyed-out buttons displaying `serverName` and `serverArea`. |
| [x] | `getDiscoveryFilterLists()` | `suspend fun getDiscoveryFilterLists(): HaDiscoveryFilterLists` | One-shot load of both `{ whitelist, blacklist }` together (e.g., initializing a filter editor dialog). |
| [x] | `observeDiscoveryFilterLists()` | `Flow<HaDiscoveryFilterLists>` | Reactive observation of `{ whitelist, blacklist }` on the Discovery Filter settings screen. |
| [x] | `setDiscoveryBlacklist(patterns)` | `suspend fun setDiscoveryBlacklist(patterns: List<String>): Result<Unit>` | Save edited blacklist (wildcards `*`, `?`, bare domain, or `/regex/`). Surface `HaInvalidFilterPatternException` inline on malformed regex. |
| [x] | `setDiscoveryWhitelist(patterns)` | `suspend fun setDiscoveryWhitelist(patterns: List<String>): Result<Unit>` | Save edited priority whitelist (overrides blacklist). Surface `HaInvalidFilterPatternException` inline on malformed regex. |

---

## 5. Home Screen — Pinned Entities & Local `{ name, area }` Editing

Interface: `AppContainer.haEntityRegistryRepository` (`HaEntityRegistryRepository`)

| Status | Member | Signature | Where to Wire / Notes |
| :---: | :--- | :--- | :--- |
| [x] | `observePinnedEntities()` | `Flow<List<HaPinnedEntitySummary>>` | Cross-domain Home screen list (preserves user pin order; includes greyed-out unsupported domains). |
| [x] | `observePinnedEntityIds()` | `Flow<List<String>>` | Checkbox / pin-toggle state on Entity Discovery screen and drag-to-reorder persistence. |
| [x] | `observeKnownAreas()` | `Flow<List<String>>` | Area filter tabs/chips and autocomplete suggestions when editing an entity's local `area`. |
| [x] | `pinEntity(entityId)` | `suspend fun pinEntity(entityId: String)` | Pin toggle ON in Entity Discovery (automatically imports `{ name, area }` on first pin). |
| [x] | `unpinEntity(entityId)` | `suspend fun unpinEntity(entityId: String)` | Pin toggle OFF (retains local `{ name, area }` in case the user re-pins). |
| [x] | `setPinnedEntityIds(entityIds)` | `suspend fun setPinnedEntityIds(entityIds: List<String>)` | Batch save / drag-to-reorder Home screen tiles in user-chosen order. |
| [x] | `updateEntityMetadata(entityId, name, area)` | `suspend fun updateEntityMetadata(entityId: String, name: String, area: String?)` | Entity edit sheet for customizing local display `name` and `area` (e.g., Korean labels). |
| [x] | `reimportEntityMetadataFromServer(entityId)` | `suspend fun reimportEntityMetadataFromServer(entityId: String): Result<EntityDisplayMetadata>` | "Reset to Server Default" button in the entity edit sheet (triggers on-demand WebSocket registry refetch). |

---

## 6. Home Screen & Detail Sheet — Light Observation & Control

Interface: `AppContainer.haLightController` (`HaLightController`)

| Status | Member | Signature | Where to Wire / Notes |
| :---: | :--- | :--- | :--- |
| [x] | `observePinnedLights()` | `Flow<List<Light>>` | Home screen pinned light tiles (ordered by `pinnedEntityIds`; offline/missing lights appear with `powerState == UNAVAILABLE`). |
| [x] | `observeLight(entityId)` | `Flow<Light?>` | Light detail bottom sheet / control panel (check `supportsBrightness`, `supportsColorTemp`, `supportsColor`, `minColorTempKelvin..maxColorTempKelvin`, `activeColorMode`). |
| [x] | `turnOn(entityId)` | `suspend fun turnOn(entityId: String): Result<Unit>` | Explicit ON control. |
| [x] | `turnOff(entityId)` | `suspend fun turnOff(entityId: String): Result<Unit>` | Explicit OFF control. |
| [x] | `toggle(entityId)` | `suspend fun toggle(entityId: String): Result<Unit>` | Single-tap Home screen light tile toggle. |
| [x] | `setBrightness(entityId, percent)` | `suspend fun setBrightness(entityId: String, percent: Int): Result<Unit>` | Brightness slider (`0..100`; `0` automatically dispatches `light.turn_off`). Gate visibility on `light.supportsBrightness`. |
| [x] | `setColorTemperature(entityId, kelvin, brightnessPercent)` | `suspend fun setColorTemperature(entityId: String, kelvin: Int, brightnessPercent: Int? = null): Result<Unit>` | White color-temperature slider (`minColorTempKelvin..maxColorTempKelvin`). Gate visibility on `light.supportsColorTemp`. |
| [x] | `setHsColor(entityId, hue, saturation, brightnessPercent)` | `suspend fun setHsColor(entityId: String, hue: Float, saturation: Float, brightnessPercent: Int? = null): Result<Unit>` | Hue/Saturation color wheel (`hue: 0..360`, `saturation: 0..100`). Gate visibility on `light.supportsColor`. |
| [x] | `setRgbColor(entityId, red, green, blue, brightnessPercent)` | `suspend fun setRgbColor(entityId: String, red: Int, green: Int, blue: Int, brightnessPercent: Int? = null): Result<Unit>` | RGB color picker / preset swatches (`0..255`). Gate visibility on `light.supportsColor`. |

### Common Command Error Handling (`HaControlException`)
All `HaLightController` commands return `Result<Unit>` and fail with typed `HaControlException`:
- `Disconnected` — show offline / reconnecting feedback.
- `EntityNotFound` / `EntityUnavailable` — disable control or show unavailable toast.
- `UnsupportedCapability` — UI should hide/disable unsupported controls using `Light.supports*` flags.
- `CommandTimeout` (10s) / `ServerRejected(code, remoteMessage)` — show transient failure feedback (UI state stays synced strictly to Home Assistant's `state_changed` events).
