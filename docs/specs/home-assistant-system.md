# Home Assistant System Specification (Backend / Headless Layer)

> **Status**: Approved — Ready for Implementation  
> **Scope**: Headless Home Assistant integration (no Compose UI in this phase) strictly for **local home Wi-Fi**, covering bounded LAN auto-discovery, authentication, entity listing with local display metadata, pinned entities, and light control.  
> **Domain Vocabulary**: [GLOSSARY.md](../../GLOSSARY.md)  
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
- **JSON Serialization**: `kotlinx-serialization-json` (with Kotlin `plugin.serialization`).
- **Local Persistence & Secret Storage**:
  - **Jetpack Preferences DataStore** (`androidx.datastore:datastore-preferences`, binary `.preferences_pb` flat file, no SQLite) for active **Server** metadata (`uuid`, local base URL, `locationName`, `version`) and per-**Server** (`uuid`) local entity display metadata (`name`, `area`) and ordered **Pinned Entity** IDs.
  - **Android Keystore (`AES/GCM/NoPadding`)** encrypting OAuth2 access and refresh tokens before storing ciphertext + IV in Preferences DataStore.
- **Dependency Wiring**: Plain Kotlin constructor injection via an `AppContainer` attached to `Application` (no DI framework).
- **Android Manifest & Network Security**:
  - Permissions: `INTERNET`, `ACCESS_NETWORK_STATE`.
  - `res/xml/network_security_config.xml`: Explicitly permits cleartext HTTP (`http://`) for local LAN communication.

---

## 3. Functional & Protocol Specification

### 3.1 Bounded mDNS Auto-Discovery & Private-LAN Server Policy
- **Service Type**: `_home-assistant._tcp.` via Android `NsdManager`.
- **Single Reusable Bounded Discovery API**:
  - Exposes `startDiscovery(timeoutSeconds: Int = 10)` (plus `stopDiscovery()`) alongside `discoveryState: StateFlow<DiscoveryState>` (`Idle`, `Scanning(servers)`, `Completed(servers)`, `Failed(reason)`).
  - Runs `NsdManager` discovery for `timeoutSeconds` (default `10` seconds) and automatically calls `NsdManager.stopServiceDiscovery` upon timeout or cancellation.
  - **UI Responsibility Separation**: The backend does **not** bake UI navigation rules (such as "Settings entry") into the discovery service. Instead, connection status and configured **Server** details (`uuid`, `baseUrl`, `locationName`, `version`) are exposed separately via `connectionState: StateFlow<ConnectionState>` / `configuredServer: StateFlow<SavedServer?>`; the future Settings UI checks that state on entry and invokes `startDiscovery(timeoutSeconds = 10)` only when unconfigured or when the user explicitly triggers a manual scan.
- **URL Resolution & Deduplication**:
  - Deduplicate **Discovered Servers** by TXT `uuid` (32-char hex identifier); parse `location_name` and `version`.
  - **Ignore** `external_url` and deprecated `base_url` TXT fields. Build the canonical URL from the resolved LAN **IPv4 address and port** (`http://<ipv4>:<port>`), falling back to `internal_url` only if it is a valid private-LAN URL.
- **Manual Private-LAN URL Entry**:
  - Accepts `http://` (or standard-trusted `https://`) strictly on private/local LAN hosts (`10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`, loopback `127.0.0.0/8`, or `.local`); rejects public internet hostnames.
- **DHCP IP Drift Auto-Heal**:
  - Persists the connected **Server**'s `uuid` (from mDNS TXT or WebSocket `get_config`).
  - If WebSocket connection to the saved LAN IP fails, triggers a bounded (≤10s) mDNS lookup for that `uuid` and automatically updates the saved LAN URL if the **Server** moved to a new DHCP IP.

### 3.2 Authentication (Loopback Same-Origin OAuth2)
- Spins up an ephemeral loopback HTTP callback listener bound strictly to `127.0.0.1` (`http://127.0.0.1:<ephemeral-port>` as `client_id` and `http://127.0.0.1:<ephemeral-port>/auth/callback` as `redirect_uri`), satisfying Home Assistant IndieAuth's same-origin rule completely offline without opening any Wi-Fi LAN port.
- Auto-closes the ephemeral callback socket after **5 minutes** or upon completion/cancellation.
- Also exposes `completeOAuthFromCallbackUri(callbackUri)` so an embedded `WebView` can optionally pass the intercepted redirect URI directly without waiting on loopback round-trip.
- Validates CSRF `state`, exchanges `code` via `POST /auth/token` (`grant_type=authorization_code`), silently refreshes expired access tokens (`grant_type=refresh_token`), and revokes tokens (`action=revoke`) on sign-out.

### 3.3 Persistent WebSocket Session & Recovery
- Single persistent WebSocket connection to `ws(s)://<server>/api/websocket`.
- **Auto-Reconnect**: Exponential backoff (`1s → 2s → 4s → … → 30s` max with jitter) plus immediate retry when Android `ConnectivityManager` reports `NetworkCapabilities.TRANSPORT_WIFI` regained.
- **Pre-Auth Token Refresh**: Refreshes expired OAuth access tokens via HTTP `/auth/token` before sending the WebSocket `auth` frame. Transitions to terminal `AuthFailed` state (stopping retries) only when HA rejects credentials (`400`/`401` invalid grant or `auth_invalid` after refresh).
- **Full Snapshot Resync & Live Subscriptions**:
  - On every successful `auth_ok`: fetches `get_config` (to ensure `uuid` is captured even for manual URL logins), `get_states`, `config/area_registry/list`, `config/device_registry/list`, and `config/entity_registry/list`, and subscribes to `state_changed`, `area_registry_updated`, `device_registry_updated`, and `entity_registry_updated`.
- Exposes `StateFlow<ConnectionState>` (`Disconnected`, `Connecting`, `Authenticating`, `Connected`, `Reconnecting`, `AuthFailed`).

### 3.4 Entity Discovery, Local Display Metadata & Pinned Entities
- **Visibility Filtering**: Excludes entities where `disabled_by != null`, `hidden_by != null`, or `entity_category` is `"config"` or `"diagnostic"`.
- **Single-Copy Local `{ name, area }` Storage (Import Once on First Sight)**:
  - Initial **Area** resolution from Home Assistant: `entityRegistry.area_id ?: deviceRegistry[entityRegistry.device_id]?.area_id` → `areaRegistry[areaId]?.name`.
  - When an `entity_id` is discovered on a **Server** and does **not** yet exist in local storage for that **Server** (`uuid`), automatically import `{ name: String, area: String? }` into local storage (`friendly_name` falling back to `entity_id`, and resolved **Area** name).
  - Thereafter, local storage owns `{ name, area }` for display purposes only (never writing back to the **Server** and never overwritten by subsequent WebSocket reconnects).
  - Exposes `updateEntityMetadata(entityId: String, name: String, area: String?)`, `reimportEntityMetadataFromServer(entityId: String)` (optional manual reset to current **Server** values), and `observeKnownAreas(): Flow<List<String>>` (sorted union of **Area** names for future UI pickers).
- **Deterministic Ordering**: `observeLights()` sorts by persisted local `area` ascending (entities with `area == null` placed last), then persisted local `name` ascending, with `entity_id` as final tie-breaker.
- **Pinned Entities**:
  - Starts **empty (`[]`)** on initial setup for a **Server** (never auto-pins arbitrary entities).
  - Persists ordered `entity_id` list locally; exposes `observePinnedLights(): Flow<List<Light>>`, `observePinnedEntityIds(): Flow<List<String>>`, `setPinnedEntityIds(ids)`, `pinEntity(id)`, `unpinEntity(id)`.
- **Per-Server Profile Retention (`uuid`)**:
  - Both per-entity `{ name, area }` records and ordered **Pinned Entity** IDs are keyed by **Server** `uuid`.
  - Temporary entity disappearance (e.g., HA integration reload), signing out, or switching to another **Server** and switching back preserves each **Server**'s saved `{ name, area }` metadata and **Pinned Entities** (cleared only on explicit `clearServerData(serverUuid)` / `clearAllData()`).

### 3.5 Light Domain Model & Control API
- **Domain Model (`Light`)**:
  - `entityId: String`, `name: String`, `area: String?`
  - `powerState: LightPowerState` (`ON`, `OFF`, `UNAVAILABLE` — maps HA `unavailable` & `unknown`)
  - `supportsBrightness: Boolean`, `brightnessPercent: Int?` (`0..100`)
  - `supportsColorTemp: Boolean`, `colorTempKelvin: Int?`, `minColorTempKelvin: Int?`, `maxColorTempKelvin: Int?`
  - `supportsColor: Boolean` (`supported_color_modes` intersects `{"hs", "rgb", "rgbw", "rgbww", "xy"}`), `hsColor: HsColor?` (`hue: 0f..360f`, `saturation: 0f..100f`), `rgbColor: RgbColor?` (`0..255` per channel)
  - `activeColorMode: LightColorMode` (`ON_OFF`, `BRIGHTNESS`, `COLOR_TEMP`, `COLOR`, `UNKNOWN`)
- **Control Commands (`suspend`, returning `Result<Unit>`)**:
  - `turnOn(entityId: String)`
  - `turnOff(entityId: String)`
  - `toggle(entityId: String)`
  - `setBrightness(entityId: String, percent: Int)` — `0` dispatches `light.turn_off`; `1..100` clamps and maps linearly to `1..255` via `light.turn_on`.
  - `setColorTemperature(entityId: String, kelvin: Int, brightnessPercent: Int? = null)` — clamps `kelvin` to `minColorTempKelvin..maxColorTempKelvin` when advertised.
  - `setHsColor(entityId: String, hue: Float, saturation: Float, brightnessPercent: Int? = null)` — clamps `hue` (`0f..360f`) and `saturation` (`0f..100f`).
  - `setRgbColor(entityId: String, red: Int, green: Int, blue: Int, brightnessPercent: Int? = null)` — clamps RGB channels (`0..255`).
- **Validation, Consistency & Error Contract**:
  - Fails fast locally with typed `HaControlException` (`Disconnected`, `EntityNotFound`, `EntityUnavailable`, `UnsupportedCapability`) before transmitting invalid requests.
  - Sends mutually exclusive color attributes per `light.turn_on` call.
  - Enforces a **10-second timeout** (`HaControlException.CommandTimeout`) per WebSocket `call_service` request and maps HA `success: false` replies to `HaControlException.ServerRejected(code, message)`.
  - Treats HA's `state_changed` WebSocket stream as the sole source of truth for reactive state (no optimistic cache mutation inside the repository).

### 3.6 Verification & Diagnostic Logging
- **Automated JVM Tests**: `MockWebServer` test suite covering private-LAN URL validation, OAuth2 loopback callback/exchange/refresh/revoke, WebSocket auth handshake, registry joining + Area inheritance + visibility filtering, one-time `{ name, area }` import & local edits + per-Server retention across Server switches, reconnection & snapshot resync, and all `Light` commands/clamping/error paths.
- **Structured Debug Diagnostics (`HaLogger`)**: Lightweight logger abstraction backed by Android `Log` (tag `HomeAssistant`, active only in debug builds, silent in release, no-op/stdout in JVM tests, and always redacting raw tokens) that logs clear stage-by-stage success/failure diagnostics across discovery, OAuth exchange, WebSocket lifecycle, and service calls for inspection in Android Studio's Logcat / debugger terminal.
