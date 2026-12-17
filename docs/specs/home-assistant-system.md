# Home Assistant System Specification (Backend / Headless Layer)

> **Status**: In Implementation  
> **Scope**: Headless Home Assistant integration (no Compose UI in this phase) strictly for **local home Wi-Fi**, covering bounded LAN auto-discovery, authentication, live entity discovery with editable wildcard/regex whitelist & blacklist filters, pin-triggered local display metadata, multi-server profiles, light control, and read-only weather observation & on-demand forecasts.  
> **Domain Vocabulary**: [GLOSSARY.md](../../GLOSSARY.md)  
> **Design Document**: [docs/design/home-assistant-system.md](../design/home-assistant-system.md)  
> **Architecture Decision Records**:
> - [0001-local-lan-only-and-same-origin-oauth.md](../adr/0001-local-lan-only-and-same-origin-oauth.md)
> - [0002-websocket-single-transport.md](../adr/0002-websocket-single-transport.md)

---

## 1. Baseline Environment & Constraints

- **Target Hardware**: Toss Front 1st Gen (`7"` stationary countertop device on home Wi-Fi, portrait `800×1280`).
- **Network Scope**: **Local home Wi-Fi only**. Remote/public internet URLs, Nabu Casa cloud relays, public GitHub-hosted `client_id` OAuth pages (deferred to pre-v1.0), and dual internal/external roaming logic are out of scope.
- **Android / Build Baseline**:
  - Single module `:app` (`com.jwwhangbo.tossfront_custom_launcher`)
  - `minSdk = 33` (Android 13), `compileSdk = 37`, `targetSdk = 37`
  - Kotlin `2.2.10`, AGP `9.5.3`

---

## 2. Technology & Storage Stack

- **HTTP + WebSocket**: OkHttp `4.12.x` (`com.squareup.okhttp3:okhttp`), tested with `com.squareup.okhttp3:mockwebserver`.
- **JSON Serialization**: `kotlinx-serialization-json` (with Kotlin `plugin.serialization` and explicit generated `.serializer()` descriptors for R8 compatibility).
- **Local Persistence & Secret Storage**:
  - **Typed JSON DataStore** (`androidx.datastore:datastore`, flat file `files/datastore/ha_system_store.json`, no SQLite) storing active **Server** session metadata (`serverId`, `mdnsUuid`, `baseUrl`, `locationName`, `version`, `clientId`) and per-**Server** profiles (`pinnedEntityIds`, pin-imported `{ name, area }` display metadata, and per-server discovery `whitelist` / `blacklist` pattern lists).
  - **Android Keystore (`AES/GCM/NoPadding`)** encrypting OAuth2 access and refresh tokens before storing ciphertext + IV in `ha_system_store.json` (excluded from Android cloud backup and device transfer).
- **Dependency Wiring**: Plain Kotlin constructor injection via `AppContainer` attached to `TossFrontLauncherApp` (no DI framework).
- **Android Manifest & Network Security**:
  - Permissions: `INTERNET`, `ACCESS_NETWORK_STATE`.
  - `res/xml/network_security_config.xml`: Explicitly permits cleartext HTTP (`http://`) for local LAN communication.

---

## 3. Functional & Protocol Specification

### 3.1 Bounded mDNS Auto-Discovery & Private-LAN Server Policy
- **Service Type**: `_home-assistant._tcp.` via Android `NsdManager` (serialized single-flight `resolveService` queue).
- **Single Reusable Bounded Discovery API**:
  - Exposes `startDiscovery(timeoutSeconds: Int = 10)` and `stopDiscovery()` alongside `discoveryState: StateFlow<DiscoveryState>` (`Idle`, `Scanning(servers)`, `Completed(servers)`, `Failed(reason)`).
  - Runs `NsdManager` discovery for `timeoutSeconds` (default `10` seconds) and automatically unregisters the listener upon timeout or cancellation.
  - **UI Responsibility Separation**: Connection status and configured **Server** details are exposed separately via `connectionState: StateFlow<ConnectionState>`, `activeServer: StateFlow<SavedServer?>`, and `savedServerProfiles: StateFlow<List<SavedServerProfileSummary>>`.
- **URL Resolution & Deduplication**:
  - Deduplicate **Discovered Servers** by TXT `uuid` (falling back to `"url:<baseUrl>"` when `uuid` is absent, and migrating `"url:<baseUrl>"` profiles in place when mDNS later resolves a `uuid`); parse `location_name` and `version`.
  - **Ignore** `external_url` and deprecated `base_url` TXT fields. Build the canonical URL from the resolved LAN **IPv4 address and port** (`http://<ipv4>:<port>`), falling back to `internal_url` only if it is a valid private-LAN IPv4 URL.
- **Manual Private-LAN URL Entry**:
  - Accepts `http://` or `https://` strictly on private/local LAN hosts (`10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`, loopback `127.0.0.0/8`, link-local `169.254.0.0/16`, IPv6 loopback/ULA/link-local, single-label local hostnames, or `.local`); rejects public internet hostnames with `HaAuthException.NonLocalUrl`.
- **DHCP IP Drift Auto-Heal**:
  - If WebSocket connection to a saved Server with a known `mdnsUuid` fails at TCP connect, triggers a bounded (≤10s) mDNS lookup for that `uuid` and automatically updates the saved LAN URL if the **Server** moved to a new DHCP IPv4 address.

### 3.2 Authentication (Loopback Same-Origin OAuth2)
- Spins up an ephemeral loopback HTTP callback listener bound strictly to `127.0.0.1` (`http://127.0.0.1:<port>` as `client_id` and `http://127.0.0.1:<port>/auth/callback` as `redirect_uri`), satisfying Home Assistant IndieAuth's same-origin rule completely offline without opening any Wi-Fi LAN port.
- Auto-closes the ephemeral callback socket after **5 minutes** or upon completion/cancellation.
- Exposes both `awaitOAuthCompletion()` and `completeOAuthFromCallbackUri(callbackUri)` coordinated by an atomic single-consumption guard on `state`.
- Validates CSRF `state`, exchanges `code` via `POST /auth/token` (`grant_type=authorization_code`), silently refreshes expired access tokens (`grant_type=refresh_token` using persisted `clientId`), and revokes tokens (`action=revoke`) on `signOut()`.

### 3.3 Persistent WebSocket Session & Recovery
- Single persistent WebSocket connection to `ws(s)://<server>/api/websocket`.
- **Auto-Reconnect**: Exponential backoff (`1s → 2s → 4s → … → 30s` max with `±20%` jitter) plus immediate retry when Android `ConnectivityManager` reports `NetworkCapabilities.TRANSPORT_WIFI` regained.
- **Pre-Auth Token Refresh**: Refreshes expired OAuth access tokens via HTTP `/auth/token` before sending the WebSocket `auth` frame. Transitions to terminal `AuthFailed` state (stopping retries) when HA rejects credentials (`400`/`401` invalid grant or `auth_invalid` after refresh) or when Keystore decryption throws `GeneralSecurityException` (clearing credentials while preserving server profiles).
- **Lightweight 3-Step `auth_ok` Startup**:
  - On `auth_ok`, runs only `get_config`, `get_states`, and `subscribe_events("state_changed")` — zero startup registry queries and zero `{ name, area }` disk writes on connect.
  - Full registry queries (`get_states` + `config/area_registry/list` + `config/device_registry/list` + `config/entity_registry/list`) run strictly on demand during live entity discovery, uncached entity pinning, or manual metadata revert.
- Exposes `StateFlow<ConnectionState>` (`Disconnected`, `Connecting`, `Authenticating`, `Connected`, `Reconnecting`, `AuthFailed`).

### 3.4 Live Entity Discovery, Editable Whitelist/Blacklist Filters, Pin-Triggered Metadata & Profiles
- **Live On-Demand Discovery (`fetchDiscoveredEntities()`)**:
  - Queries live states and Area/Device/Entity registries over WebSocket without writing unpinned entities to DataStore.
  - Marks `SUPPORTED_DOMAINS` (`{"light", "weather"}`) with `isSupported = true` and other discovered domains with `isSupported = false` (for greyed-out UI buttons displaying their name and area).
  - Sorts by `serverArea` ascending (`null`/blank last), then `serverName` ascending, then `entityId` ascending.
- **Visibility & Editable Priority Whitelist / Blacklist Filtering**:
  1. **Registry Exclusions (Always Applied First)**: Excludes entities with `disabled_by != null`, `hidden_by != null`, or `entity_category` in `{"config", "diagnostic"}`.
  2. **Priority Whitelist Overrides Blacklist**:
     - If `entityId` matches any rule in the active Server's `whitelist` → **included** (superseding the blacklist).
     - Otherwise, if `entityId` matches any rule in the active Server's `blacklist` → **excluded**.
     - Otherwise → **included**.
  3. **Wildcard & Regex Pattern Syntax** (case-insensitive against full `entityId`):
     - **Regex**: Patterns wrapped in `/.../` (e.g., `/^sensor\.(temp|humidity)_living$/`) are compiled as regular expressions (`RegexOption.IGNORE_CASE`, evaluated via `containsMatchIn`); empty `//` or invalid regex syntax fails fast with `HaInvalidFilterPatternException`.
     - **Wildcard**: All other patterns use full-string glob wildcards (`*` = zero or more characters, `?` = single character); a bare domain token containing no `.`, `*`, or `?` (e.g., `"sensor"`) matches `"sensor.*"`.
  4. **Default Seeding & Public Viewing / Editing API**:
     - Per-server profiles seed `whitelist = emptyList()` and `blacklist = HaDomainPolicy.DEFAULT_BLACKLIST` (the 21 passive/virtual domain patterns: `sensor.*`, `binary_sensor.*`, `sun.*`, `person.*`, `zone.*`, `tts.*`, `stt.*`, `wake_word.*`, `conversation.*`, `ai_task.*`, `todo.*`, `calendar.*`, `persistent_notification.*`, `automation.*`, `script.*`, `update.*`, `event.*`, `image.*`, `camera.*`, `device_tracker.*`, `tag.*` — `weather.*` is excluded from the default blacklist so weather entities are discoverable by default). Existing saved profiles that already persisted `"weather.*"` in `discoveryBlacklist` are not silently overwritten; callers may update them via `setDiscoveryBlacklist` or override via `setDiscoveryWhitelist`.
     - Viewing (returns both lists together): `getDiscoveryFilterLists(): HaDiscoveryFilterLists` and `observeDiscoveryFilterLists(): Flow<HaDiscoveryFilterLists>` (`HaDiscoveryFilterLists(whitelist, blacklist)`).
     - Separate editing functions per list: `setDiscoveryWhitelist(patterns: List<String>): Result<Unit>` and `setDiscoveryBlacklist(patterns: List<String>): Result<Unit>` (trimming/dropping blank strings, validating all patterns atomically before persisting to the active Server profile).
- **Pin-Triggered `{ name, area }` Storage & Unpin Retention**:
  - Initial **Area** resolution: `entityRegistry.area_id ?: deviceRegistry[entityRegistry.device_id]?.area_id` → `areaRegistry[areaId]?.name`.
  - `{ name, area }` is imported into the Server profile's `entityMetadata` strictly when an entity is pinned (`pinEntity` / `setPinnedEntityIds`) and does not yet exist in `entityMetadata`.
  - Unpinning (`unpinEntity` / removing from `setPinnedEntityIds`) removes the ID from `pinnedEntityIds` while **retaining** `entityMetadata` so re-pinning preserves local custom edits.
  - Exposes `updateEntityMetadata(entityId, name, area)`, `reimportEntityMetadataFromServer(entityId)` (on-demand WebSocket refetch overwriting `entityMetadata[entityId]` with live Server defaults), `observePinnedEntities()`, `observePinnedEntityIds()`, and `observeKnownAreas()`.
- **Multi-Server Profile Retention & Purge**:
  - Server profiles (`pinnedEntityIds`, `entityMetadata`, `discoveryWhitelist`, `discoveryBlacklist`) are retained per `serverId` across sign-outs and server switches, with explicit cleanup via `purgeServerProfile(serverId)` (which signs out first if active) and `clearAllData()`.

### 3.5 Light Domain Model & Control API
- **Domain Model (`Light`)**:
  - `entityId: String`, `name: String`, `area: String?`
  - `powerState: LightPowerState` (`ON`, `OFF`, `UNAVAILABLE` — maps HA `unavailable`, `unknown`, and missing offline pinned entities)
  - `supportsBrightness: Boolean`, `brightnessPercent: Int?` (`0..100`, rounded so `1/255` displays as `1%`)
  - `supportsColorTemp: Boolean`, `colorTempKelvin: Int?`, `minColorTempKelvin: Int?`, `maxColorTempKelvin: Int?` (with `1_000_000 / mireds` legacy fallback)
  - `supportsColor: Boolean` (`supported_color_modes` intersects `{"hs", "rgb", "rgbw", "rgbww", "xy"}`), `hsColor: HsColor?` (`hue: 0f..360f`, `saturation: 0f..100f`), `rgbColor: RgbColor?` (`0..255` per channel)
  - `activeColorMode: LightColorMode` (`ON_OFF`, `BRIGHTNESS`, `COLOR_TEMP`, `COLOR`, `UNKNOWN`)
- **Observation & Control Commands**:
  - `observePinnedLights(): Flow<List<Light>>` (in user pin order) and `observeLight(entityId: String): Flow<Light?>`.
  - `turnOn(entityId)`, `turnOff(entityId)`, `toggle(entityId)`
  - `setBrightness(entityId, percent)` — `0` dispatches `light.turn_off`; `1..100` clamps and maps to `1..255` via `light.turn_on`.
  - `setColorTemperature(entityId, kelvin, brightnessPercent = null)` — clamps `kelvin` to `minColorTempKelvin..maxColorTempKelvin` when advertised.
  - `setHsColor(entityId, hue, saturation, brightnessPercent = null)` — clamps `hue` (`0f..360f`) and `saturation` (`0f..100f`).
  - `setRgbColor(entityId, red, green, blue, brightnessPercent = null)` — clamps RGB channels (`0..255`).
- **Validation, Consistency & Error Contract**:
  - Fails fast locally with typed `HaControlException` (`Disconnected`, `EntityNotFound`, `EntityUnavailable`, `UnsupportedCapability`) before transmitting invalid requests.
  - Sends mutually exclusive color attributes per `light.turn_on` call.
  - Enforces a **10-second timeout** (`HaControlException.CommandTimeout`) per WebSocket `call_service` request and maps HA `success: false` replies to `HaControlException.ServerRejected(code, remoteMessage)`.
  - Treats HA's `state_changed` WebSocket stream as the sole source of truth for reactive state.

### 3.6 Weather Domain Model, Read-Only Observation & Periodic / On-Demand Forecasts
- **Read-Only Contract (`HaWeatherRepository`)**:
  - `weather.*` entities have no state-mutating control actions; the public interface exposes observation and periodic/on-demand forecast retrieval only.
  - Reuses the active Server profile's `pinnedEntityIds` and pin-triggered local `{ name, area }` display metadata (`entityMetadata`), preserving user pin order and offline placeholders.
- **Domain Model (`Weather`)**:
  - `entityId: String`, `name: String`, `area: String?`
  - `condition: WeatherCondition` (`CLEAR_NIGHT`, `CLOUDY`, `EXCEPTIONAL`, `FOG`, `HAIL`, `LIGHTNING`, `LIGHTNING_RAINY`, `PARTLY_CLOUDY`, `POURING`, `RAINY`, `SNOWY`, `SNOWY_RAINY`, `SUNNY`, `WINDY`, `WINDY_VARIANT`, `UNAVAILABLE`, `UNKNOWN`) + `rawCondition: String?`
  - `isAvailable: Boolean` (`false` when HA state is `unavailable`, `unknown`, or missing/offline)
  - Current measurements (all nullable; populated when provided by the HA integration): `temperature: Double?`, `temperatureUnit: String?`, `apparentTemperature: Double?`, `dewPoint: Double?`, `humidity: Double?`, `pressure: Double?`, `pressureUnit: String?`, `windSpeed: Double?`, `windSpeedUnit: String?`, `windBearing: Double?`, `windGustSpeed: Double?`, `cloudCoverage: Double?`, `uvIndex: Double?`, `visibility: Double?`, `visibilityUnit: String?`, `precipitationUnit: String?`, `ozone: Double?`
  - `supportedForecastTypes: Set<WeatherForecastType>` derived from HA's `supported_features` bitmask (`1` → `DAILY`, `2` → `HOURLY`, `4` → `TWICE_DAILY`).
  - `forecasts: Map<WeatherForecastType, WeatherForecast>` — in-memory forecast cache populated by the 10-minute periodic refresh and on-demand calls (empty until first fetch; never persisted to DataStore).
- **Forecast Model (`WeatherForecast` & `WeatherForecastEntry`)**:
  - `WeatherForecast(entries: List<WeatherForecastEntry>, fetchedAtEpochMs: Long)`
  - `WeatherForecastEntry`: `datetime: String` (ISO-8601 timestamp), `condition: WeatherCondition`, `rawCondition: String?`, `temperature: Double?`, `tempLow: Double?`, `apparentTemperature: Double?`, `precipitation: Double?`, `precipitationProbability: Double?`, `humidity: Double?`, `pressure: Double?`, `windSpeed: Double?`, `windBearing: Double?`, `windGustSpeed: Double?`, `cloudCoverage: Double?`, `uvIndex: Double?`, `isDaytime: Boolean?` (populated for `TWICE_DAILY` entries).
- **Observation, 10-Minute Periodic Refresh & On-Demand API**:
  - `observePinnedWeather(): Flow<List<Weather>>` (in user `pinnedEntityIds` order, combining live `state_changed` conditions, persisted `{ name, area }`, and in-memory `forecasts`; projects missing/offline pinned `weather.*` entities as `WeatherCondition.UNAVAILABLE`).
  - `observeWeather(entityId: String): Flow<Weather?>` (single `weather.*` entity stream using persisted `{ name, area }` if present or live `friendly_name`, plus cached `forecasts`).
  - **10-Minute Periodic Refresh**: While `connectionState` is `ConnectionState.Connected` and at least one `weather.*` entity is pinned, `HaWeatherRepository` automatically refreshes forecasts for all pinned available `weather.*` entities (across their `supportedForecastTypes`) upon connect/pin and every **10 minutes** (`600_000 ms`, injectable for unit tests). Runs asynchronously outside the 3-step `auth_ok` handshake so it never delays `Connected`; per-entity failures are logged and retain the last cached forecast rather than clearing it. Clears the in-memory cache on sign-out / server switch.
  - **On-Demand Refresh**:
    - `suspend fun getForecast(entityId: String, type: WeatherForecastType): Result<WeatherForecast>` — fetches `weather.get_forecasts` (`service_data = { "entity_id": entityId, "type": type.wireValue }`, **`return_response = true`**), parses `result.response[entityId].forecast`, updates the in-memory cache, and returns the fresh `WeatherForecast`.
    - `suspend fun refreshWeather(entityId: String): Result<Weather>` — refreshes all `supportedForecastTypes` for `entityId` on demand and returns the updated `Weather` snapshot.
    - `suspend fun refreshPinnedWeather(): Result<Unit>` — refreshes all pinned available `weather.*` entities on demand.
- **Validation & Error Contract**:
  - On-demand calls fail fast locally with typed `HaControlException` (`Disconnected`, `EntityNotFound`, `EntityUnavailable`, `UnsupportedCapability` when `type !in supportedForecastTypes`) before sending WebSocket traffic.
  - Enforces the **10-second timeout** (`HaControlException.CommandTimeout`) and maps HA `success: false` replies to `HaControlException.ServerRejected(code, remoteMessage)`.
  - Deduplicates concurrent refreshes for the same `(entityId, type)` so an on-demand call overlapping the 10-minute tick does not issue duplicate WebSocket requests.
  - Treats HA's `get_states` + `state_changed` WebSocket stream as the sole source of truth for current weather conditions.

### 3.7 Verification & Diagnostic Logging
- **Automated JVM Tests**: `MockWebServer` + coroutines test suite covering private-LAN URL validation, bounded mDNS discovery, OAuth2 loopback callback/exchange/refresh/revoke, encrypted DataStore persistence & Keystore failure recovery, lightweight WebSocket handshake + DHCP auto-heal + Wi-Fi recovery, live discovery wildcard/regex whitelist & blacklist filtering, pin-triggered `{ name, area }` import/retention/revert, all `Light` commands/clamping/error paths, and `Weather` state mapping, capability bitmask decoding, and on-demand `weather.get_forecasts` (`return_response: true`) parsing/validation/error paths.
- **Structured Debug Diagnostics (`AppLogger`)**: Shared logger in `core/log/` gated on `ApplicationInfo.FLAG_DEBUGGABLE` (tag prefix `TossFront`, silent in release, `NoOpAppLogger` in unit tests) with `LogRedactor` scrubbing `access_token`, `refresh_token`, `code`, and Bearer tokens.
