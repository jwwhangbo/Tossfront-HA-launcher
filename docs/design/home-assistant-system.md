# Home Assistant Headless Local-LAN System

*   **Author:** whangbojw
*   **Status:** Proposed
*   **Date:** 2026-12-17

--------------------------------------------------------------------------------

## Overview

This document specifies the UI-free Home Assistant client subsystem for the Toss Front 1st Gen (`7"` `800x1280` stationary countertop Android 13 terminal) custom home launcher. It covers bounded local-network Server discovery via mDNS, offline-capable loopback OAuth2 authentication, a persistent auto-recovering WebSocket session, live on-demand Entity discovery filtered by editable per-Server whitelist/blacklist patterns (seeded with a 21-domain passive/virtual default blacklist), pin-triggered local `{ name, area }` display metadata with multi-server profile retention, validated `Light` controls (power, brightness, white color temperature, and HS/RGB chromatic color), and read-only `Weather` observation with on-demand forecasts (`daily`, `hourly`, `twice_daily`).

Domain terminology follows [GLOSSARY.md](../../GLOSSARY.md). Foundational constraints are recorded in [0001-local-lan-only-and-same-origin-oauth.md](../../docs/adr/0001-local-lan-only-and-same-origin-oauth.md) and [0002-websocket-single-transport.md](../../docs/adr/0002-websocket-single-transport.md).

## The Problem

Toss Front 1st Gen sits permanently on a countertop connected to home Wi-Fi and acts as an arm's-length household dashboard. Before building Jetpack Compose screens, the launcher needs an independent Android client layer that solves five domain problems specific to stationary local Home Assistant control:

1.  **Local-Only Discovery & DHCP Drift**: Home Assistant instances advertise `_home-assistant._tcp.` over mDNS, where deprecated TXT fields (`base_url`) can point to remote URLs and `.local` hostnames can fail standard Android DNS lookups. Home router reboots can also reassign a Server's LAN IPv4 address via DHCP while its 32-character `uuid` stays fixed.
2.  **Offline-Capable Local OAuth2**: Home Assistant uses IndieAuth OAuth2, where custom URI schemes (`tossfront://...`) force the Home Assistant Server to fetch a public internet `client_id` webpage. Before a v1.0 GitHub release—and on isolated home Wi-Fi networks without internet access—authentication must succeed locally with zero external web dependencies.
3.  **Live Entity Browsing vs. Local Pinned Display Customization**: When browsing available entities to pin, the user needs a live view of the Home Assistant Server's controllable appliances and supported read-only integrations (including unsupported domains rendered as disabled/greyed-out buttons) without clutter from hundreds of passive telemetry sensors or disk bloat from unpinned entities. Once an entity is explicitly pinned to the Home screen, users need to customize its display `name` and `area` locally (for example, in Korean) without modifying the Home Assistant Server or losing those edits across unpin/re-pin taps and server switches.
4.  **Multi-Mode Light Control**: Home Assistant `light.*` entities expose mutually exclusive white-temperature (`color_temp`) and chromatic (`hs`, `rgb`, `rgbw`, `rgbww`, `xy`) modes alongside `0..255` brightness values that must be validated, clamped, and translated cleanly for UI consumers.
5.  **Read-Only Weather Observation & Modern Forecast Retrieval**: Home Assistant `weather.*` entities have no state-mutating control actions and expose current conditions in `get_states` / `state_changed`, while forecasts were removed from state attributes in Home Assistant 2024.3 and must be fetched via the `weather.get_forecasts` service with `return_response: true`, gated by each entity's `supported_features` bitmask.

## Goals

*   Discover `_home-assistant._tcp.` **Discovered Servers** on local Wi-Fi within a reusable bounded scan window (`startDiscovery(timeoutSeconds = 10)`), resolving concrete LAN IPv4 URLs and deduplicating by `uuid`.
*   Validate manual Server URLs strictly against private/local LAN address ranges without external DNS lookups, and automatically heal DHCP IPv4 changes via mDNS `uuid` matching when reconnection fails.
*   Authenticate via Home Assistant IndieAuth OAuth2 using an ephemeral `127.0.0.1` loopback HTTP callback listener (plus `completeOAuthFromCallbackUri` guarded by single-use state verification), persisting encrypted tokens via Android Keystore `AES/GCM/NoPadding`, silently refreshing expired access tokens, and revoking refresh tokens on sign-out.
*   Maintain a single persistent `/api/websocket` session with lightweight startup (`get_config`, `get_states`, `subscribe_events("state_changed")`), Wi-Fi-aware exponential-backoff reconnection, and reactive `StateFlow<ConnectionState>`.
*   Provide an on-demand live fetch (`fetchDiscoveredEntities()`) for the Entity Discovery page that queries current states plus Area/Device/Entity registries over WebSocket, applies registry exclusions plus editable per-Server wildcard/regex whitelist & blacklist rules (seeded with a 21-domain default blacklist that leaves `weather.*` discoverable), marks `light` and `weather` as supported and other domains as unsupported (for greyed-out UI buttons), and writes nothing to disk until an entity is pinned.
*   Import `{ name, area }` into local storage strictly when an entity is pinned for the first time on a Server, retain saved `{ name, area }` across unpin/re-pin and server switches, support manual revert to current Server metadata via on-demand registry refetch (`reimportEntityMetadataFromServer`), and provide explicit `purgeServerProfile(serverId)` cleanup.
*   Expose validated `Light` observation (`observePinnedLights()`, `observeLight(entityId)`) and control (`turnOn`, `turnOff`, `toggle`, `setBrightness`, `setColorTemperature`, `setHsColor`, `setRgbColor`) with range clamping, fast-fail typed `HaControlException` errors, and a 10-second WebSocket command timeout.
*   Expose read-only `Weather` observation (`observePinnedWeather()`, `observeWeather(entityId)`) reusing `pinnedEntityIds` and local `{ name, area }` metadata, combining live `state_changed` conditions with an in-memory forecast cache refreshed automatically every **10 minutes** (while connected with pinned weather entities) and **on demand** (`getForecast`, `refreshWeather`, `refreshPinnedWeather`) via `weather.get_forecasts` (`return_response = true`) validated against `supported_features`.
*   Verify all protocol, storage, filtering, reconnection, light control, and weather observation/forecast paths through deterministic JVM unit tests (`MockWebServer` + coroutines test) without requiring physical hardware or UI.

## Non-Goals

*   **Jetpack Compose UI**: No screens, bottom sheets, WebViews, or ViewModels are built in this phase (including weather UI cards/views).
*   **Remote / Cloud Connectivity**: Nabu Casa URLs, public internet hostnames, dual internal/external roaming URLs, and untrusted self-signed TLS bypasses are out of scope.
*   **Public `client_id` Hosting**: Custom URI scheme OAuth backed by a public GitHub Pages `client_id` HTML document is deferred until pre-v1.0 release preparation.
*   **Long-Lived Access Token UI/API**: OAuth2 is the single supported authentication flow.
*   **Other Domain Control Commands**: Domains other than `light.*` (controllable) and `weather.*` (read-only) — such as `switch.*`, `climate.*`, `fan.*`, `cover.*` — are surfaced as `isSupported = false` entries only; their domain controllers belong to subsequent phases.
*   **Weather Controls & Forecast Disk Persistence**: `weather.*` is strictly read-only; no state-mutating commands and no forecast disk caching in DataStore are included (forecasts are held in memory and refreshed every 10 minutes and on demand).
*   **Advanced Light Effects**: Light effects, flash modes, and custom transition durations are excluded from this round.

## Open Questions

None — all architectural and scope decisions are resolved.

## Critical User Journeys (CUJs)

### CUJ 1: Bounded LAN Discovery & Loopback OAuth2 Sign-In

*   **Given**: No active Home Assistant **Server** is connected (`ConnectionState.Disconnected`), and a Home Assistant instance (`uuid = "a1b2..."`, IPv4 `192.168.1.50:8123`) is broadcasting `_home-assistant._tcp.` on local Wi-Fi.
*   **When**: A caller checks `connectionState` / `activeServer`, invokes `haConnectionManager.startDiscovery(timeoutSeconds = 10)`, selects the discovered `http://192.168.1.50:8123` server, calls `startOAuthSignIn(serverUrl = "http://192.168.1.50:8123", mdnsUuid = "a1b2...")` to obtain the `/auth/authorize` URL, and the user approves access on-device so Home Assistant redirects to `http://127.0.0.1:<port>/auth/callback?code=...&state=...`.
*   **Then**: Discovery stops automatically at or before 10 seconds; the loopback listener validates `state`, exchanges `code` at `POST /auth/token`, encrypts the access and refresh tokens with Android Keystore AES-GCM, persists `clientId` and server metadata to typed DataStore, authenticates `/api/websocket`, loads `get_config`, `get_states`, and subscribes to `state_changed` (without importing any entity `{ name, area }` records on `auth_ok`), and transitions `connectionState` to `ConnectionState.Connected`.

### CUJ 2: Live Entity Discovery Fetch, Pin-Triggered `{ name, area }` Import, Unpin Retention, Revert & Profile Purge

*   **Given**: The launcher connects to Server A (`serverId = "a1b2..."`) whose Home Assistant registries/states contain `light.living_main` (device area `"Living Room"`), `climate.ac` (entity area `"Living Room"`), `sensor.power_wattage`, and `sun.sun`. Server A's local `entityMetadata` map is initially empty.
*   **When**:
    1. The caller opens the Entity Discovery flow and invokes `fetchDiscoveredEntities()`.
    2. The caller pins `light.living_main` via `pinEntity("light.living_main")`, customizes it via `updateEntityMetadata("light.living_main", name = "거실 메인등", area = "거실")`, unpins it via `unpinEntity("light.living_main")`, and re-pins it via `pinEntity("light.living_main")`.
    3. The caller invokes `reimportEntityMetadataFromServer("light.living_main")`.
    4. The caller later connects to test Server B (`serverId = "c3d4..."`) and subsequently calls `purgeServerProfile("c3d4...")`.
*   **Then**:
    1. `fetchDiscoveredEntities()` queries `get_states` and Area/Device/Entity registries live over WebSocket, excludes `sensor.power_wattage` and `sun.sun` via the domain denylist, and returns `light.living_main` (`isSupported = true`) and `climate.ac` (`isSupported = false`, for greyed-out UI display) with their live Server names and `"Living Room"` areas without writing to DataStore.
    2. The first `pinEntity("light.living_main")` imports `{ name, area }` into Server A's persisted `entityMetadata`; `updateEntityMetadata` updates it to `("거실 메인등", "거실")`; unpinning removes `"light.living_main"` from `pinnedEntityIds` while keeping `("거실 메인등", "거실")` in `entityMetadata`, so re-pinning restores `("거실 메인등", "거실")` without overwriting it.
    3. `reimportEntityMetadataFromServer` performs an on-demand WebSocket fetch of `area_registry`, `device_registry`, `entity_registry`, and `get_states`, restoring HA's live `friendly_name` and `"Living Room"`.
    4. Connecting to Server B preserves Server A's profile intact, and `purgeServerProfile("c3d4...")` removes Server B's saved profile.

### CUJ 3: Validated Light Control & Live External State Sync

*   **Given**: `light.desk_lamp` is pinned and connected (`ON`, brightness `50%`, `supported_color_modes = ["color_temp", "hs"]`, `minColorTempKelvin = 2000`, `maxColorTempKelvin = 6500`), and `light.wall_relay` is an `onoff`-only light (`supported_color_modes = ["onoff"]`).
*   **When**: A caller invokes `setColorTemperature("light.desk_lamp", kelvin = 7200, brightnessPercent = 80)`, invokes `setRgbColor("light.wall_relay", 255, 0, 0)`, invokes `setBrightness("light.desk_lamp", 0)`, and a physical wall switch later turns `light.desk_lamp` back on.
*   **Then**: `setColorTemperature` clamps `7200` to `6500`, maps `80%` to `204`, and sends a single `light.turn_on` WebSocket command without conflicting `hs_color`/`rgb_color` fields; `setRgbColor` on `light.wall_relay` fails fast locally with `HaControlException.UnsupportedCapability` without sending WebSocket traffic; `setBrightness(..., 0)` dispatches `light.turn_off`; and all `observePinnedLights()` / `observeLight()` emissions update strictly from Home Assistant's `state_changed` WebSocket events.

### CUJ 4: Network Drop, Silent Token Refresh & DHCP IP Drift Auto-Heal

*   **Given**: The launcher has an active Server (`mdnsUuid = "a1b2..."`, saved URL `http://192.168.1.50:8123`) whose OAuth access token expires while the home router reboots and reassigns the Home Assistant Server to `192.168.1.62`.
*   **When**: Wi-Fi drops and returns (`ConnectivityManager` reports `TRANSPORT_WIFI` regained), and the initial WebSocket reconnect to `192.168.1.50:8123` fails.
*   **Then**: `connectionState` transitions to `Reconnecting`; the session manager runs a bounded (<=10s) mDNS lookup matching `uuid == "a1b2..."`, updates the saved URL to `http://192.168.1.62:8123`, refreshes the expired OAuth access token via `POST /auth/token` using the persisted `clientId`, authenticates the new WebSocket, runs the 3-step state resync (`get_config`, `get_states`, `subscribe_events("state_changed")`), and returns to `ConnectionState.Connected`.

### CUJ 5: Read-Only Weather Observation, 10-Minute Auto-Refresh & On-Demand Forecast Retrieval

*   **Given**: The Server exposes `weather.forecast_home` (`state = "partlycloudy"`, `temperature = 21.5`, `temperature_unit = "°C"`, `humidity = 58`, `supported_features = 3` — daily + hourly forecasts supported, twice-daily unsupported).
*   **When**: A caller fetches discovered entities via `fetchDiscoveredEntities()`, pins `weather.forecast_home` via `pinEntity("weather.forecast_home")`, subscribes to `observePinnedWeather()`, waits 10 minutes, manually calls `refreshWeather("weather.forecast_home")` / `getForecast("weather.forecast_home", WeatherForecastType.DAILY)`, and calls `getForecast("weather.forecast_home", WeatherForecastType.TWICE_DAILY)`.
*   **Then**: `fetchDiscoveredEntities()` returns `weather.forecast_home` with `isSupported = true`; `observePinnedWeather()` emits a read-only `Weather` snapshot with `condition = WeatherCondition.PARTLY_CLOUDY`, current measurements updating live from `state_changed`, `supportedForecastTypes = setOf(DAILY, HOURLY)`, and in-memory `forecasts` populated on pin/connect and refreshed automatically every 10 minutes; on-demand `refreshWeather` / `getForecast(..., DAILY)` sends `call_service` (`weather.get_forecasts`, `type = "daily"`, `return_response = true`), updates the in-memory cache with a fresh `fetchedAtEpochMs`, and returns the parsed `WeatherForecast`; and `getForecast(..., TWICE_DAILY)` fails fast locally with `HaControlException.UnsupportedCapability` without sending WebSocket traffic.

## Technical Plan (Architecture)

### Component Boundaries

`AppContainer` (owned by `TossFrontLauncherApp`) wires internal infrastructure through plain constructor injection and exposes four public interfaces separating platform connectivity, cross-domain entity discovery/pinning/metadata, `Light`-specific control, and read-only `Weather` observation & forecasts:

```mermaid
flowchart TD
    App["TossFrontLauncherApp / AppContainer"]
    CM["HaConnectionManager (Discovery, OAuth2, Session, Profiles)"]
    ER["HaEntityRegistryRepository (Live Discovery Fetch, Filters, Pins, Local Name/Area)"]
    LC["HaLightController (Pinned Light Flows & Validated Light Commands)"]
    WR["HaWeatherRepository (Read-Only Pinned Weather Flows & On-Demand Forecasts)"]

    NSD["NsdDiscoveryEngine (_home-assistant._tcp.)"]
    URL["LanUrlValidator (RFC1918 / Loopback / .local)"]
    LOOP["LoopbackOAuthServer (127.0.0.1:<port>)"]
    OAUTH["HaOAuthClient (OkHttp /auth/token)"]
    WS["HaWebSocketSession (OkHttp /api/websocket + WifiNetworkMonitor)"]
    STORE["HaLocalStore (Typed JSON DataStore + KeystoreTokenCipher)"]
    LOG["AppLogger (core/log)"]

    App --> CM
    App --> ER
    App --> LC
    App --> WR

    CM --> NSD
    CM --> URL
    CM --> LOOP
    CM --> OAUTH
    CM --> WS
    CM --> STORE

    ER --> WS
    ER --> STORE

    LC --> WS
    LC --> STORE

    WR --> WS
    WR --> STORE

    CM -.-> LOG
    WS -.-> LOG
    OAUTH -.-> LOG
```

### Server Identity & Multi-Server Profile Schema

*   **Canonical `serverId`**:
    *   Home Assistant broadcasts its 32-character hexadecimal `uuid` in `_home-assistant._tcp.` mDNS TXT records, whereas WebSocket `get_config` returns `location_name` and `version` without `uuid`.
    *   When signing in to a `DiscoveredServer` (or a manual URL matching a discovered `host:port`), `serverId = mdnsUuid` and `mdnsUuid` is stored on the server record.
    *   When signing in to a manual private-LAN URL with no known mDNS `uuid`, `serverId = "url:<normalizedBaseUrl>"` and `mdnsUuid = null`. If a later mDNS scan resolves that exact `normalizedBaseUrl` with a valid TXT `uuid`, `HaLocalStore` migrates the profile key from `"url:<normalizedBaseUrl>"` to `uuid` in place.
*   **Typed Flat-File DataStore (`files/datastore/ha_system_store.json`)**:
    *   Backed by `androidx.datastore:datastore` (`DataStoreFactory.create`) with a custom `kotlinx.serialization` JSON `Serializer<HaPersistedData>` using explicit generated `.serializer()` descriptors (avoiding reflection under R8 optimization).
    *   Persists `activeSession: PersistedActiveSession?` (`serverId`, `mdnsUuid`, `baseUrl`, `locationName`, `version`, `clientId`, `encryptedAccessToken`, `encryptedRefreshToken`, `accessTokenExpiresAtEpochMs`) and `serverProfiles: Map<String, PersistedServerProfile>` (`serverId`, `lastKnownName`, `lastKnownUrl`, `pinnedEntityIds: List<String>`, `entityMetadata: Map<String, EntityDisplayMetadata>`).
    *   If `KeystoreTokenCipher.decrypt` throws `GeneralSecurityException` (for example, after a keystore reset), `HaConnectionManager` clears only `activeSession` credentials and transitions to `ConnectionState.AuthFailed` while keeping `serverProfiles` (`{ name, area }` and `pinnedEntityIds`) intact.

### Discovery & Private-LAN URL Rules

*   **Bounded 10-Second Scan**: `startDiscovery(timeoutSeconds: Int = 10)` cancels any active scan, transitions `discoveryState` to `DiscoveryState.Scanning(emptyList())`, registers an `NsdManager.DiscoveryListener` for `_home-assistant._tcp.`, serializes `NsdManager.resolveService` calls through a single-consumer coroutine queue (preventing Android `FAILURE_ALREADY_ACTIVE` errors when multiple services respond simultaneously), and stops discovery on timeout or `stopDiscovery()`, transitioning to `DiscoveryState.Completed(servers)`.
*   **TXT Record Resolution**: Ignores `external_url` and deprecated `base_url` TXT properties. Builds `http://<ipv4>:<port>` from the resolved `Inet4Address` and port (falling back to TXT `internal_url` only if it passes `LanUrlValidator` with an IPv4 literal; skips IPv6-only results lacking a valid IPv4 address or private `internal_url`). Deduplicates by `uuid` (falling back to `url:<baseUrl>` if `uuid` is absent).
*   **Private-LAN URL Validation (`LanUrlValidator`)**: Accepts `http` or `https` URLs with no userinfo, query, or fragment whose host (evaluated syntactically without DNS lookup) is:
    *   IPv4 in `10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`, `127.0.0.0/8`, or `169.254.0.0/16`;
    *   IPv6 loopback `::1`, unique-local `fc00::/7`, or link-local `fe80::/10`;
    *   A single-label hostname containing no dots (e.g., `homeassistant`, `localhost`) or ending in `.local` (case-insensitive).
    All other hosts fail fast with `HaAuthException.NonLocalUrl`.

### Loopback Same-Origin OAuth2 Lifecycle

*   `startOAuthSignIn(serverUrl: String, mdnsUuid: String? = null, initialName: String? = null): Result<OAuthPrompt>` validates `serverUrl`, binds `ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))`, generates a 32-byte CSPRNG URL-safe base64 `state` nonce, sets `clientId = "http://127.0.0.1:<port>"` and `redirectUri = "http://127.0.0.1:<port>/auth/callback"`, starts a 5-minute timeout job that closes the socket on expiry, and returns `OAuthPrompt(authorizeUrl, redirectUri, state)` while preparing a deferred completion handle (`awaitOAuthCompletion(): Result<SavedServer>`).
*   **Dual Completion Entry Point with Atomic Single-Use Guard**: Whether the callback arrives via the `127.0.0.1` loopback HTTP request or an explicit `completeOAuthFromCallbackUri(callbackUri: String)` call (kept to simplify future refactoring if remote connections are introduced later), an `AtomicBoolean` tied to the active `state` nonce guarantees the authorization `code` is exchanged at `POST /auth/token` at most once.
*   **Token Refresh & Sign-Out**: Refresh requests send `grant_type=refresh_token&refresh_token=<token>&client_id=<persistedClientId>` (serialized under a `Mutex` so concurrent callers share one refresh flight). `signOut()` cancels the WebSocket, sends best-effort `POST /auth/token` (`token=<refreshToken>&action=revoke`, 3-second timeout), clears `activeSession` (retaining `serverProfiles`), and emits `ConnectionState.Disconnected`.

### WebSocket Multiplexer, On-Demand Registry Fetch & Reconnection

*   **Lightweight `auth_ok` Startup (No Startup Registry Queries or Import)**: Before opening `ws(s)://<host>:<port>/api/websocket`, refreshes the access token if `now + 60_000 >= accessTokenExpiresAtEpochMs`. Upon `auth_required` → `auth` → `auth_ok`, executes three commands:
    1. `get_config` (captures `location_name` and `version`),
    2. `get_states` (populates the live entity state map), and
    3. `subscribe_events` for `state_changed`.
    Transitions to `ConnectionState.Connected` once steps 1–3 complete. No `{ name, area }` import and no registry queries (`area_registry`, `device_registry`, `entity_registry`) run on `auth_ok`, and no `*_registry_updated` event subscriptions are maintained.
*   **On-Demand Registry & State Fetch Conditions**: `HaWebSocketSession.fetchRegistrySnapshot()` queries `get_states`, `config/area_registry/list`, `config/device_registry/list`, and `config/entity_registry/list` over the active WebSocket strictly on demand in three cases (failing fast with `HaControlException.Disconnected` if not connected):
    1. **Entity Discovery Page Live Fetch**: `HaEntityRegistryRepository.fetchDiscoveredEntities()` is called by the UI when opening or refreshing the Entity Discovery screen.
    2. **Pinning an Uncached Entity**: `pinEntity(entityId)` or `setPinnedEntityIds(ids)` pins an `entityId` that has no entry in `PersistedServerProfile.entityMetadata` and was not present in the most recent in-memory `fetchDiscoveredEntities()` result.
    3. **Manual Revert to Server Defaults**: `HaEntityRegistryRepository.reimportEntityMetadataFromServer(entityId)` is called by the user to overwrite an entity's saved local `{ name, area }` with current Home Assistant Server values.
*   **Reconnection & DHCP Auto-Heal**: On unexpected socket close or failure, transitions to `ConnectionState.Reconnecting(serverUrl, attempt, nextRetryMs, reason)`. Retries with exponential backoff (`min(30_000, 1_000 * 2^(attempt-1))` with `±20%` jitter), short-circuiting the timer immediately when `WifiNetworkMonitor` reports `TRANSPORT_WIFI` regained. If a connection attempt fails with a TCP connect/timeout error and `activeSession.mdnsUuid != null`, runs a <=10-second mDNS scan for `uuid == activeSession.mdnsUuid`; if resolved to a different LAN IPv4 URL, updates `activeSession.baseUrl` and `PersistedServerProfile.lastKnownUrl` and reconnects immediately. Explicit `auth_invalid` (after one token refresh attempt) or HTTP `400`/`401` on `refresh_token` transitions to terminal `ConnectionState.AuthFailed`.

### Domain Filter Policy, Live Discovery vs. Pin-Triggered Local `{ name, area }`, Light Control & Read-Only Weather

*   **Domain Policy (`HaDomainPolicy`)**:
    *   `EXCLUDED_DOMAINS` (21 passive/virtual domains, seeded as `DEFAULT_BLACKLIST = EXCLUDED_DOMAINS.map { "$it.*" }`):
        `sensor`, `binary_sensor`, `sun`, `person`, `zone`, `tts`, `stt`, `wake_word`, `conversation`, `ai_task`, `todo`, `calendar`, `persistent_notification`, `automation`, `script`, `update`, `event`, `image`, `camera`, `device_tracker`, `tag`. (`weather` is omitted from `EXCLUDED_DOMAINS` / `DEFAULT_BLACKLIST` so `weather.*` entities are discoverable by default; existing saved profiles that previously persisted `"weather.*"` in `discoveryBlacklist` are left untouched and may be edited via `setDiscoveryBlacklist` or overridden via `setDiscoveryWhitelist`.)
    *   `SUPPORTED_DOMAINS = setOf("light", "weather")`. `isSupportedDomain(domain)` returns `domain in SUPPORTED_DOMAINS`.
    *   **Live Entity Discovery (`fetchDiscoveredEntities()`)**: Filters the live `fetchRegistrySnapshot()` result by applying registry exclusions (`disabled_by == null`, `hidden_by == null`, `entity_category !in setOf("config", "diagnostic")`) followed by the active Server profile's priority `discoveryWhitelist` (overrides blacklist) and `discoveryBlacklist` (wildcard globs and `/regex/` patterns). Resolves `serverName` (`friendly_name` trimmed if non-blank else `entityId`) and `serverArea` (`entityRegistry.area_id ?: deviceRegistry[entityRegistry.device_id]?.area_id` → `areaRegistry[areaId]?.name`). Emits `HaDiscoveredEntity(entityId, domain, serverName, serverArea, rawState, isAvailable, isSupported = HaDomainPolicy.isSupportedDomain(domain), isPinned = entityId in pinnedEntityIds)` sorted by `serverArea` ascending (case-insensitive, `null`/blank last), then `serverName` ascending (case-insensitive), then `entityId` ascending.
*   **Pin-Triggered `{ name, area }` Import & Unpin Retention**:
    *   When `pinEntity(entityId)` or `setPinnedEntityIds(entityIds)` adds one or more newly pinned entity IDs, any `entityId` **absent** from `PersistedServerProfile.entityMetadata` imports `{ name = serverName, area = serverArea }` (from the latest in-memory discovery snapshot, or via an on-demand `fetchRegistrySnapshot()` if uncached, falling back to `{ name = liveState.friendlyName ?: entityId, area = null }` if disconnected) into `PersistedServerProfile.entityMetadata[entityId]`.
    *   If `entityId` **already** exists in `PersistedServerProfile.entityMetadata`, pinning does **not** overwrite its stored `{ name, area }`.
    *   Unpinning (`unpinEntity` or removing from `setPinnedEntityIds`) updates `pinnedEntityIds` only and **retains** `PersistedServerProfile.entityMetadata[entityId]` so accidental unpin-and-re-pin actions preserve custom local names and areas.
    *   `observePinnedEntities(): Flow<List<HaPinnedEntitySummary>>`, `HaLightController.observePinnedLights(): Flow<List<Light>>`, and `HaWeatherRepository.observePinnedWeather(): Flow<List<Weather>>` preserve the exact user order in `pinnedEntityIds`, combining live `state_changed` state from `HaWebSocketSession` with persisted `entityMetadata[entityId]` (emitting `UNAVAILABLE` / `isAvailable = false` when an entity is absent from `get_states` or disconnected, so pinned Home cards never vanish during integration reloads).
*   **Light Mapping & Command Rules**:
    *   `powerState`: `"on"` → `ON`, `"off"` → `OFF`, `"unavailable"` / `"unknown"` / missing → `UNAVAILABLE`.
    *   `supportsBrightness`: `supported_color_modes` intersects `{"brightness", "color_temp", "hs", "xy", "rgb", "rgbw", "rgbww", "white"}`.
    *   `brightnessPercent`: `null` if HA `brightness` attribute is null; `0` if `brightness <= 0`; else `((raw * 100 + 127) / 255).coerceIn(1, 100)`. On write, `percent.coerceIn(0, 100)`: `0` calls `light.turn_off`; `1..100` sends `brightness = ((p * 255 + 50) / 100).coerceIn(1, 255)` to `light.turn_on`.
    *   `supportsColorTemp`: `"color_temp"` in `supported_color_modes`. Reads `color_temp_kelvin` (`min_color_temp_kelvin`, `max_color_temp_kelvin`), falling back to `1_000_000 / mireds` when only legacy `color_temp` / `max_mireds` / `min_mireds` (`> 0`) are present.
    *   `supportsColor`: `supported_color_modes` intersects `{"hs", "rgb", "rgbw", "rgbww", "xy"}`. Exposes both `hsColor: HsColor?` (`hue: 0f..360f`, `saturation: 0f..100f`) and `rgbColor: RgbColor?` (`0..255` per channel; HA reports unscaled chromaticity in `rgb_color` while dimming is tracked separately in `brightnessPercent`).
    *   `activeColorMode`: `"onoff"` → `ON_OFF`; `"brightness"` / `"white"` → `BRIGHTNESS`; `"color_temp"` → `COLOR_TEMP`; `"hs"` / `"rgb"` / `"rgbw"` / `"rgbww"` / `"xy"` → `COLOR`; else `UNKNOWN`.
    *   **Validation & Timeouts**: Commands verify `ConnectionState.Connected` (`HaControlException.Disconnected`), entity presence in live `light.*` states (`HaControlException.EntityNotFound`), `powerState != UNAVAILABLE` (`HaControlException.EntityUnavailable`), and required capability flag (`HaControlException.UnsupportedCapability`) before transmitting. Each `call_service` frame awaits its matching `result` frame up to `10_000 ms` (`HaControlException.CommandTimeout`), mapping `success == false` to `HaControlException.ServerRejected(code, message)`.
*   **Read-Only Weather Mapping, 10-Minute Periodic Refresh & On-Demand Forecasts (`HaWeatherRepository`)**:
    *   **Strictly Read-Only**: `weather.*` has no state-mutating commands; `HaWeatherRepository` exposes `observePinnedWeather()`, `observeWeather(entityId)`, `getForecast(entityId, type)`, `refreshWeather(entityId)`, and `refreshPinnedWeather()`.
    *   **Condition Mapping (`WeatherCondition`)**: Maps HA `state` strings (`clear-night`, `cloudy`, `exceptional`, `fog`, `hail`, `lightning`, `lightning-rainy`, `partlycloudy`, `pouring`, `rainy`, `snowy`, `snowy-rainy`, `sunny`, `windy`, `windy-variant`) to typed enum values; `"unavailable"` / `"unknown"` / missing maps to `UNAVAILABLE` (`isAvailable = false`); unrecognized non-blank strings map to `UNKNOWN` (`isAvailable = true`) while preserving `rawCondition`.
    *   **Current Measurements**: Decodes `HaWeatherAttributesDto` (`friendly_name`, `temperature`, `temperature_unit`, `apparent_temperature`, `dew_point`, `humidity`, `pressure`, `pressure_unit`, `wind_speed`, `wind_speed_unit`, `wind_bearing`, `wind_gust_speed`, `cloud_coverage`, `uv_index`, `visibility`, `visibility_unit`, `precipitation_unit`, `ozone`, `supported_features`) into nullable fields on `Weather`, preserving HA's reported units as-is.
    *   **Forecast Capability Bitmask**: Decodes `supported_features` using Home Assistant's `WeatherEntityFeature` flags (`1` → `DAILY`, `2` → `HOURLY`, `4` → `TWICE_DAILY`) into `supportedForecastTypes: Set<WeatherForecastType>`.
    *   **10-Minute Periodic Refresh + In-Memory Forecast Cache**: `DefaultHaWeatherRepository` runs a background coroutine loop (in `appScope`) observing `wsSession.connectionState` and pinned `weather.*` entity IDs. While `ConnectionState.Connected` and at least one `weather.*` entity is pinned, it fetches `weather.get_forecasts` (`return_response = true`) across each pinned available entity's `supportedForecastTypes` immediately on connect/pin and every **10 minutes** (`600_000 ms`, injectable for virtual-time tests), updating an in-memory `MutableStateFlow<Map<String, Map<WeatherForecastType, WeatherForecast>>>` surfaced on `Weather.forecasts`. The loop runs asynchronously outside the 3-step `auth_ok` handshake so it never delays `Connected`; per-entity failures are logged and retain the previous cached forecast; the cache is cleared on sign-out / server switch; and concurrent refreshes for the same `(entityId, type)` are deduplicated.
    *   **On-Demand `getForecast` / `refreshWeather` / `refreshPinnedWeather`**: Validates `ConnectionState.Connected` (`Disconnected`), `weather.*` presence in live states (`EntityNotFound`), `isAvailable` (`EntityUnavailable`), and `type in supportedForecastTypes` (`UnsupportedCapability`) before sending WebSocket `call_service` (`domain = "weather"`, `service = "get_forecasts"`, `service_data = { "entity_id": entityId, "type": type.wireValue }`, `return_response = true`) via `HaWebSocketSession.callServiceWithResponse(...)` (10-second `CommandTimeout`). Decodes `result.response[entityId].forecast` into `WeatherForecast(entries, fetchedAtEpochMs)` (mapping each entry's `datetime`, `condition`, `temperature`, `templow`, `apparent_temperature`, `precipitation`, `precipitation_probability`, `humidity`, `pressure`, `wind_speed`, `wind_bearing`, `wind_gust_speed`, `cloud_coverage`, `uv_index`, and `is_daytime`) and updates the in-memory cache. Forecasts are never persisted to DataStore.

## Alternatives Considered

### Alternative A: Home Assistant REST API Polling Instead of Persistent WebSocket

*   **Pros**: Stateless HTTP calls (`GET /api/states`, `POST /api/services/light/turn_on`) with no socket reconnection state machine.
*   **Cons**: Cannot query `config/area_registry/list`, `config/device_registry/list`, or `config/entity_registry/list` (all WebSocket-only), making device-inherited Area resolution and `hidden_by`/`entity_category` filtering impossible during entity discovery; requires continuous polling to detect physical wall-switch changes.
*   **Reason for Rejection**: Rejected by author: lacks registry access and real-time external state push ([0002-websocket-single-transport.md](../../docs/adr/0002-websocket-single-transport.md)).

### Alternative B: Custom URI Scheme (`tossfront://auth-callback`) OAuth2 Now

*   **Pros**: Standard mobile deep-link pattern without running an ephemeral loopback socket.
*   **Cons**: Home Assistant IndieAuth validates custom URI schemes by making an outbound HTTP request from the Home Assistant Server to fetch `<link rel="redirect_uri">` from the public `client_id` URL, which fails before a public GitHub Pages URL exists and fails on offline/isolated home Wi-Fi networks.
*   **Reason for Rejection**: Rejected by author: public `client_id` OAuth is deferred until pre-v1.0 GitHub release; `127.0.0.1` same-origin loopback satisfies IndieAuth offline ([0001-local-lan-only-and-same-origin-oauth.md](../../docs/adr/0001-local-lan-only-and-same-origin-oauth.md)).

### Alternative C: Bulk Auto-Import of All Entities on `auth_ok` vs. Live Discovery Fetch + Import on Pin

*   **Pros**: Bulk import on `auth_ok` pre-populates local `{ name, area }` for every entity immediately upon login.
*   **Cons**: Queries all three HA registries on every WebSocket reconnect, persists dozens of unpinned entities the user never interacts with, and shows stale local metadata on the Entity Discovery screen instead of the Server's live configuration.
*   **Reason for Rejection**: Rejected by author: keeping Entity Discovery as a live WebSocket fetch and importing `{ name, area }` strictly when an entity is pinned keeps `auth_ok` lightweight and avoids persisting unused entity records.

### Alternative D: Deleting `{ name, area }` Metadata on Unpin vs. Retaining in Server Profile

*   **Pros**: Deleting on unpin restricts `entityMetadata` strictly to currently pinned entities.
*   **Cons**: A single accidental unpin tap while reorganizing Home screen checkboxes permanently erases custom local Korean names and areas.
*   **Reason for Rejection**: Rejected by author: retaining imported/customized `{ name, area }` in the server profile across unpin/re-pin prevents accidental data loss while keeping explicit revert (`reimportEntityMetadataFromServer`) and profile purge (`purgeServerProfile`) available.

### Alternative E: Single-Active-Server Storage vs. Multi-Server Profile Map

*   **Pros**: Flat single-profile schema without `purgeServerProfile(serverId)` management APIs.
*   **Cons**: Connecting the launcher temporarily to a second development or test Home Assistant instance wipes custom Korean names, Areas, and Pinned Entities configured for the primary home Server.
*   **Reason for Rejection**: Rejected by author: retaining profiles per `serverId` alongside an explicit `purgeServerProfile(serverId)` function preserves customizations across server switches while bounding disk growth.

### Alternative F: Domain Allowlist or Unfiltered All-Domains vs. Editable Whitelist/Blacklist Seeded with Passive/Virtual Defaults

*   **Pros**: Strict allowlist blocks all non-appliance domains; unfiltered discovery requires zero domain list maintenance.
*   **Cons**: A strict allowlist silently drops uncommon controllable hardware domains (such as `siren.*` or `lawn_mower.*`), whereas unfiltered discovery floods the entity picker with hundreds of `sensor.*` / `binary_sensor.*` readings and virtual `sun.sun` / `zone.home` entities.
*   **Reason for Rejection**: Rejected by author: editable per-Server wildcard/regex whitelist and blacklist rules seeded with a 21-domain default blacklist (leaving `weather.*` discoverable) shrink the list to actionable appliances and supported read-only integrations without locking out custom entities.

### Alternative G: Persistent `weather/subscribe_forecast` Subscriptions vs. 10-Minute Periodic + On-Demand `weather.get_forecasts`

*   **Pros**: `weather/subscribe_forecast` pushes forecast updates automatically over WebSocket whenever the integration refreshes its forecast data.
*   **Cons**: Requires managing per-entity, per-forecast-type WebSocket subscription IDs, unsubscribing on unpin, and re-subscribing inside the WebSocket session on every reconnect; meanwhile, Home Assistant 2024.3 removed the legacy `forecast` state attribute altogether.
*   **Reason for Rejection**: Rejected by author: polling `weather.get_forecasts` (`return_response = true`) every 10 minutes for pinned weather entities plus supporting immediate on-demand refreshes keeps the WebSocket session protocol simple, leaves `auth_ok` lightweight, and guarantees predictable freshness on a countertop display.

--------------------------------------------------------------------------------

## Non-Functional Requirements

*   **Security & Privacy**:
    *   OAuth2 `access_token` and `refresh_token` are encrypted with a 256-bit AES-GCM key stored in hardware-backed `AndroidKeyStore` (`AES/GCM/NoPadding`, fresh 12-byte random IV per encryption, 128-bit auth tag) before writing to `ha_system_store.json`.
    *   `ha_system_store.json` is excluded from Android cloud backup and device transfer (`backup_rules.xml` and `data_extraction_rules.xml`) because hardware Keystore keys do not transfer across devices.
    *   `AppLogger` emits logs only when `ApplicationInfo.FLAG_DEBUGGABLE` is set and scrubs `access_token`, `refresh_token`, `code`, and `Authorization` values before printing.
    *   Ephemeral OAuth callback socket binds strictly to `127.0.0.1` (never `0.0.0.0` or Wi-Fi LAN interface) and auto-closes within 5 minutes.
*   **Performance & Resource Footprint**:
    *   mDNS discovery runs strictly within bounded windows (default 10 seconds) and releases `NsdManager` listeners immediately on timeout or cancellation.
    *   `auth_ok` startup executes only 3 WebSocket frames (`get_config`, `get_states`, `subscribe_events("state_changed")`); full registry fetches run strictly on user-initiated actions (Entity Discovery screen open, uncached pin, or manual metadata revert).
    *   WebSocket state updates and DataStore file I/O execute off the main thread (`Dispatchers.IO` / `Dispatchers.Default`).

--------------------------------------------------------------------------------

### Additional Resources

*   [AGENTS.md](../../AGENTS.md)
*   [DESIGN.md](../../DESIGN.md)
*   [GLOSSARY.md](../../GLOSSARY.md)
*   [0001-local-lan-only-and-same-origin-oauth.md](../../docs/adr/0001-local-lan-only-and-same-origin-oauth.md)
*   [0002-websocket-single-transport.md](../../docs/adr/0002-websocket-single-transport.md)

### Future Improvements

*   **Domain Controllers for Additional Appliances**: Add `HaSwitchController` and `HaClimateController` alongside `HaLightController` and add `"switch"` and `"climate"` to `HaDomainPolicy.SUPPORTED_DOMAINS`.
*   **Pre-v1.0 Public `client_id` & Remote Access Review**: Re-evaluate hosted GitHub Pages `client_id` metadata if external URL support is introduced prior to v1.0 release.

--------------------------------------------------------------------------------

## Detailed Implementation Plan

Work is organized into five sequential, buildable phases inside a single unified file inventory:
1. **Phase A (Build, Manifest & Core Infrastructure)**: Files 1–10 (`./gradlew :app:assembleDebug` compiles clean).
2. **Phase B (Domain Models, URL Validation, Discovery & Encrypted Store)**: Files 11–20 + Tests 28–30.
3. **Phase C (Loopback OAuth2 & Persistent WebSocket Session)**: Files 21–24 + Test 31.
4. **Phase D (Public Service Implementations, Pin-Triggered Metadata & Light Control)**: Files 25–27 + Tests 32–33.
5. **Phase E (Read-Only Weather Integration & On-Demand Forecasts)**: Files 34–37 + updates to Files 9, 12, 23, 24.

### Target Files to Create/Modify

#### 1. `gradle/libs.versions.toml` (Modify)

*   **Type / Scope**: Gradle Version Catalog
*   **Proposed Changes**: Add versions `kotlinxSerialization = "1.7.3"`, `coroutines = "1.9.0"`, `okhttp = "4.12.0"`, and `datastore = "1.1.1"`. Declare libraries `kotlinx-serialization-json`, `kotlinx-coroutines-core`, `kotlinx-coroutines-android`, `kotlinx-coroutines-test`, `okhttp`, `okhttp-mockwebserver`, and `androidx-datastore` (`androidx.datastore:datastore`). Declare plugin `kotlin-serialization` (`org.jetbrains.kotlin.plugin.serialization`, `version.ref = "kotlin"`). Necessary to provide HTTP/WebSocket transport, compile-time JSON serialization, flat-file typed persistence, and deterministic coroutine/HTTP test utilities.

#### 2. `build.gradle.kts` (Modify)

*   **Type / Scope**: Root Gradle Build Script
*   **Proposed Changes**: Add `alias(libs.plugins.kotlin.serialization) apply false` to the `plugins` block so `:app` can enable `@Serializable` code generation matching Kotlin `2.2.10`.

#### 3. `app/build.gradle.kts` (Modify)

*   **Type / Scope**: App Module Gradle Build Script
*   **Proposed Changes**: Apply `alias(libs.plugins.kotlin.serialization)`. Add `implementation` dependencies for `libs.okhttp`, `libs.kotlinx.serialization.json`, `libs.kotlinx.coroutines.core`, `libs.kotlinx.coroutines.android`, and `libs.androidx.datastore`. Add `testImplementation` dependencies for `libs.okhttp.mockwebserver` and `libs.kotlinx.coroutines.test`. Keeps `minSdk = 33`, `targetSdk = 37`, `compileSdk = 37` unchanged.

#### 4. `app/src/main/res/xml/network_security_config.xml` (Create)

*   **Type / Scope**: Android Network Security Configuration XML
*   **Proposed Changes**: Define `<network-security-config><base-config cleartextTrafficPermitted="true" /></network-security-config>`. Necessary because Android 13+ blocks cleartext `http://` by default, while local Home Assistant Servers on home Wi-Fi serve HTTP on port `8123` without TLS.

#### 5. `app/src/main/res/xml/backup_rules.xml` (Modify)

*   **Type / Scope**: Android Auto-Backup Rules XML
*   **Proposed Changes**: Add `<exclude domain="file" path="datastore/ha_system_store.json" />` so Keystore-encrypted OAuth ciphertext is not backed up to cloud storage without its hardware-bound decryption key.

#### 6. `app/src/main/res/xml/data_extraction_rules.xml` (Modify)

*   **Type / Scope**: Android 12+ Data Extraction Rules XML
*   **Proposed Changes**: Add `<exclude domain="file" path="datastore/ha_system_store.json" />` under both `<cloud-backup>` and `<device-transfer>` for Android 13+ backup parity with `backup_rules.xml`.

#### 7. `app/src/main/AndroidManifest.xml` (Modify)

*   **Type / Scope**: Android Application Manifest
*   **Proposed Changes**: Add `<uses-permission android:name="android.permission.INTERNET" />` and `<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />`. On `<application>`, set `android:name=".TossFrontLauncherApp"` and `android:networkSecurityConfig="@xml/network_security_config"`. Necessary to grant LAN socket/mDNS/Wi-Fi state access, apply cleartext LAN permission, and initialize `AppContainer` at process start.

#### 8. `app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/core/log/AppLogger.kt` (Create)

*   **Type / Scope**: Shared Core Diagnostic Logger
*   **Proposed Changes**: Define `fun interface AppLogger { fun log(level: LogLevel, tag: String, message: String, throwable: Throwable? = null) }` with `enum class LogLevel { DEBUG, INFO, WARN, ERROR }`, convenience extension functions (`d`, `i`, `w`, `e`), a pure `LogRedactor` utility replacing `access_token`, `refresh_token`, `code`, and Bearer token values with `[REDACTED]`, `AndroidAppLogger(isDebuggable: Boolean)` routing to `android.util.Log` under prefix `TossFront` only when `isDebuggable == true`, and `NoOpAppLogger` for silent release/test execution without unmocked Android framework calls.

#### 9. `app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/AppContainer.kt` (Create)

*   **Type / Scope**: Manual Constructor Dependency Container
*   **Proposed Changes**: Construct and hold singletons for `appScope: CoroutineScope` (`SupervisorJob() + Dispatchers.Default`), `appLogger: AppLogger`, `okHttpClient: OkHttpClient` (`pingInterval = 30s`, `connectTimeout = 10s`, `readTimeout = 15s`), `haLocalStore: HaLocalStore`, `haConnectionManager: HaConnectionManager`, `haEntityRegistryRepository: HaEntityRegistryRepository`, and `haLightController: HaLightController`. Necessary to wire the subsystem without adding Hilt/KSP overhead.

#### 10. `app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/TossFrontLauncherApp.kt` (Create)

*   **Type / Scope**: Android `Application` Entry Point
*   **Proposed Changes**: Extend `Application`, instantiate `appContainer = AppContainer(applicationContext)` in `onCreate()`, and invoke `appContainer.haConnectionManager.initialize()` so a persisted session begins connecting in the background upon launcher process startup.

#### 11. `app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ha/model/HaServerModels.kt` (Create)

*   **Type / Scope**: Server, Discovery, Session & Auth Domain Models
*   **Proposed Changes**: Define immutable types:
    *   `DiscoveredServer(val serverId: String, val mdnsUuid: String?, val locationName: String, val baseUrl: String, val version: String?)`
    *   `sealed interface DiscoveryState { data object Idle; data class Scanning(val servers: List<DiscoveredServer>); data class Completed(val servers: List<DiscoveredServer>); data class Failed(val reason: String) }`
    *   `SavedServer(val serverId: String, val mdnsUuid: String?, val baseUrl: String, val locationName: String, val version: String?)`
    *   `SavedServerProfileSummary(val serverId: String, val lastKnownName: String, val lastKnownUrl: String, val pinnedCount: Int, val savedEntityMetadataCount: Int, val isActiveServer: Boolean)`
    *   `sealed interface ConnectionState { data object Disconnected; data class Connecting(val serverUrl: String); data class Authenticating(val serverUrl: String); data class Connected(val server: SavedServer); data class Reconnecting(val serverUrl: String, val attempt: Int, val nextRetryMs: Long, val reason: String); data class AuthFailed(val serverUrl: String, val reason: String) }`
    *   `OAuthPrompt(val authorizeUrl: String, val redirectUri: String, val state: String)`
    *   `sealed class HaAuthException(message: String) : Exception(message)` with subclasses `InvalidUrl`, `NonLocalUrl`, `CallbackTimeout`, `StateMismatch`, `AuthorizationDenied`, `TokenExchangeFailed(val httpCode: Int?, val detail: String)`, `Cancelled`, and `NetworkError`.

#### 12. `app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ha/model/HaEntityModels.kt` (Create)

*   **Type / Scope**: Cross-Domain Discovery, Pinned Entity & Denylist Policy Models
*   **Proposed Changes**: Define:
    *   `@Serializable data class EntityDisplayMetadata(val name: String, val area: String?)`
    *   `data class HaDiscoveredEntity(val entityId: String, val domain: String, val serverName: String, val serverArea: String?, val rawState: String, val isAvailable: Boolean, val isSupported: Boolean, val isPinned: Boolean)` (live Server values for the Entity Discovery page)
    *   `data class HaPinnedEntitySummary(val entityId: String, val domain: String, val name: String, val area: String?, val rawState: String, val isAvailable: Boolean, val isSupported: Boolean)` (Home page projection combining live `state_changed` with persisted `{ name, area }`, including greyed-out unsupported domains)
    *   `object HaDomainPolicy` holding `EXCLUDED_DOMAINS` (the 21 passive/virtual domains listed in Technical Plan, mapped to `DEFAULT_BLACKLIST`), `SUPPORTED_DOMAINS = setOf("light", "weather")`, wildcard/regex pattern compilation & validation, and `isDiscoveryEligible(...)`.

#### 13. `app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ha/model/LightModels.kt` (Create)

*   **Type / Scope**: Light Domain Model, Color Types, Mapping Math & Control Exceptions
*   **Proposed Changes**: Define `enum class LightPowerState { ON, OFF, UNAVAILABLE }`, `enum class LightColorMode { ON_OFF, BRIGHTNESS, COLOR_TEMP, COLOR, UNKNOWN }`, `data class HsColor(val hue: Float, val saturation: Float)`, `data class RgbColor(val red: Int, val green: Int, val blue: Int)`, `data class Light(val entityId: String, val name: String, val area: String?, val powerState: LightPowerState, val supportsBrightness: Boolean, val brightnessPercent: Int?, val supportsColorTemp: Boolean, val colorTempKelvin: Int?, val minColorTempKelvin: Int?, val maxColorTempKelvin: Int?, val supportsColor: Boolean, val hsColor: HsColor?, val rgbColor: RgbColor?, val activeColorMode: LightColorMode)`, pure conversion helpers (`percentToHaBrightness`, `haBrightnessToPercent`, `miredsToKelvin`), and `sealed class HaControlException(message: String) : Exception(message)` (`Disconnected`, `EntityNotFound`, `EntityUnavailable`, `UnsupportedCapability`, `CommandTimeout`, `ServerRejected(val code: String, val remoteMessage: String)`).

#### 14. `app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ha/api/HaConnectionManager.kt` (Create)

*   **Type / Scope**: Public Connection, Discovery, OAuth & Profile Management Interface
*   **Proposed Changes**: Declare reactive properties `discoveryState: StateFlow<DiscoveryState>`, `connectionState: StateFlow<ConnectionState>`, `activeServer: StateFlow<SavedServer?>`, and `savedServerProfiles: StateFlow<List<SavedServerProfileSummary>>`; plus methods `fun initialize()`, `fun startDiscovery(timeoutSeconds: Int = 10)`, `fun stopDiscovery()`, `suspend fun startOAuthSignIn(serverUrl: String, mdnsUuid: String? = null, initialName: String? = null): Result<OAuthPrompt>`, `suspend fun awaitOAuthCompletion(): Result<SavedServer>`, `suspend fun completeOAuthFromCallbackUri(callbackUri: String): Result<SavedServer>`, `fun cancelOAuthSignIn()`, `suspend fun signOut()`, `suspend fun purgeServerProfile(serverId: String)`, and `suspend fun clearAllData()`.

#### 15. `app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ha/api/HaEntityRegistryRepository.kt` (Create)

*   **Type / Scope**: Public Live Entity Discovery, Pin-Triggered Display Metadata & Pinning Interface
*   **Proposed Changes**: Declare:
    *   `suspend fun fetchDiscoveredEntities(): Result<List<HaDiscoveredEntity>>` (live WebSocket fetch of states + 3 registries without persisting unpinned entities)
    *   `fun observePinnedEntities(): Flow<List<HaPinnedEntitySummary>>` (ordered Home-screen stream combining live state + persisted `{ name, area }`)
    *   `fun observePinnedEntityIds(): Flow<List<String>>`
    *   `fun observeKnownAreas(): Flow<List<String>>` (distinct sorted non-null areas from saved metadata and latest discovery cache)
    *   `suspend fun setPinnedEntityIds(entityIds: List<String>)` (imports `{ name, area }` for newly pinned IDs absent from `entityMetadata`; retains `entityMetadata` for removed IDs)
    *   `suspend fun pinEntity(entityId: String)` (appends to `pinnedEntityIds` if not pinned and imports `{ name, area }` if absent from `entityMetadata`)
    *   `suspend fun unpinEntity(entityId: String)` (removes from `pinnedEntityIds` while retaining `entityMetadata`)
    *   `suspend fun updateEntityMetadata(entityId: String, name: String, area: String?)`
    *   `suspend fun reimportEntityMetadataFromServer(entityId: String): Result<EntityDisplayMetadata>` (on-demand WebSocket registry + state fetch overwriting `entityMetadata[entityId]` with live Server defaults).

#### 16. `app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ha/api/HaLightController.kt` (Create)

*   **Type / Scope**: Public Light Observation & Control Interface
*   **Proposed Changes**: Declare `fun observePinnedLights(): Flow<List<Light>>` (ordered pinned `light.*` tiles with persisted `{ name, area }`), `fun observeLight(entityId: String): Flow<Light?>` (single-light live observation for detail controls, using persisted `{ name, area }` if present or live `friendly_name`), `suspend fun turnOn(entityId: String): Result<Unit>`, `suspend fun turnOff(entityId: String): Result<Unit>`, `suspend fun toggle(entityId: String): Result<Unit>`, `suspend fun setBrightness(entityId: String, percent: Int): Result<Unit>`, `suspend fun setColorTemperature(entityId: String, kelvin: Int, brightnessPercent: Int? = null): Result<Unit>`, `suspend fun setHsColor(entityId: String, hue: Float, saturation: Float, brightnessPercent: Int? = null): Result<Unit>`, and `suspend fun setRgbColor(entityId: String, red: Int, green: Int, blue: Int, brightnessPercent: Int? = null): Result<Unit>`.

#### 17. `app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ha/network/LanUrlValidator.kt` (Create)

*   **Type / Scope**: Private-LAN URL Parser & Validator
*   **Proposed Changes**: Implement pure syntactic URL normalization (`normalizeAndValidateLocalUrl(rawUrl: String): Result<String>`) and WebSocket URL derivation (`toWebSocketUrl(normalizedHttpUrl: String): String`), enforcing RFC1918 IPv4, loopback, link-local, IPv6 ULA/link-local/loopback, single-label local hostnames, and `.local` suffixes without triggering network DNS queries.

#### 18. `app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ha/discovery/NsdDiscoveryEngine.kt` (Create)

*   **Type / Scope**: Bounded mDNS Service Discovery Engine
*   **Proposed Changes**: Define `internal interface NsdPlatformAdapter` (abstracting Android `NsdManager` discovery and single-flight service resolution into raw host addresses, port, service name, and UTF-8 TXT map) + `AndroidNsdPlatformAdapter(context)` + `NsdDiscoveryEngine`. Implements bounded timeout (`withTimeoutOrNull(timeoutSeconds * 1000L)`), sequential resolution queue, `uuid` deduplication, `external_url`/`base_url` exclusion, IPv4 URL construction, and single-shot `findServerUrlByUuid(targetUuid: String, timeoutMs: Long = 10_000L): String?` for DHCP drift healing.

#### 19. `app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ha/store/TokenCipher.kt` (Create)

*   **Type / Scope**: OAuth Secret Encryption Abstraction & Android Keystore Implementation
*   **Proposed Changes**: Define `@Serializable data class EncryptedPayload(val ivBase64: String, val ciphertextBase64: String)`, `internal interface TokenCipher { fun encrypt(plaintext: String): EncryptedPayload; fun decrypt(payload: EncryptedPayload): String }`, and `AndroidKeystoreTokenCipher(keyAlias = "ha_oauth_aes_gcm_v1")` generating/loading a 256-bit `AES/GCM/NoPadding` key in `AndroidKeyStore`. Separates Keystore hardware calls behind `TokenCipher` so JVM unit tests can test encrypted DataStore flows and `GeneralSecurityException` key-invalidation recovery deterministically.

#### 20. `app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ha/store/HaLocalStore.kt` (Create)

*   **Type / Scope**: Typed JSON Flat-File DataStore & Per-Server Profile Persistence
*   **Proposed Changes**: Define `@Serializable` persisted root `HaPersistedData`, `PersistedActiveSession`, and `PersistedServerProfile` + `HaPersistedDataSerializer : androidx.datastore.core.Serializer<HaPersistedData>` (using `HaPersistedData.serializer()`, returning empty `HaPersistedData()` on corrupt/empty file while logging via `AppLogger`). Provide atomic `updateData` mutations for saving active session, migrating `"url:<baseUrl>"` profile keys to mDNS `uuid`, importing `{ name, area }` strictly for newly pinned IDs absent from `entityMetadata`, overwriting a single `entityId` on explicit `reimport` or `updateEntityMetadata`, mutating `pinnedEntityIds` without deleting `entityMetadata`, purging a single `serverId` profile, and clearing all data.

#### 21. `app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ha/auth/LoopbackOAuthServer.kt` (Create)

*   **Type / Scope**: Ephemeral `127.0.0.1` OAuth2 HTTP Callback Listener
*   **Proposed Changes**: Bind `ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))`, parse incoming `GET /auth/callback?...` query parameters (`code`, `state`, `error`), respond with a minimal UTF-8 HTML confirmation page (`Connection: close`), enforce a 5-minute timeout, and coordinate completion with `completeOAuthFromCallbackUri` via an atomic single-consumption token so duplicate deliveries cannot trigger two `/auth/token` exchanges.

#### 22. `app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ha/auth/HaOAuthClient.kt` (Create)

*   **Type / Scope**: Home Assistant `/auth/token` HTTP Client
*   **Proposed Changes**: Execute form-urlencoded `POST <baseUrl>/auth/token` requests via OkHttp for `grant_type=authorization_code` (`code`, `client_id`), `grant_type=refresh_token` (`refresh_token`, `client_id`), and best-effort `action=revoke` (`token`, `action=revoke` with 3-second call timeout). Serialize concurrent refresh calls behind a `Mutex`.

#### 23. `app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ha/ws/HaWsWireModels.kt` (Create)

*   **Type / Scope**: Home Assistant WebSocket Wire DTOs
*   **Proposed Changes**: Define `@Serializable` JSON models (`ignoreUnknownKeys = true`) for HA WebSocket frames: `auth_required`, `auth`, `auth_ok`, `auth_invalid`, outbound commands (`get_config`, `get_states`, `config/area_registry/list`, `config/device_registry/list`, `config/entity_registry/list`, `subscribe_events`, `call_service`), `result` envelopes (`success`, `result`, `error`), `HaStateDto` (`entity_id`, `state`, `attributes`), `HaLightAttributesDto` (`friendly_name`, `supported_color_modes`, `color_mode`, `brightness`, `color_temp_kelvin`, `color_temp`, `min_color_temp_kelvin`, `max_color_temp_kelvin`, `min_mireds`, `max_mireds`, `hs_color`, `rgb_color`), registry entry DTOs (`HaAreaRegistryDto`, `HaDeviceRegistryDto`, `HaEntityRegistryDto`), and `state_changed` event payloads.

#### 24. `app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ha/ws/HaWebSocketSession.kt` (Create)

*   **Type / Scope**: Persistent WebSocket Multiplexer, Live State Map & Auto-Reconnect Engine
*   **Proposed Changes**: Define `internal interface WifiNetworkMonitor` (`Flow<Boolean>` emitting Wi-Fi availability) + `AndroidWifiNetworkMonitor(context)` (`ConnectivityManager.NetworkCallback` checking `NetworkCapabilities.TRANSPORT_WIFI`) + `HaWebSocketSession`. Manages the OkHttp `WebSocket`, monotonic message ID correlation map (`CompletableDeferred<JsonElement>`), pre-auth token refresh, lightweight 3-step `auth_ok` startup (`get_config`, `get_states`, `subscribe_events("state_changed")`), live `state_changed` state map patching, on-demand `fetchRegistrySnapshot(): Result<HaRegistrySnapshot>` (querying `get_states` + `area_registry` + `device_registry` + `entity_registry` with a 10-second timeout), 10-second `callService` timeout, exponential backoff (`1s..30s` ±20% jitter), Wi-Fi recovery trigger, `AuthFailed` terminal stop, and DHCP `mdnsUuid` IP auto-heal.

#### 25. `app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ha/internal/DefaultHaConnectionManager.kt` (Create)

*   **Type / Scope**: `HaConnectionManager` Implementation
*   **Proposed Changes**: Implement `HaConnectionManager` coordinating `NsdDiscoveryEngine`, `LanUrlValidator`, `LoopbackOAuthServer`, `HaOAuthClient`, `TokenCipher`, `HaLocalStore`, and `HaWebSocketSession`. Guarantees `purgeServerProfile(serverId)` calls `signOut()` first if `serverId` is currently active before removing the persisted profile.

#### 26. `app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ha/internal/DefaultHaEntityRegistryRepository.kt` (Create)

*   **Type / Scope**: `HaEntityRegistryRepository` Implementation
*   **Proposed Changes**: Implement `fetchDiscoveredEntities()` via `HaWebSocketSession.fetchRegistrySnapshot()` (filtering via `HaDomainPolicy.isDiscoveryEligible`, sorting by `serverArea -> serverName -> entityId`, caching the latest discovery map in memory, and writing nothing to DataStore); implement `pinEntity` and `setPinnedEntityIds` importing `{ name, area }` strictly for newly pinned IDs absent from `PersistedServerProfile.entityMetadata` (reading from the in-memory discovery cache or calling `fetchRegistrySnapshot()` if uncached); implement `unpinEntity` retaining `entityMetadata`; implement `reimportEntityMetadataFromServer(entityId)` via on-demand `fetchRegistrySnapshot()`; and project `observePinnedEntities()` + `observeKnownAreas()`.

#### 27. `app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ha/internal/DefaultHaLightController.kt` (Create)

*   **Type / Scope**: `HaLightController` Implementation
*   **Proposed Changes**: Project live `light.*` states + persisted `{ name, area }` into `Light` instances for `observePinnedLights()` (in user pin order, rendering missing/offline pinned lights as `LightPowerState.UNAVAILABLE` using their saved `{ name, area }`) and `observeLight(entityId)`; enforce pre-flight checks (`Disconnected`, `EntityNotFound`, `EntityUnavailable`, `UnsupportedCapability`), numeric clamping, `0%` brightness → `light.turn_off` routing, and mutually exclusive color `service_data` construction before delegating to `HaWebSocketSession.callService`.

#### 28. `app/src/test/java/com/jwwhangbo/tossfront_custom_launcher/ExampleUnitTest.kt` (Delete)

*   **Type / Scope**: Template Boilerplate Unit Test Cleanup
*   **Proposed Changes**: Delete the generated `2 + 2 == 4` placeholder test replaced by the Home Assistant unit test suite below.

#### 29. `app/src/test/java/com/jwwhangbo/tossfront_custom_launcher/ha/LanUrlValidatorTest.kt` (Create)

*   **Type / Scope**: Unit Test Suite — Private-LAN URL Policy
*   **Proposed Changes**: Verify acceptance and normalization of RFC1918 IPv4 (`10.x`, `172.16-31.x`, `192.168.x`), `127.0.0.1`, IPv6 loopback/ULA/link-local, single-label hosts (`http://homeassistant:8123/`), and `.local` hosts; verify `NonLocalUrl` / `InvalidUrl` rejection for Nabu Casa (`https://abc.ui.nabu.casa`), public IPs (`8.8.8.8`, `172.32.0.1`), `ftp://`, embedded credentials, and query strings.

#### 30. `app/src/test/java/com/jwwhangbo/tossfront_custom_launcher/ha/NsdDiscoveryEngineTest.kt` (Create)

*   **Type / Scope**: Unit Test Suite — Bounded mDNS Discovery
*   **Proposed Changes**: Using a fake `NsdPlatformAdapter` and virtual coroutine time (`runTest`), verify 10-second auto-stop transitions `Scanning -> Completed`, early `stopDiscovery()`, sequential single-flight `resolveService` queueing across simultaneous discoveries, `uuid` deduplication, ignoring `external_url` and deprecated `base_url` in favor of resolved IPv4, and `findServerUrlByUuid` DHCP healing lookup.

#### 31. `app/src/test/java/com/jwwhangbo/tossfront_custom_launcher/ha/HaOAuthAndStoreTest.kt` (Create)

*   **Type / Scope**: Unit Test Suite — Loopback OAuth2, Token Encryption & Multi-Server Profiles
*   **Proposed Changes**: Against `MockWebServer` and real `127.0.0.1` loopback HTTP redirects + temporary DataStore files, verify: `/auth/authorize` URL construction, loopback HTTP callback code exchange, atomic single-consumption guard when both loopback HTTP and `completeOAuthFromCallbackUri` fire, CSRF `state` mismatch rejection, 5-minute callback timeout socket closure, `refresh_token` rotation sending persisted `clientId`, `signOut()` token revocation preserving server profiles, Keystore decryption failure (`GeneralSecurityException`) gracefully clearing credentials without losing `{ name, area }` or pins, `"url:<baseUrl>"` to `uuid` profile migration, multi-server switching retention, and `purgeServerProfile(serverId)`.

#### 32. `app/src/test/java/com/jwwhangbo/tossfront_custom_launcher/ha/HaWebSocketAndRegistryTest.kt` (Create)

*   **Type / Scope**: Unit Test Suite — WebSocket Session, Live Discovery Fetch & Pin-Triggered Metadata
*   **Proposed Changes**: Against `MockWebServer` WebSocket endpoints, verify: pre-auth expired token refresh, lightweight 3-step `auth_ok` handshake (`get_config`, `get_states`, `subscribe_events("state_changed")` with **zero** registry queries or `{ name, area }` writes on connect), `fetchDiscoveredEntities()` querying states + 3 registries on demand and applying editable whitelist/blacklist filters (seeded with the 21-domain default blacklist leaving `weather.*` discoverable) + `hidden_by`/`disabled_by`/`config`/`diagnostic` filter + device-to-entity Area inheritance without persisting unpinned items, `pinEntity` importing `{ name, area }` on first pin, `unpinEntity` + re-pinning preserving custom `updateEntityMetadata` edits, `reimportEntityMetadataFromServer` triggering on-demand registry refetch and restoring server defaults, exponential backoff + `WifiNetworkMonitor` immediate reconnect, DHCP IP drift healing via `mdnsUuid`, and terminal `AuthFailed` stopping retries on `auth_invalid`.

#### 33. `app/src/test/java/com/jwwhangbo/tossfront_custom_launcher/ha/HaLightControllerTest.kt` (Create)

*   **Type / Scope**: Unit Test Suite — Light Mapping, Clamping & Command Validation
*   **Proposed Changes**: Verify `Light` capability derivation (`onoff`, `brightness`, `color_temp` with Kelvin and legacy mired fallback, chromatic `hs`/`rgb`/`rgbw`/`rgbww`/`xy` exposing both `HsColor` and `RgbColor`), user pin-order preservation in `observePinnedLights()` (including offline pinned placeholders as `UNAVAILABLE`), `turnOn`/`turnOff`/`toggle`, `setBrightness(0)` dispatching `light.turn_off`, `1..100%` ↔ `1..255` rounding (`1/255 -> 1%`), Kelvin and RGB/HS range clamping, mutually exclusive `service_data` payloads, `state_changed` as sole state source of truth, fast-fail errors (`Disconnected`, `EntityNotFound`, `EntityUnavailable`, `UnsupportedCapability`), `ServerRejected` mapping, and 10-second `CommandTimeout`.

#### 34. `app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ha/model/WeatherModels.kt` (Create)

*   **Type / Scope**: Read-Only Weather & Forecast Domain Models
*   **Proposed Changes**: Define `enum class WeatherCondition` (all 15 HA standard conditions + `UNAVAILABLE`, `UNKNOWN`, with `fromHaState(raw: String?)` helper), `enum class WeatherForecastType(val wireValue: String, val featureBit: Int)` (`DAILY("daily", 1)`, `HOURLY("hourly", 2)`, `TWICE_DAILY("twice_daily", 4)`), `data class WeatherForecast(val entries: List<WeatherForecastEntry>, val fetchedAtEpochMs: Long)`, `data class Weather(...)` (identity, local `{ name, area }`, `condition`, `rawCondition`, `isAvailable`, nullable current measurement fields + units, `supportedForecastTypes: Set<WeatherForecastType>`, and `forecasts: Map<WeatherForecastType, WeatherForecast>`), and `data class WeatherForecastEntry(...)` (`datetime`, `condition`, `rawCondition`, temperature/high/low/apparent, precipitation & probability, humidity, pressure, wind, cloud coverage, UV index, `isDaytime`).

#### 35. `app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ha/api/HaWeatherRepository.kt` (Create)

*   **Type / Scope**: Public Read-Only Weather Observation & Periodic/On-Demand Forecast Interface
*   **Proposed Changes**: Declare `fun observePinnedWeather(): Flow<List<Weather>>` (ordered pinned `weather.*` entities with persisted `{ name, area }` and cached `forecasts`), `fun observeWeather(entityId: String): Flow<Weather?>`, `suspend fun getForecast(entityId: String, type: WeatherForecastType): Result<WeatherForecast>`, `suspend fun refreshWeather(entityId: String): Result<Weather>`, and `suspend fun refreshPinnedWeather(): Result<Unit>`. Exposes zero state-mutating control methods.

#### 36. `app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ha/internal/DefaultHaWeatherRepository.kt` (Create)

*   **Type / Scope**: `HaWeatherRepository` Implementation
*   **Proposed Changes**: Project live `weather.*` states from `HaWebSocketSession.states`, persisted `{ name, area }` from `HaLocalStore`, and the in-memory `forecastCache` into `Weather` instances for `observePinnedWeather()` (in user pin order, rendering offline/missing pinned weather entities as `WeatherCondition.UNAVAILABLE`) and `observeWeather(entityId)`. Run a background 10-minute periodic refresh coroutine (injectable `refreshIntervalMs = 600_000L` and `clockMs`) active only while `ConnectionState.Connected` and at least one `weather.*` entity is pinned, deduplicating concurrent `(entityId, type)` fetches, retaining prior cached forecasts on transient errors, and clearing cache on sign-out / server switch. Implement on-demand `getForecast`, `refreshWeather`, and `refreshPinnedWeather` with pre-flight checks (`Disconnected`, `EntityNotFound`, `EntityUnavailable`, `UnsupportedCapability`), calling `HaWebSocketSession.callServiceWithResponse(domain = "weather", service = "get_forecasts", serviceData = { "entity_id": entityId, "type": type.wireValue })` and decoding `result.response[entityId].forecast`. Also wire `haWeatherRepository: HaWeatherRepository` in `AppContainer.kt` (File 9), remove `"weather"` from `HaDomainPolicy.EXCLUDED_DOMAINS` and update `SUPPORTED_DOMAINS = setOf("light", "weather")` in `HaEntityModels.kt` (File 12), add `HaWeatherAttributesDto` and `HaWeatherForecastEntryDto` in `HaWsWireModels.kt` (File 23), and add `callServiceWithResponse(...)` (`return_response = true`) in `HaWebSocketSession.kt` (File 24).

#### 37. `app/src/test/java/com/jwwhangbo/tossfront_custom_launcher/ha/HaWeatherRepositoryTest.kt` (Create)

*   **Type / Scope**: Unit Test Suite — Read-Only Weather Observation, 10-Minute Periodic Refresh & On-Demand Forecasts
*   **Proposed Changes**: Verify `Weather` condition mapping (all standard HA conditions, `unavailable`/`unknown` → `UNAVAILABLE`, unrecognized string → `UNKNOWN` with `rawCondition`), current measurement/unit decoding, `supported_features` bitmask decoding (`1`, `2`, `4`, combinations, and `0`), user pin-order preservation in `observePinnedWeather()` (including offline pinned placeholders and local `{ name, area }` overrides), live `state_changed` updates, 10-minute periodic refresh firing on connect/pin and every 10 virtual minutes (stopping when disconnected or unpinned, retaining last cache on transient failure, clearing cache on sign-out), on-demand `getForecast` / `refreshWeather` / `refreshPinnedWeather` sending `weather.get_forecasts` with `return_response = true` and updating `Weather.forecasts`, concurrent refresh deduplication, fast-fail errors (`Disconnected`, `EntityNotFound`, `EntityUnavailable`, `UnsupportedCapability`), `ServerRejected`, and 10-second `CommandTimeout`. Also verify `weather.*` is discoverable by default (`isSupported = true`) in `HaWebSocketAndRegistryTest`.

### Verification Plan

*   **Compilation & Manifest/Resource Merge**: `./gradlew :app:assembleDebug :app:compileDebugUnitTestKotlin` must exit `0` with zero warnings treated as errors.
*   **Unit & Protocol Test Suite**: `./gradlew :app:testDebugUnitTest` must pass 100% of test cases across `LanUrlValidatorTest`, `NsdDiscoveryEngineTest`, `HaOAuthAndStoreTest`, `HaWebSocketAndRegistryTest`, `HaLightControllerTest`, and `HaWeatherRepositoryTest`.
*   **Static Analysis & Linting**: `./gradlew :app:lintDebug` must exit `0` with no new network security, backup rule, or API level (`minSdk = 33`) errors.
*   **Release R8 Optimization Check**: `./gradlew :app:assembleRelease` (unsigned/debug-keyed packaging check) must verify that `kotlinx.serialization` generated serializers and OkHttp WebSocket classes shrink/optimize cleanly under `app/build.gradle.kts`'s `optimization` block.

--------------------------------------------------------------------------------

*Drafted with EGM*
