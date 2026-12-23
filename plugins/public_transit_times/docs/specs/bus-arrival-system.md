# Public Transit Times — Bus Arrival System Specification

> **Status**: Consolidated  
> **Scope**: Headless bus-only arrival tracking, discovery, pinning, and 2-week historical comparison layer for `plugins/public_transit_times`, wired into `PluginEntrypoint` lifecycle and declarative settings (Compose Home cards and Manage Stops UI remain out of scope for this phase).  
> **Domain Vocabulary**: [GLOSSARY.md](../../GLOSSARY.md)  
> **Architecture Decision Records**:
> - [0001-three-regional-bus-providers.md](../adr/0001-three-regional-bus-providers.md)
> - [0002-active-hours-background-polling.md](../adr/0002-active-hours-background-polling.md)
>
> **Research References**: [bus-public-api.md](../research/bus-public-api.md) · [public-transit-arrival-apis.md](../research/public-transit-arrival-apis.md)

---

## 1. Goals, Non-Goals & Module Boundary

### Goals
- Fetch live bus arrivals directly from Korean public Open APIs (`data.go.kr`) across **three regional providers** sharing one Service Key:
  1. **Seoul (`서울특별시`)** via **Seoul TOPIS** (`15000303`).
  2. **Gyeonggi-do (`경기도`)** via **Gyeonggi GBIS v2** (`busstationservice/v2` & `15080346` `busarrivalservice/v2`), preserving live **Remaining Seats** (`remainSeatCnt1`/`2`), double-decker flags, and vehicle IDs.
  3. **All Other Regions (excl. Seoul & Gyeonggi)** via **National TAGO** (`15098534` & `15098530`).
- Support discovering **Bus Stops** by stop name or stop number, listing **Bus Routes** serving a stop, and persisting ordered **Pinned Bus Routes**.
- Poll unique pinned stops at a quota-safe **`3-minute` (`180s`) default cadence** in the foreground (with immediate wake refresh) and **`3–5 minute` adaptive polling** in the background during configurable KST **Active Hours** (default `06:00–23:00`).
- Estimate **Arrival Records** from consecutive poll snapshots and retain **15 days** of KST-bucketed history locally so consumers can compare current arrivals against **1 week ago (`-7d`)** and **2 weeks ago (`-14d`)**.
- Wire the headless engine and bus-focused declarative settings (`PluginSettingItem.Time`, `SecretText`, `SingleSelect`, `Toggle`, `NavigationRow`) into `PluginEntrypoint`.

### Non-Goals
- Compose UI implementation for live Home arrival cards or the full-screen Manage Stops flow (`HomeSection` and `FullScreenContent` remain non-crashing skeleton placeholders in this phase).
- Subways, trains, or origin-to-destination route planning.
- Home Assistant intermediary sensors, external backend servers, Android `ForegroundService`s, or `PARTIAL_WAKE_LOCK`s.
- Editing `:app`, `:core-tds`, `:plugin-api`, or `settings.gradle.kts` (the plugin remains 100% self-contained under `plugins/public_transit_times/`).

---

## 2. External APIs, Authentication & Defensive Transport

### 2.1 Regional Providers & Operations

A single **`data.go.kr` Service Key** stored in `PluginHostContext.secretStore` (`SecretText` key `"transit_api_key"`) authenticates all three providers:

| Region | Provider (`data.go.kr` Service) | Base URL | Operations Used | Format Param |
| :--- | :--- | :--- | :--- | :--- |
| **Seoul** | Seoul TOPIS (`15000303`) | `http://ws.bus.go.kr/api/rest/stationinfo` | `getStationByName(stSrch)`, `getStationByUid(arsId)` | `resultType=json` |
| **Gyeonggi-do** | Gyeonggi GBIS Station v2 (`경기도_정류소 조회`) | `https://apis.data.go.kr/6410000/busstationservice/v2` | `getBusStationListv2(keyword)`, `getBusStationViaRouteListv2(stationId)` | `format=json` |
| **Gyeonggi-do** | Gyeonggi GBIS Arrival v2 (`15080346`) | `https://apis.data.go.kr/6410000/busarrivalservice/v2` | `getBusArrivalListv2(stationId)` | `format=json` |
| **Other Regions (excl. Seoul & Gyeonggi)** | National TAGO Station (`15098534`) | `https://apis.data.go.kr/1613000/BusSttnInfoInqireService` | `getCtyCodeList`, `getSttnNoList(cityCode, nodeNm/nodeNo, numOfRows=50)`, `getSttnThrghRouteList(cityCode, nodeid, numOfRows=100)` | `_type=json` |
| **Other Regions (excl. Seoul & Gyeonggi)** | National TAGO Arrival (`15098530`) | `https://apis.data.go.kr/1613000/ArvlInfoInqireService` | `getSttnAcctoArvlPrearngeInfoList(cityCode, nodeId, numOfRows=100)` | `_type=json` |

### 2.2 Transport, Cleartext Policy & Key Normalization
- **HTTP Client**: Built exclusively via `hostContext.newHttpClientBuilder().build()` + `kotlinx.serialization` (`ignoreUnknownKeys = true`).
- **Cleartext HTTP Prerequisite**: Seoul TOPIS (`http://ws.bus.go.kr`) only serves HTTP, while GBIS and TAGO use HTTPS. `:app`'s existing `network_security_config.xml` already sets `<base-config cleartextTrafficPermitted="true" />`, so zero `:app` modifications are made.
- **`serviceKey` Auto-Normalization**: Users on `data.go.kr` may paste either the URL-encoded key (`%2B`, `%2F`, `%3D`) or the raw Base64 decoded key (`+`, `/`, `=`). Before request construction:
  1. Trim leading/trailing whitespace.
  2. If the key matches `%[0-9A-Fa-f]{2}`, URL-decode once (`URLDecoder.decode(raw, UTF_8)`) to normalize it to the raw decoded key.
  3. Pass the normalized raw key via OkHttp `HttpUrl.Builder.addQueryParameter("serviceKey", normalizedKey)` so it is percent-encoded exactly once.

### 2.3 Defensive Parsing & Error Isolation
1. **`data.go.kr` XML Gateway Sniffing (All Providers)**:
   - Read `data.go.kr` gateway errors from XML `<returnReasonCode>` or JSON `cmmMsgHeader.returnReasonCode` before handling HTTP status errors.
   - Before JSON decoding, inspect `body.trimStart()`. If it begins with `<`, extract `<returnReasonCode>` and `<returnAuthMsg>` and map to typed `BusApiError`:
     - `30`, `31`, `32` → `InvalidApiKey`
     - `20`, `12` → `ServiceAccessDenied` (e.g., key not yet subscribed/approved for that regional dataset)
     - `22` → `QuotaExceeded` (trips the **per-provider quota circuit-breaker** until `00:00 KST` and logs a `WARN` diagnostic)
     - Other gateway codes → `ProviderError(code, message)`
2. **Seoul TOPIS Quirks**:
   - `msgHeader.headerCd == "0"` indicates normal response; `"4"` ("결과가 없습니다.") maps to an empty result list rather than an error.
   - `msgBody.itemList` is JSON `null` when empty, and numeric/boolean fields (`traTime1`, `routeType`, `isArrive1`, `isLast1`, `busType1`, `staOrd`) are JSON strings.
   - Filter out virtual/turnaround stops from `getStationByName` where `arsId` is blank, `"0"`, or `"00000"`.
3. **Gyeonggi GBIS v2 Quirks**:
   - `response.msgHeader.resultCode == 0` indicates success; `4` (no data / no arriving vehicles) maps to an empty list.
   - `msgBody.busStationList`, `msgBody.busRouteList`, and `msgBody.busArrivalList` can serialize as a **single `JsonObject`** when count is `1` or a **`JsonArray`** when count is `> 1` (or `null`/omitted when `0`); use a polymorphic list serializer for all three.
   - Trim whitespace on `mobileNo` (GBIS occasionally returns leading spaces such as `" 02134"`), mapping blank values to `null`.
   - Prefer `predictTimeSec1` / `predictTimeSec2` when positive; fall back to `predictTime1 * 60` / `predictTime2 * 60`.
   - Map `remainSeatCnt1` / `remainSeatCnt2`: positive values map to `Int`; `0` maps to `0` (full) only on seat-reporting `routeTypeCd` values (`11`, `12`, `14`, `16`, `17`, `21`, `22`) or untyped rows without crowding, since crowding-only routes (e.g. `13`, `15`, `23`) send `remainSeatCnt = 0` alongside `crowded = 1..4`; values `< 0` (e.g. `-1`) or omitted map to `null`.
4. **National TAGO Quirks**:
   - Respect parameter casing split: lowercase `nodeid` on `getSttnThrghRouteList` vs camelCase `nodeId` on `getSttnAcctoArvlPrearngeInfoList`; always pass `numOfRows=100` on route/arrival calls.
   - Handle polymorphic `response.body.items` (`""` or `null` when `totalCount == 0`, `{ "item": { ... } }` when `1`, `{ "item": [ ... ] }` when `> 1`).
   - Parse `routeno` and `nodeno` flexibly from either JSON number or JSON string (`JsonPrimitive.content`).
   - Group `getSttnAcctoArvlPrearngeInfoList` rows by `routeid` and sort ascending by `arrtime` to populate `firstBus` and `secondBus`.
5. **Per-Provider & Per-Stop Isolation**:
   - Failures on one provider or stop (including `ServiceAccessDenied` or `QuotaExceeded` on TAGO while TOPIS/GBIS succeeds) never cancel or clear state for other providers/stops.

---

## 3. Core Domain Models

All `@Serializable` models reside under `com.jwwhangbo.tossfront_custom_launcher.plugins.public_transit_times` for R8 compatibility.

```kotlin
@Serializable
sealed interface TransitRegion {
    val regionKey: String // "SEOUL", "GYEONGGI", or "TAGO:<cityCode>"
    val displayName: String

    @Serializable
    data object Seoul : TransitRegion {
        override val regionKey: String = "SEOUL"
        override val displayName: String = "서울특별시"
    }

    @Serializable
    data object Gyeonggi : TransitRegion {
        override val regionKey: String = "GYEONGGI"
        override val displayName: String = "경기도"
    }

    @Serializable
    data class TagoCity(
        val cityCode: String,
        val cityName: String,
    ) : TransitRegion {
        override val regionKey: String get() = "TAGO:$cityCode"
        override val displayName: String get() = cityName
    }
}

@Serializable
data class BusStop(
    val region: TransitRegion,
    val stopId: String,            // TOPIS: 5-digit arsId; GBIS: stationId; TAGO: nodeId
    val stopNumber: String?,       // TOPIS: arsId; GBIS: trimmed mobileNo; TAGO: nodeno (nullable)
    val name: String,              // stNm / stationName / nodenm
    val districtName: String? = null, // GBIS: regionName (e.g., "수원", "성남"); null otherwise
    val internalStationId: String? = null, // TOPIS: stId (optional metadata)
)

@Serializable
data class BusRoute(
    val routeId: String,           // busRouteId / routeId / routeid
    val routeNumber: String,       // rtNm / routeName / routeno (e.g., "472", "M4108")
    val routeType: BusRouteType,   // Normalized category (TRUNK, BRANCH, EXPRESS, TOWN, AIRPORT, NIGHT, REGULAR, OTHER)
    val direction: String? = null, // TOPIS: adirection; GBIS: routeDestName; TAGO: endnodenm
    val stopSequence: Int? = null, // TOPIS: staOrd; GBIS: staOrder; TAGO: null (disambiguates loop routes)
)

@Serializable
data class PinnedKey(
    val regionKey: String,
    val stopId: String,
    val routeId: String,
    val stopSequence: Int? = null,
) {
    /** Canonical composite key string for JSON map serialization. */
    fun toStorageKey(): String = buildString {
        append(regionKey).append('|').append(stopId).append('|').append(routeId)
        if (stopSequence != null) append('|').append(stopSequence)
    }
}

@Serializable
data class PinnedBusRoute(
    val key: PinnedKey,
    val stop: BusStop,
    val route: BusRoute,
    val pinnedAtEpochMs: Long,
)

enum class BusCrowding { LOW, NORMAL, CROWDED, VERY_CROWDED }

enum class RouteServiceStatus {
    RUNNING,
    WAITING_AT_TERMINUS,
    SERVICE_ENDED,
    NO_ARRIVAL_INFO,
}

data class ApproachingBus(
    val etaSeconds: Int,
    val stopsRemaining: Int?,
    val remainingSeats: Int?,      // GBIS seat buses: >= 0 (0 = full); -1 or unsupported -> null
    val crowding: BusCrowding?,    // TOPIS reride_Num (div==4) / GBIS crowded1..4; null on TAGO
    val vehicleId: String?,        // TOPIS vehId / GBIS vehId ("0" -> null); null on TAGO
    val plateNumber: String?,      // GBIS plateNo; null otherwise
    val isLowFloor: Boolean,       // TOPIS busType=="1" / GBIS lowPlate==1 / TAGO vehicletp=="저상버스"
    val isDoubleDecker: Boolean,   // GBIS lowPlate==2
    val isLastBus: Boolean?,       // TOPIS isLast=="1"; null on GBIS/TAGO
    val isAtStop: Boolean,         // TOPIS see provider rules in bus-arrival-implementation-plan.md; GBIS stateCd==1 and locationNo==0; TAGO arrprevstationcnt==0
)

data class LiveBusArrival(
    val pinnedKey: PinnedKey,
    val serviceStatus: RouteServiceStatus,
    val firstBus: ApproachingBus?,
    val secondBus: ApproachingBus?,
    val statusMessage: String?,
    val fetchedAtEpochMs: Long,
)

sealed interface BusApiError {
    data object MissingApiKey : BusApiError
    data class InvalidApiKey(val message: String) : BusApiError
    data class ServiceAccessDenied(val providerName: String, val message: String) : BusApiError
    data class QuotaExceeded(val providerName: String, val pausedUntilEpochMs: Long) : BusApiError
    data class NetworkError(val message: String) : BusApiError
    data class ProviderError(val code: String, val message: String) : BusApiError
}

data class PinnedArrivalState(
    val latestArrival: LiveBusArrival? = null,
    val lastError: BusApiError? = null,
    val isRefreshing: Boolean = false,
)

@Serializable
data class ArrivalRecord(
    val epochMs: Long,
)

data class HistoricalArrivalComparison(
    val oneWeekAgo: List<ArrivalRecord>,
    val twoWeeksAgo: List<ArrivalRecord>,
)
```

---

## 4. Declarative Settings & `PluginEntrypoint` Lifecycle

### 4.1 Declarative Settings Schema (`PluginEntrypoint.settingsSchema()`)
Replaces the placeholder subway/bus display toggles with the bus arrival settings schema:

| Item Type | Key / ID | Default | Notes |
| :--- | :--- | :--- | :--- |
| `SectionHeader` | `"api"` | — | API & Refresh section header |
| `SecretText` | `"transit_api_key"` | unset | Single `data.go.kr` Service Key stored in `PluginSecretStore` and auto-redacted by `LogRedactor` |
| `SingleSelect` | `"refresh_interval_sec"` | `"180"` | Options: `"15"` (`15초`), `"30"` (`30초`), `"60"` (`1분`), `"180"` (`3분`), `"300"` (`5분`) — used while `isHomeInteractive == true` |
| `SectionHeader` | `"history"` | — | Background Arrival History section header |
| `Toggle` | `"background_polling_enabled"` | `true` | Enables background polling during **Active Hours** when `!isHomeInteractive` |
| `Time` | `"active_hours_start"` | `"06:00"` | `is24Hour = true`; read via `settingsValues.localTimeFlow("active_hours_start", LocalTime.of(6, 0))` in `Asia/Seoul` |
| `Time` | `"active_hours_end"` | `"23:00"` | `is24Hour = true`; read via `settingsValues.localTimeFlow("active_hours_end", LocalTime.of(23, 0))` in `Asia/Seoul` |
| `SectionHeader` | `"stops"` | — | Pinned Routes section header |
| `NavigationRow` | `"manage_stops"` | `destination = "stops"` | Opens existing skeleton `FullScreenContent` until the UI phase |

**Active Hours Window Evaluation (`Asia/Seoul`)**:
- If `active_hours_start` or `active_hours_end` is cleared (`""`), `localTimeFlow` falls back to `06:00` and `23:00` respectively.
- If `start == end` (or `background_polling_enabled == false`), background polling is disabled.
- If `start < end` (e.g., `06:00`–`23:00`), active when `nowKst in [start, end)`.
- If `start > end` (e.g., `22:00`–`02:00`), active across midnight when `nowKst >= start || nowKst < end`.

### 4.2 Lifecycle Hooks
- `initialize(hostContext)`: Synchronously binds `hostContext`, `DataStore` handles (`pinned_bus_routes.json`, `arrival_history.json`, `tago_cities_cache.json`), HTTP client, and the headless `BusArrivalService` instance (zero blocking I/O).
- `onStart(pluginScope)`: Launches history pruning (removing KST dates older than 15 days) and starts the reactive polling coordinator strictly within `pluginScope`.
- `onStop()`: Resets ephemeral `isRefreshing` flags and in-memory poll timers (active jobs cancel automatically with `pluginScope`).
- `onResetData()`: Clears all in-memory caches, arrival tracking snapshots, and quota circuit-breakers (host `PluginRuntimeManager` automatically resets cached plugin `DataStore` files and wipes `PluginSecretStore`).

---

## 5. Functional Behavior

### 5.1 Region, Stop & Route Discovery + Pinning
1. **Regions (`getRegions(forceRefresh = false)`)**:
   - Always prepends `[TransitRegion.Seoul, TransitRegion.Gyeonggi]`.
   - Fetches TAGO `getCtyCodeList`, filtering out Seoul (`citycode == "11"`) and all Gyeonggi municipalities (`citycode.startsWith("31")`), sorted by `cityName`.
   - Caches the filtered TAGO city list in `tago_cities_cache.json` with a **30-day TTL**; if a refresh fails due to network error and a cached list exists, returns the stale cache.
2. **Stop Search (`searchStops(region, query)`)**:
   - Trims `query`; blank queries return `emptyList()` without network I/O.
   - **Seoul (`TOPIS`)**: If `query` is 5 digits (`^\d{5}$`) and not `"00000"`, calls `getStationByUid(arsId = query)` (deriving the `BusStop` from the first route item if non-empty) and merges/deduplicates with `getStationByName(stSrch = query)` (filtering out virtual stops where `arsId` is `"0"`, `"00000"`, or blank). Non-5-digit queries call `getStationByName`.
   - **Gyeonggi (`GBIS v2`)**: Calls `getBusStationListv2(keyword = query)` (natively matches both `stationName` and `mobileNo`).
   - **Other Regions (`TAGO`)**: If `query` consists solely of digits, calls `getSttnNoList(cityCode, nodeNo = query)`; otherwise calls `getSttnNoList(cityCode, nodeNm = query)`.
3. **Routes at Stop (`getRoutesAtStop(stop)`)**:
   - **Seoul**: `getStationByUid(arsId = stop.stopId)` → maps each row to `BusRoute` including `stopSequence = staOrd.toIntOrNull()`.
   - **Gyeonggi**: `getBusStationViaRouteListv2(stationId = stop.stopId)` → maps each row to `BusRoute` including `stopSequence = staOrder`.
   - **TAGO**: `getSttnThrghRouteList(cityCode, nodeid = stop.stopId)` → maps each row to `BusRoute` (`stopSequence = null`).
4. **Pin / Unpin / Reorder**:
   - Persists ordered `List<PinnedBusRoute>` in `pinned_bus_routes.json`.
   - Pinning an already-pinned `PinnedKey` updates its metadata in place without duplicating or moving its position.
   - Unpinning removes the entry from `pinned_bus_routes.json` and `liveArrivals`, while **retaining** its existing `arrival_history.json` entries until normal 15-day age-out.

### 5.2 Polling Cadence, Wake Refresh & Quota Circuit-Breaker
- **Stop-Level Batching**: Group `pinnedRoutes` by `(region, stopId)` so **1 HTTP request per unique stop** updates all **Pinned Bus Routes** at that stop (`getStationByUid`, `getBusArrivalListv2`, or `getSttnAcctoArvlPrearngeInfoList`).
- **Route Matching & Omitted-Route Handling**:
  - Match response items to pinned routes by `(routeId, stopSequence)` when both sides carry non-null `stopSequence`, falling back to `routeId`.
  - On a **successful** stop response, any pinned route at that stop omitted from the payload (common on GBIS and TAGO when no bus is currently approaching or after last bus) updates to `LiveBusArrival(serviceStatus = NO_ARRIVAL_INFO, firstBus = null, secondBus = null)` with `lastError = null` so stale `"1분 후"` countdowns never freeze after departure.
  - On a **failed** stop response, preserve the existing `latestArrival` (stale-while-error) and populate `lastError`.
- **Foreground Polling (`isHomeInteractive == true`)**:
  - Poll at the user-selected `refresh_interval_sec` (default **`180s` / `3 min`**).
  - **Immediate Wake Refresh**: When `isHomeInteractive` transitions `false → true` and any pinned stop's `fetchedAtEpochMs` is `null` or `>= 30_000 ms` old, trigger an immediate poll before starting the periodic interval timer.
  - Calling `refreshNow()` triggers an immediate poll of all non-circuit-broken pinned stops and resets the current periodic timer.
- **Background Polling (`isHomeInteractive == false`)**:
  - Runs only when `background_polling_enabled == true` and current `Asia/Seoul` time is inside **Active Hours**. Outside Active Hours, suspends until the next Active Hours start boundary or `isHomeInteractive == true`.
  - **Adaptive 3–5 Minute Cadence (per stop)**:
    - **`180s` (`3 min`)** when any pinned route at that stop has an approaching bus with `etaSeconds <= 360` (`6 min`) or has not yet been fetched.
    - **`300s` (`5 min`)** when the nearest approaching pinned bus at that stop is `> 360s` (`6 min`) away, or all pinned routes at that stop report `SERVICE_ENDED` / `WAITING_AT_TERMINUS` / `NO_ARRIVAL_INFO`.
  - **Wall-Clock Scheduling**: Compute sleep targets from `clock.millis()` (`targetEpochMs - clock.millis()`) so CPU sleep drift on AC power never accumulates.
- **Quota Circuit-Breaker**:
  - When a provider returns `data.go.kr` gateway code `22` (`LIMITED_NUMBER_OF_SERVICE_REQUESTS_EXCEEDS_ERROR`), mark that provider paused until the next **`00:00:00` in `Asia/Seoul`**, surface `BusApiError.QuotaExceeded`, log once at `WARN` via `hostContext.logger`, and skip automatic polls for that provider until midnight KST (or an API key change).

### 5.3 Estimated Arrival Detection
Inferred per `PinnedKey` across consecutive successful polls using an in-memory tracker (all timestamps in `epochMs`, where ±3-minute estimation accuracy is expected and acceptable):

1. **Outage / Gap Guard (`MAX_TRACKING_GAP_MS = 10 * 60_000L`)**:
   - If more than **`10 minutes`** elapsed since the previous successful poll for a `PinnedKey` (e.g., Wi-Fi outage, plugin disabled, or overnight pause), discard the pre-gap tracking snapshot without emitting synthetic arrivals and initialize tracking from the new poll.
2. **Vehicle-ID Providers — Seoul TOPIS & Gyeonggi GBIS (`vehId` available)**:
   - Maintain a per-route bounded FIFO ring of the last **16 recorded `vehId`s** so no vehicle is ever recorded twice on the same trip.
   - Inspect both `firstBus` and `secondBus` (ignoring null/zero `vehId`):
     - **Immediate At-Stop Commit**: If `bus.isAtStop` or `bus.etaSeconds <= 30` and `vehId` is not yet in the recorded ring, record an `ArrivalRecord(nowEpochMs)`, add `vehId` to the recorded ring, and remove it from pending candidates.
     - **Approaching Candidate Tracking**: Otherwise, if `bus.etaSeconds <= 300` (`5 min`) and `vehId` is not in the recorded ring, upsert `PendingVehicle(vehId, lastSeenAt = nowEpochMs, lastEtaSeconds = bus.etaSeconds)`. (If a previously tracked `vehId` reports `etaSeconds > 300`, keep updating its `lastSeenAt` and `lastEtaSeconds`.)
   - **Disappearance Transition**: For any `PendingVehicle` from the previous poll (where `lastEtaSeconds <= 300`) whose `vehId` is absent from both `firstBus` and `secondBus` in the current poll (within `<= 10 min`), record an estimated `ArrivalRecord(epochMs = (lastSeenAt + lastEtaSeconds * 1000L).coerceIn(lastSeenAt, nowEpochMs))`, add `vehId` to the recorded ring, and remove the pending candidate.
3. **Vehicle-ID-less Provider — National TAGO (no `vehId`)**:
   - Maintain `lastRecordedAtEpochMs: Long?` per `PinnedKey` with a **`3-minute` (`180_000 ms`) deduplication cooldown**.
   - **Immediate At-Stop Commit**: If `firstBus != null` with `firstBus.isAtStop || firstBus.etaSeconds <= 30` and cooldown has elapsed, record `ArrivalRecord(nowEpochMs)`, update `lastRecordedAtEpochMs = nowEpochMs`, and clear any pending candidate.
   - **Approaching Candidate Disappearance / Upward ETA Jump**:
     - Track slot 1 as `PendingSlot(lastSeenAt = nowEpochMs, lastEtaSeconds = firstBus.etaSeconds)` whenever `firstBus.etaSeconds <= 300` (`5 min`) or `(firstBus.stopsRemaining ?: Int.MAX_VALUE) <= 2`.
     - On the next successful poll (within `<= 10 min`), if a `PendingSlot` was active and either `firstBus == null` (`NO_ARRIVAL_INFO`) or `firstBus.etaSeconds >= pending.lastEtaSeconds + 90` (next vehicle took slot 1), record `ArrivalRecord(epochMs = (pending.lastSeenAt + pending.lastEtaSeconds * 1000L).coerceIn(pending.lastSeenAt, nowEpochMs))` if at least `180_000 ms` after `lastRecordedAtEpochMs`.

### 5.4 2-Week History Storage & Queries
- **Timezone Authority**: All calendar date keys (`YYYY-MM-DD`), Active Hours checks, 15-day pruning cutoffs, and time-of-day windows use **`ZoneId.of("Asia/Seoul")`** via an injected `java.time.Clock` (`Clock.system(ZoneId.of("Asia/Seoul"))` in production).
- **Persistence (`arrival_history.json`)**:
  - Dedicated DataStore file storing `Map<String /* PinnedKey.toStorageKey() */, Map<String /* YYYY-MM-DD */, List<Long /* epochMs */>>>` with timestamps sorted ascending per day bucket.
  - **15-Day Pruning**: On `onStart` and whenever a new `ArrivalRecord` is persisted on a new KST date, prune any `YYYY-MM-DD` key strictly older than `todayKst.minusDays(15)` (retaining `today` through `today - 15d`, guaranteeing complete `-7d` and `-14d` calendar days including cross-midnight lookbacks).
- **History Query Semantics**:
  - `getHistoricalArrivals(key: PinnedKey, weeksAgo: Int): List<ArrivalRecord>`: Requires `weeksAgo in 1..2`; returns all `ArrivalRecord`s on `todayKst.minusWeeks(weeksAgo.toLong())` in chronological order.
  - `getNearbyHistoricalArrivals(key: PinnedKey, aroundTimeOfDay: LocalTime, windowMinutes: Int = 60): HistoricalArrivalComparison`:
    - For `weeksAgo` in `1` and `2`, anchors `targetInstant = ZonedDateTime.of(todayKst.minusWeeks(weeksAgo), aroundTimeOfDay, ASIA_SEOUL).toInstant()` and collects records from `targetDate.minusDays(1)`, `targetDate`, and `targetDate.plusDays(1)` whose `epochMs` falls within `[targetEpochMs - windowMs, targetEpochMs + windowMs]` (seamless across `00:00 KST`), sorted chronologically.

### 5.5 Public Headless Service Interface

```kotlin
interface BusArrivalService {
    val pinnedRoutes: StateFlow<List<PinnedBusRoute>>
    val liveArrivals: StateFlow<Map<PinnedKey, PinnedArrivalState>>

    suspend fun getRegions(forceRefresh: Boolean = false): Result<List<TransitRegion>>
    suspend fun searchStops(region: TransitRegion, query: String): Result<List<BusStop>>
    suspend fun getRoutesAtStop(stop: BusStop): Result<List<BusRoute>>

    suspend fun pinRoute(stop: BusStop, route: BusRoute): PinnedBusRoute
    suspend fun unpinRoute(key: PinnedKey)
    suspend fun reorderPinnedRoutes(orderedKeys: List<PinnedKey>)

    suspend fun refreshNow()

    suspend fun getHistoricalArrivals(
        key: PinnedKey,
        weeksAgo: Int,
    ): List<ArrivalRecord>

    suspend fun getNearbyHistoricalArrivals(
        key: PinnedKey,
        aroundTimeOfDay: LocalTime,
        windowMinutes: Int = 60,
    ): HistoricalArrivalComparison
}
```

---

## 6. Verification Plan

1. **Deterministic JVM Unit Tests (`plugins/public_transit_times/src/test/...`)** using `MockWebServer`, `FakePluginHostContext`, and a controllable `Asia/Seoul` `Clock`:
   - **Transport & Key Normalization**: Raw decoded vs percent-encoded `serviceKey` single-encoding verification; `<OpenAPI_ServiceResponse>` XML and JSON gateway error mapping (`20`, `22`, `30`).
   - **Provider Deserialization**:
     - Seoul TOPIS: `itemList == null`, string-typed numbers, `"4"` empty code, virtual `arsId` (`"0"` / `"00000"`) filtering, `staOrd` loop-route disambiguation, 5-digit vs name search routing.
     - Gyeonggi GBIS v2: Polymorphic single-object vs array `busStationList` / `busRouteList` / `busArrivalList`, `mobileNo` trimming, `remainSeatCnt` (`-1 -> null`, `0 -> 0`, `15 -> 15`), `lowPlate == 2` double-decker flag, `predictTimeSec` vs `predictTime * 60` fallback.
     - National TAGO: Filtering out `11` (Seoul) and `31*` (Gyeonggi) from `getCtyCodeList`, 30-day city cache + offline fallback, `nodeid` vs `nodeId` parameter casing, polymorphic `items` (`""`, single object, array), numeric vs alphanumeric `routeno`.
   - **Polling & Lifecycle**:
     - Stop-level request batching (multiple pinned routes at 1 stop → 1 HTTP call).
     - `180s` default foreground interval, immediate wake refresh on `isHomeInteractive` `false → true` when `>= 30s` stale, and `180s` (`<= 6m` ETA) / `300s` (`> 6m` ETA or off-service) background Active Hours cadence (including overnight `start > end` windows via `PluginSettingItem.Time`).
     - Omitted route on successful GBIS/TAGO poll → `NO_ARRIVAL_INFO` vs failed poll → stale `latestArrival` + `lastError`.
     - Per-provider quota circuit-breaker (`returnReasonCode == 22`) pausing until `00:00 KST` without blocking other providers.
   - **Arrival Detection & 2-Week History**:
     - TOPIS & GBIS `vehId` tracking across `firstBus` and `secondBus` (`<= 300s` disappearance estimate, immediate at-stop commit, 16-ID deduplication ring).
     - TAGO `>= 90s` upward ETA jump / disappearance detection + `3-minute` cooldown.
     - `> 10-minute` outage gap reset (no fabricated arrival across outages).
     - 15-day KST pruning, unpin history retention, `onResetData()` full wipe, and cross-midnight `-7d` / `-14d` `getNearbyHistoricalArrivals` queries.
2. **Build & Release Gates (per `plugins/SKILLS.md`)**:
   - `./gradlew :plugins:public_transit_times:testDebugUnitTest`
   - `./gradlew assembleDebug` (run twice to verify Gradle Configuration Cache reuse)
   - `./gradlew assembleRelease` (verify `lintVitalRelease` and R8 serialization rules)
