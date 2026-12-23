# Bus arrival implementation plan

Jongwook Whangbo · 2026-12-20 · Approved for implementation

Use the [bus arrival specification](../specs/bus-arrival-system.md) for the public signatures, wire fields, settings keys and thresholds. Implement the following changes in dependency order. Each step includes its acceptance test. Keep the plugin runnable between steps by connecting it to the launcher last.

## Detailed implementation plan

### Four-phase delivery and user review

| Phase | Implementation steps | Evidence for review |
| --- | --- | --- |
| 1. Service contracts and storage | 1–2 | Plugin unit suite, serializer round trips, pin edits and persistence tests |
| 2. Provider integration | 3 | Local HTTP request assertions, all three adapters, discovery and error handling |
| 3. History and polling | 4–5 | Arrival inference, weekly comparisons, polling transitions, cancellation and race tests |
| 4. Launcher integration and release checks | 6 and final verification in section 9 | Full plugin suite, both debug builds, configuration cache, release checks and available device checks |

Sections 7 and 8 apply throughout. After each phase, report the changed files, behavior delivered, commands run, pass/fail/skip counts, outstanding risks and any checks that could not run. Stop for user review. Start the next phase only after explicit user approval. If revisions are requested, stay in the same phase, rerun affected checks and report again. After phase 4, wait for final review.

### Instructions for GPT-6 Sol

1. Read the repository AGENTS.md, [plugin guide](../../../SKILLS.md), [glossary](../../GLOSSARY.md), [provider decision](../adr/0001-three-regional-bus-providers.md), [background polling decision](../adr/0002-active-hours-background-polling.md) and [specification](../specs/bus-arrival-system.md). Use the graph to locate the entrypoint, its tests and the host contracts. Confirm lifecycle order, request construction and storage in source before editing.
2. Work only under `plugins/public_transit_times/`. Use the file list in steps 1–6. Leave the host, build conventions, shared dependencies, registry, manifest and screen layouts alone. Keep existing unrelated edits. Use synthetic keys and local fixtures. Never put a real credential in a fixture, command, diagnostic or URL in a report.
3. Implement in order and run the checkpoint for each step. Keep the old entrypoint working through step 5. Fix failures attributable to the change before moving on. Report a pre-existing failure with its task and relevant error. Do not weaken assertions, skip a failing suite or add dependencies to bypass it.
4. Apply recorded decisions and the exact public API in §5.5. Ask the author before changing a public signature, a persisted field or identifier, provider coverage, polling semantics or the module boundary. Provide the failing fixture or source reference with the question. Do not infer undocumented provider fields from an unrelated API version.
5. At handoff list changed files, test counts, build outcomes, configuration cache evidence, any checks that could not run and why. Distinguish simulated provider responses from live validation. No live key is required for automated acceptance.

**Existing behavior that affects the work**

| Existing behavior | Consequence for implementation |
| --- | --- |
| The current plugin offers 30 seconds and 1 minute. The new choices are 1, 3 and 5 minutes. | With no saved choice, use the new 3-minute default. Keep any supported saved choice. For a saved 30 seconds or another unsupported value, see the approved upgrade behavior in step 7. |
| Both secret stores apply `distinctUntilChanged` to a Boolean. Replacing key A with B leaves it true. | Check the normalized key before applying a quota pause, even if every provider is paused. Detect replacement at the next eligible check. The host offers no immediate replacement event. |
| The host calls `onStop()` before cancelling the scope. Cached stores outlive that scope. | Invalidate the active run synchronously. Reject late results before publication and inside store updates. Reuse the host’s store handles across restarts. |
| The fake host stores typed values in memory without calling serializers. | Test each serializer against bytes as well as exercising store operations through the fake host. |

**File locations**

All paths below are relative to [the plugin](../../). Kotlin filenames refer to the following directories unless otherwise indicated.

- **Main** — `src/main/java/com/jwwhangbo/tossfront_custom_launcher/plugins/public_transit_times/`
- **Test** — `src/test/java/com/jwwhangbo/tossfront_custom_launcher/plugins/public_transit_times/`

Files marked **modify** already exist. Create the remaining files. No production files need deletion. The host creates the three DataStore files on the device at runtime.

### Phase 1. Service contracts and storage

#### 1. Establish the service boundary and test harness

- **Modify** [build.gradle.kts](../../build.gradle.kts). Add only `libs.okhttp.mockwebserver` to test dependencies. The convention plugin already supplies serialization, JUnit and coroutine tests. The plugin API exports OkHttp and DataStore.
- **Main · BusModels.kt** — Define the types from §3, including the route category enum referenced there. Keep provider identifiers as strings to preserve leading zeros. Construct keys from region key, stop ID, route ID and optional sequence in one place. Serialize only durable models. Exclude live predictions, errors and credentials from all stores.
- **Main · BusArrivalService.kt** — Declare the two read-only flows and suspend operations from §5.5. Kotlin’s failed Result requires a Throwable. Wrap the typed BusApiError in a BusApiException for discovery failures and expose the original typed error in live state. Propagate coroutine cancellation unchanged.
- **Test · BusTestFixture.kt** — Supply FakePluginHostContext, a KST Clock backed by the coroutine test scheduler with an adjustable offset for sleep, and MockWebServer. Use the host builder for every client. Close servers and cancel test jobs after each test.

**Test wiring** — Give the fixture a fake logger that records warnings and a host client whose test interceptor redirects each known provider host to the local server while preserving the original path and encoded query. Fail unexpected hosts locally. Use this path for no-argument entrypoint tests so no test can reach a production service. Advance the scheduler and injected clock together except when simulating sleep. Use explicit response barriers for late results instead of timing assertions against real network latency.

**Check** — Compile the plugin unit tests with the existing entrypoint unchanged. Construct two visits of one loop route and verify distinct storage keys in the pin tests below.

**Component contracts** — Names below identify Kotlin declarations in the listed files. Use the model names and field types in §3. Operations that access disk or network suspend. The public service is the only consumer-facing entry point.

| File or declaration | Dependencies and inputs | Return value and responsibility |
| --- | --- | --- |
| BusModels.kt | BusStop, BusRoute, PinnedKey | Derive the full key from regionKey, stopId, routeId and nullable stopSequence. Keep the §3 storage string stable. |
| BusArrivalService.kt | Callers supply regions, stops, keys and query times per §5.5 | Expose StateFlow of the ordered pin list and StateFlow of the map from PinnedKey to PinnedArrivalState. Both start empty. Discovery returns Result lists. Pin returns the committed pin. Unpin, reorder and refresh return Unit. Historical reads return records or a comparison. |
| TransitStores.kt | PluginHostContext and the three serializers | Return typed DataStore handles for pins, history and city cache. Do no synchronous reads. |
| PinnedRoutes.kt | Pin store and Clock | Observe committed ordered lists. Upsert a stop/route pair and return its stored pin. Remove by key and reorder by key list. Never acquire a second store instance. |
| BusTransport.kt | Host client, secret store, provider identity, operation path and parameter pairs | Execute a cancellable request. Return a validated JSON envelope or a typed failure. Never return credentials to callers. |
| BusProvider.kt | Region, trimmed search text or BusStop | Search returns a list of BusStop. Route listing returns a list of BusRoute. Polling returns a complete list of rows containing route ID, sequence, service status, message and up to two ApproachingBus values. An empty success is meaningful. |
| TopisProvider.kt, GbisProvider.kt, TagoProvider.kt | BusTransport and the provider-specific response decoder | Implement the three BusProvider operations. Only TagoProvider exposes the city list operation returning TagoCity values. Providers never modify pins or history. |
| BusDiscovery.kt | Providers, city store and Clock | Implement getRegions, searchStops and getRoutesAtStop. Translate transport failures at the service boundary. No polling side effects from a TOPIS lookup. |
| ArrivalTracker.kt | Full pin key, successful LiveBusArrival, prior tracking state | Produce updated pending and deduplication state plus zero or more ArrivalRecord values. No network, disk or implicit clock reads. |
| ArrivalHistory.kt | History store, Clock, records grouped by key | Append and prune atomically per stop batch. Expose the two §5.5 queries and startup pruning. Read one consistent snapshot for both weekly windows. |
| ProviderQuota.kt | Provider, clock, key version and gateway outcome | Return a pause deadline or permission to proceed. Register a code 22 once per pause. Clear expired or obsolete pauses. |
| PollingCoordinator.kt | Current run, settings, pins, clock, quota, interaction and request events | Compute eligible stop keys and the earliest next wake. Own request handles and deadlines. Deliver tagged outcomes to the service. |
| DefaultBusArrivalService.kt | Stores, providers, discovery, coordinator, tracker and history | Implement BusArrivalService. Own the published flows. Match completed snapshots against current pins and apply accepted transitions. Expose internal start(scope), stop() and reset() lifecycle operations. |
| PluginEntrypoint.kt | Host context and the host-supplied plugin scope | Construct one service during initialize. Delegate each lifecycle call and declare settings. Preserve the public no-argument constructor. |

#### 2. Make pin and cache writes safe before adding network traffic

Use the launcher's existing [PluginHostContext.dataStore](../../../../plugin-api/src/main/java/com/jwwhangbo/tossfront_custom_launcher/plugin/api/PluginHostContext.kt#L31) for pins, history and the city cache. The plugin supplies a simple filename and a serializer. The [host](../../../../app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/plugin/PluginRuntimeManager.kt#L604) creates and caches an AndroidX DataStore for each plugin ID and filename, manages disk writes and resets the store when the user clears plugin data.

For example, the plugin reads an ordered list of pinned routes through DataStore and changes it with `updateData`. JSON is how the serializer represents that list on disk. The host resolves `pinned_bus_routes.json` to `files/datastore/plugins/public_transit_times/pinned_bus_routes.json` inside app-private storage. Do not open files directly or instantiate a second DataStore. Keep preferences in host settings and the service key in the host secret store.

- **Main · TransitStores.kt** — Bind exactly one host handle per filename from §4.2. Implement UTF-8 JSON serializers for the ordered pin list, history map and timestamped TAGO city list. Supply empty defaults, ignore unknown fields and signal malformed documents with DataStore CorruptionException so the host can recover. Let I/O failures propagate.
- **Main · PinnedRoutes.kt** — Perform each edit inside updateData using the current stored list. On duplicate pin, preserve index and original pin time while refreshing metadata. Validate that reordering supplies each current key exactly once before changing anything. On unpin, remove live state and pending observations for that key. Leave historical buckets intact.
- **Test · TransitStoresTest.kt** — Round-trip all three serializers with Korean names, leading zeros, nullable sequence and an unknown field. Check malformed JSON, duplicate pin, two loop visits, invalid reorder with no partial write, and reopening the same fake host after a stop.

| Runtime file | Initial value and update rule | Owner |
| --- | --- | --- |
| `pinned_bus_routes.json` | Empty ordered list. Index by the canonical region, stop, route and optional sequence key. Publish only committed edits. | PinnedRoutes |
| `arrival_history.json` | Empty map. Nest KST ISO dates under the canonical key and keep each list of epoch milliseconds in ascending order. | ArrivalHistory |
| `tago_cities_cache.json` | No fetch timestamp and an empty city list. Replace the timestamp and filtered list together after a successful fetch. | BusDiscovery |

**Mutation checks** — Seed B’s history directly in the store for this step. Fail a pin write and verify the stored list stays unchanged. Check the corresponding flow and refresh schedule in step 5. Repeat pinning concurrently against a real temporary DataStore in TransitStoresTest. The in-memory fake performs a read followed by a write and cannot establish atomicity. Close the test store before reopening its temporary file.

**Check** — Pin A and B, reorder to B/A, update A, then unpin B. Reopening must return only the updated A. A history lookup for B must still work.

### Phase 2. Provider integration

#### 3. Implement one request path and three provider adapters

- **Main · BusTransport.kt** — Build cancellable OkHttp calls, close every response, and cancel the call when its coroutine is cancelled. Trim and normalize the service key once per read, then use addQueryParameter exactly once. Inspect the body for gateway XML before decoding JSON, including error responses. Apply §2.3’s code table. Treat unrecognized error bodies and malformed envelopes as failures. Never log full URLs, response bodies or key material. The specified TOPIS endpoint sends the shared key over plain HTTP. Flag this exposure for release review.
- **Main · BusProvider.kt** — Define internal operations for stop search, routes at a stop and a full stop snapshot. Return route rows with nullable sequence, status and two bus slots. Keep matching against user pins outside the adapters. Share the object/array/null list decoder across GBIS and TAGO.
- **Main · TopisProvider.kt** — Reuse the UID response mapper for route listing, numeric lookup and polling. Merge the five-digit lookup with name search by arsId, excluding virtual IDs. Parse string flags, sequence and both vehicle slots. Resolve terminal status text before interpreting zero ETA. Treat header 4 as empty. Keep uncertain crowding fields nullable.
- **Main · GbisProvider.kt** — Use the station v2 endpoints for search and routes and arrival v2 for polling. Handle all three list shapes. Keep station ID separate from trimmed mobile number. Map seconds before minutes, preserve zero seats, and distinguish low-floor and double-decker vehicles in both slots.
- **Main · TagoProvider.kt** — Fetch cities and exclude 11 and 31-prefixed codes. Dispatch numeric searches to nodeNo. Use nodeid for routes and nodeId for arrivals. Request 50 search rows and 100 route or arrival rows. Group by route ID before sorting by ETA and taking two vehicles. Do not invent vehicle IDs.
- **Main · BusDiscovery.kt** — Short-circuit blank searches before key access. Prepend Seoul and Gyeonggi once. Sort filtered cities by name, read the 30-day cache unless forced or expired, and write only successful refreshes. Reuse stale cities on network failure. If a network failure occurs with no cache, return Seoul and Gyeonggi and warn once for that failed lookup. Never cache this partial result.
- **Test · BusTransportTest.kt** — Compare recorded query strings for raw and encoded keys with plus, slash and padding. Exercise missing keys, XML codes 12/20/22/30/31/32, unknown XML, bad JSON, cancellation and redacted diagnostics.
- **Test · TopisProviderTest.kt** — Use inline fixtures to verify UID/name merging and loop sequences so a return trip cannot overwrite its outbound prediction.
- **Test · GbisProviderTest.kt** — Cover each v2 list shape and both vehicle slots so an unsupported seat count cannot look like a full bus.
- **Test · TagoProviderTest.kt** — Verify request casing and grouping with mixed route IDs so the second bus cannot come from a different route. Include valid empty and malformed envelopes in all three adapter suites.
- **Test · BusDiscoveryTest.kt** — Verify blank searches make no requests, cached reads at 30 days minus one millisecond, expiry at 30 days, forced refresh, offline fallback and denied subscriptions.

**Recorded requests** — Use the base paths and format parameters in [§2.1](../specs/bus-arrival-system.md). Assert the exact operation and parameters in addition to the decoded result.

| Adapter | Search | Route listing and polling | Key fixture assertions |
| --- | --- | --- | --- |
| TOPIS | getStationByName with stSrch. Also call getStationByUid with arsId for five digits other than 00000. | Reuse getStationByUid for each operation. Read staOrd for loop visits. | Discard blank, 0 and 00000 stop IDs. Merge duplicate search hits. Map 운행종료 and 출발대기 without creating a bus. Accept 곧 도착 and isArrive. Ignore zero vehicle IDs. |
| GBIS v2 | getBusStationListv2 with keyword | getBusStationViaRouteListv2 and getBusArrivalListv2 with stationId | Exercise missing, single and multiple rows for every operation. Trim mobileNo, parse staOrder, map result 4 to empty and test seats −1, 0 and 15. Check lowPlate 2, stateCd 1 and seconds fallback independently for each slot. |
| TAGO | getCtyCodeList, then getSttnNoList with cityCode and exactly one of nodeNo or nodeNm | getSttnThrghRouteList and getSttnAcctoArvlPrearngeInfoList with cityCode and the operation-specific ID spelling | Check empty string, null, object and array forms. Mix numeric and alphanumeric route numbers, interleave routes, and supply three unsorted vehicles on one route. Verify zero previous stops means at-stop. |

**Provider field mapping** — Apply the suffix N separately to slots 1 and 2. A dash means the provider cannot supply the value. Preserve null for unavailable optional data. Use the [local response examples](../research/bus-public-api.md) for TOPIS and TAGO. The [GBIS arrival listing](https://www.data.go.kr/data/15080346/openapi.do) documents the request and envelope. Treat nested GBIS fields below as spec-based fixture expectations until confirmed with sanitized v2 data.

| Target | TOPIS | GBIS v2 | TAGO |
| --- | --- | --- | --- |
| Region key | SEOUL | GYEONGGI | TAGO followed by a colon and citycode. Display cityname. |
| Stop ID / display number | arsId for both | stationId / trimmed mobileNo, blank becomes null | nodeid / optional nodeno |
| Name / district / internal ID | stNm / — / stId | stationName / regionName / — | nodenm / — / — |
| Route ID / number | busRouteId / rtNm | routeId / routeName | routeid / routeno |
| Direction / sequence | adirection / staOrd | routeDestName / staOrder | endnodenm / — |
| Category | routeType codes 1, 2, 3, 4, 6, 15 map to AIRPORT, TOWN, TRUNK, BRANCH, EXPRESS, NIGHT | Use verified route type labels only | routetp label |
| ETA in seconds | traTimeN | Positive predictTimeSecN, otherwise predictTimeN × 60 | arrtime |
| Stops remaining | Numeric count inside the Korean bracketed stop message in arrmsgN when present | locationNoN | arrprevstationcnt |
| Seats / plate | — / — | Positive remainSeatCntN, plus 0 on seat-reporting routeTypeCd (11, 12, 14, 16, 17, 21, 22) or untyped rows without crowding / plateNoN | — / — |
| Vehicle ID | vehIdN excluding blank or zero | vehIdN excluding blank or zero | — |
| Crowding | When rerdie_DivN is 4, reride_NumN values 3 through 6 map in order to LOW, NORMAL, CROWDED, VERY_CROWDED | crowdedN levels 1 through 4 in the same order | — |
| Low floor / double deck | busTypeN equals 1 / false | lowPlateN equals 1 / equals 2 | vehicletp equals 저상버스 / false |
| Last bus / at stop | isLastN equals 1 / No positive stop count and either 곧 도착 or isArriveN equals 1 with zero stops or zero ETA | — / stateCdN equals 1 and locationNoN equals 0 | — / arrprevstationcnt equals 0 |

Normalize numeric or string IDs by reading primitive text. Do not drop leading zeros. Map 간선버스, 지선버스, 급행버스, 마을버스, 공항버스, 심야버스 and 일반버스 to TRUNK, BRANCH, EXPRESS, TOWN, AIRPORT, NIGHT and REGULAR respectively. Use OTHER for unmapped categories. Keep uncertain optional data null. Do not guess an ETA from status text. TOPIS terminal messages map to SERVICE_ENDED or WAITING_AT_TERMINUS before interpreting zero placeholders. A usable approaching slot yields RUNNING. A successful stop with no matching row yields NO_ARRIVAL_INFO with both slots null.

**Author decision — reject a malformed stop snapshot.** Validate the entire stop before matching or tracking any pins. Missing route identity, an unusable required ETA on a populated approaching slot, or an invalid list structure fails the whole stop with ProviderError. Optional seat, crowding, sequence and vehicle fields may be absent. A documented no-data code or empty list remains a success. Preserve every pin’s previous prediction and fetch time on failure, clear refreshing for that request and leave the last successful tracking snapshot unchanged. Other stops still commit.

**Error boundary** — Check XML after trimming leading whitespace. Map 30/31/32 to InvalidApiKey, 12/20 to ServiceAccessDenied and 22 to QuotaExceeded. Preserve other codes as ProviderError with sanitized text. Propagate a failed stop request as a failure for the whole stop. Never convert an unparseable payload into an empty successful observation. Test that blank search bypasses key lookup and that an absent key blocks actual network access.

**Check** — Run each adapter against MockWebServer without credentials or internet access. Require different outcomes for a valid empty payload and a malformed response.

### Phase 3. History and polling

#### 4. Derive history from successful observations

- **Main · ArrivalTracker.kt** — Convert successive successful predictions into estimated records using the transition order below. Keep all pending observations and deduplication state in memory.
- **Main · ArrivalHistory.kt** — Batch records from a stop into one updateData operation. Bucket each record by its estimated KST date, including estimates before midnight committed after midnight. Sort affected lists, prune empty map entries and remove dates strictly before today minus 15 days at startup and on date rollover. Validate weeksAgo, read adjacent dates for nearby queries, filter by inclusive bounds and return sorted results.
- **Test · ArrivalTrackerTest.kt** — Cover movement between slots, missing IDs, repeated at-stop reports, a previously near bus moving beyond five minutes, ring eviction, TAGO jumps of 89/90 seconds, cooldown boundaries, and gaps of 600/601 seconds.
- **Test · ArrivalHistoryTest.kt** — Freeze time at 00:10 KST. For a ±60-minute window two weeks ago, include 23:10 on day −15 and 01:10 on day −14. Exclude records one millisecond outside either edge. Verify day −16 is pruned, both weekly queries work and unpinning preserves records.

**Transition order for ArrivalTracker.kt** — Use the successful fetch timestamp for every slot in one snapshot. Maintain separate state for each full pin key.

1. Compare against the previous successful observation. After more than 600 seconds, discard pending candidates before processing the new snapshot. A failed request never advances this timestamp.
2. For TOPIS and GBIS, match both slots by nonzero vehicle ID. Ignore IDs already in the recorded ring. If a bus is at the stop or its ETA is ≤30 seconds, record the current fetch time immediately. Otherwise start a candidate at ≤300 seconds. Update a tracked vehicle even if its ETA rises above 300 seconds. When it disappears from both slots, estimate the arrival using step 4 if its last ETA was ≤300 seconds. Otherwise discard it without recording. Remove committed candidates immediately and use a FIFO of the last 16 recorded IDs per pin.
3. For TAGO, prioritize an immediate at-stop or ≤30-second observation. Apply the 180-second cooldown to both immediate and estimated records. Otherwise evaluate disappearance or an increase of at least 90 seconds against the previous first slot. Seed the next candidate when the new first bus is within 300 seconds or two stops. An immediate commit clears the candidate. Never count the same transition twice.
4. For disappearance or replacement, add the last ETA in milliseconds to the last sighting and clamp the result between that sighting and the current fetch. For TAGO compare this result with the last committed record, including equality at 180,000 milliseconds.
5. In ArrivalHistory.kt derive today from the injected clock in Asia/Seoul. Use the observation’s estimated date for storage. At startup and on the first write of each new KST date, remove only dates strictly before today minus 15 days. Reject week offsets outside 1 and 2. For each nearby query read the three adjacent buckets around the requested weekday, then filter by the inclusive window, defaulting to 60 minutes on either side.

**Check** — Observe vehicle A at 08:00 with 120 seconds remaining. At 08:03 a successful empty snapshot should produce one 08:02 estimate. A timeout at 08:03 must produce none. If the next success is at 08:11, the gap must prevent a retrospective estimate.

#### 5. Coordinate polling and commit results once per stop

- **Main · PollingCoordinator.kt** — Combine pin membership, Home interaction, settings, secret presence and manual refresh events in the current plugin scope. Maintain one due time and at most one active request per region key and stop ID. Reordering alone must not trigger a fetch. Recompute the next deadline from the clock after every wake or input change. Skip missed intervals after sleep. Use the following transition rules.
- **Main · ProviderQuota.kt** — Keep one pause deadline per provider, including a shared TAGO pause across cities. On code 22 set the next KST midnight and warn once per pause. Recheck the current key before suppressing traffic. Compare an in-memory fingerprint of the normalized key and discard old pauses on change. Keep a local check scheduled at the normal eligible cadence even when all providers are paused. Send no HTTP requests during that pause.
- **Main · DefaultBusArrivalService.kt** — Connect discovery, pins, history and polling to the public contract. Serialize state changes while allowing independent stop requests to finish in any order. Tag requests with the current lifecycle run, credential version and pin membership at dispatch. Ignore results from superseded runs, replaced keys and removed or re-added pins. Route state changes through the coordinator’s event loop. Keep I/O in child jobs. Cancel a stop request when its last pin disappears.

**Author decision — one event loop per active run.** Put the loop in PollingCoordinator.kt. Start it in the host’s fresh pluginScope. Forward settings, pin commits, interaction, clock deadlines, manual commands and job results as typed events. The loop applies one event at a time and never awaits HTTP, secret reads, DataStore or a job it must process to completion.

| Mutable state | Writer | Invariant |
| --- | --- | --- |
| Run validity | Entrypoint lifecycle via the service | On stop, invalidate the run synchronously before returning to the host. All publishers must pass the same run guard. Do not depend on the loop consuming a final event. |
| Current pins, per-pin membership versions and published flows | Service routines invoked by the loop | Publish committed changes only. Removing then re-adding a key creates a new membership version. Reordering or updating metadata preserves membership. |
| Pending observations and deduplication state | Tracker invoked by the loop | Only accepted successful observations advance tracking. Never infer from a stale, failed or cancelled request. |
| Per-stop deadline, current request and waiting refresh callers | Coordinator loop | One current request token per stop. Superseded HTTP calls can finish physically but cannot publish. |
| Credential version and provider pause | ProviderQuota invoked by the loop | Compare only the current credential version. Never apply a stale key’s errors to a replacement key. |
| Durable data | Child jobs using host DataStore.updateData | Serialize pin edits in submitted order. Use the value inside each update to avoid overwriting concurrent changes. Post completion or failure to the loop. Never write an old in-memory copy over the whole store. |

**Request lifetime**

1. At dispatch capture run identity, credential version, region key, stop ID, monotonically increasing request number and the current pin membership versions. Mark only participating pins refreshing.
2. Child jobs read credentials, perform cancellable I/O and return immutable outcomes. Cancel the underlying OkHttp call on coroutine cancellation. Close responses even when their token is obsolete. Keep a failure local to its own stop. Do not wrap cancellation in a provider error.
3. Before accepting a completion, validate run, key version and request number. Then filter the captured pins by current membership version. A late result cannot clear another call’s refreshing flag. Removing the last pin invalidates the token before cancelling the job.
4. Apply a validated stop result in one loop turn. Update the live map once per stop and pass only accepted snapshots to tracking. Send history batches to a separate writer in accepted order. A completed observation accepted before unpin remains part of retained history. Recheck run identity inside pending writes so reset cannot be undone.
5. Manual refresh invalidates the token before cancelling the earlier job. Dispatch its replacement without joining the old job. An old cancellation handler cannot report an error or clear the new token. A stop invalidates all pending tokens and cancels pending work. On reset also clear stored in-memory references to credentials, timers, pins, snapshots and quota state.

**Polling state machine** — Derive the mode from current inputs on each event. Evaluate the following rows in order. A provider pause applies only to that provider. Manual refresh uses the separate rules below.

| State | Entry condition | Exit or next wake |
| --- | --- | --- |
| Stopped | No valid active run | A fresh onStart creates a new loop. |
| Idle | Pins have not loaded or there are none | First committed nonempty pin list. No periodic network timer. |
| Missing key | Nonempty pins and no usable secret | Publish MissingApiKey. React to secret presence or manual recheck. |
| Foreground | Home interactive | Use the selected interval regardless of background settings. Re-evaluate on interaction or configuration changes. |
| Background disabled | Home inactive and switch off or start equals end | Wait for interaction, enabled state or hours change. |
| Outside hours | Home inactive and outside a configured window | Wait for the next KST start or an input change. |
| Background active | Home inactive and inside the enabled window | Wake at the earlier of the next stop deadline and window end. Include the next eligible quota recovery or key check. |

A clock wake recomputes eligibility using the current KST date and time. Never issue one call for each missed interval. Replacing a timer invalidates its previous wake token. A settings edit reschedules from the last relevant attempt and never creates another loop. Changing pin order alone leaves deadlines intact. A normal timer skips a busy stop. At midnight release expired pauses and re-evaluate the schedule before sending traffic.

| Trigger | Work to schedule |
| --- | --- |
| No pins or missing key | Stay idle. Report MissingApiKey for affected pins. Resume on an input change. |
| Interactive startup or wake | If any stop is unfetched or at least 30 seconds old, refresh eligible stops immediately. Otherwise start the selected interval. |
| Manual refresh | Invalidate each eligible stop’s current request, cancel its HTTP call and start a fresh request immediately. Reset its periodic deadline. A paused provider stays paused. |
| Background during active hours | Issue the first eligible request immediately for an unattempted stop. Then schedule each stop at 180 seconds for unseen data or an ETA ≤360 seconds, otherwise 300 seconds. Track attempt time separately so failed requests cannot cause immediate retries. |
| Disabled background or equal start and end | Suspend automatic background work until inputs change. |
| Outside active hours | Wait for the next KST start or an input change. Include the start and exclude the end, including across midnight. |

Apply each completed response to the still-pinned routes of that stop. Prefer a matching sequence. Never match two different known sequences. Fall back to route ID when sequence data is unavailable. On success, clear lastError for every matched or omitted pin and publish explicit NO_ARRIVAL_INFO for omitted routes and pass the resulting snapshot to the tracker. On error, retain the last successful value and timestamp, publish the typed failure and skip tracking. Clear refreshing flags on every exit without clearing a newer request’s flags. Keep history write errors separate from transport failures.

- **Test · PollingCoordinatorTest.kt** — Advance virtual time across 29,999/30,000 ms wake age, 360/361-second ETAs, overnight hours, equal hours, cleared times, manual timer reset and sleep drift. Pause all providers, replace a nonempty key without a Boolean emission and verify recovery on the next check. Exercise midnight reset and one warning per provider.
- **Test · BusArrivalServiceTest.kt** — Pin two routes at one stop and a third on another provider. Hold the first response while unpinning one route. Verify one call per stop in that round, no resurrected pin and independent success on the second provider. Test manual cancellation separately. Repeat with an omitted route, a timeout, a sequence mismatch and a late result after reset.

**Transition tests** — Test successful responses at the boundaries as well as requests. With Home interactive and a 180-second interval, advancing the clock by ten minutes should produce one due round. A switch to background outside hours prevents the next timer. Waking with data aged 29,999 milliseconds schedules the interval only. At exactly 30,000 milliseconds refresh immediately. Switch off background polling during a pending timer and advance through the deadline to prove no request occurs. Change the selected interval from 300 to 60 seconds after 90 seconds elapsed and assert just one due round. Verify key rotation while a provider is paused with the fake secret store’s unchanged presence Boolean.

**Scheduler checks** — Evaluate the active interval in Asia/Seoul. For daytime hours require both the start and end bounds. For overnight hours accept either the period from start to midnight or midnight up to the end. When enabled with no approaching service, use 300 seconds. A newly added unfetched pin makes its stop eligible for the faster background cadence. Recalculate due times on edits to hours, interval or enabled state without duplicating collectors. On wake after a long sleep run each due stop once.

**Race tests** — Hold a response across each event below in BusArrivalServiceTest. Check flows and stored records after releasing the response.

| Event during the request | Required outcome |
| --- | --- |
| Pin removed and immediately added with the same key | The old observation cannot initialize the new pin or write an arrival for it. |
| Key A replaced by key B while A returns code 22 | Recheck the credential version before applying the pause. A late response for A cannot pause B. |
| Manual refresh coincides with a timer | If both are pending, dispatch only the manual request. If the timer already dispatched, cancel it and dispatch a replacement. The next automatic request waits a full interval. |
| One provider exhausts its quota | Suppress further requests for that provider, including manual refresh, while other providers finish. Emit a single warning even for simultaneous failures. |
| Reset while a history update is waiting | Validate the run inside the update. Once the host resets stores, no old job can repopulate them. |

**Check** — Simulate three continuously near stops on one provider for 17 active hours. At 180 seconds each, that is about 1,020 requests before searches or manual refreshes. The [background polling decision](../adr/0002-active-hours-background-polling.md) cites a 1,000-call development allowance. Verify code 22 stops further calls to that provider. The cadence alone cannot guarantee staying below the allowance.

**Error and recovery checks** — Exercise these outcomes independently in BusArrivalServiceTest. Use a failing store double for write failures and a controlled call for cancellation.

| Condition | Observable result | Next action |
| --- | --- | --- |
| Missing key | No request. MissingApiKey on affected pins. | Wait for a usable key. |
| Network timeout or invalid payload | Preserve the last value, timestamp and tracking state. Publish NetworkError or ProviderError. | Use the next eligible deadline. No immediate retry loop. |
| Key rejected or dataset denied | Expose InvalidApiKey or ServiceAccessDenied with the provider context where defined. | Keep other providers independent. Do not convert the error to quota code 22. |
| Code 22 | Keep the previous arrival and expose QuotaExceeded with the KST deadline. | Resume only after key replacement or midnight, subject to current eligibility. |
| Cancellation or superseded completion | No provider error, history or quota side effect. | Only the current request may clean up its own flags. |
| Failed pin write | No new pin list or schedule. Propagate the failure to the caller. | A subsequent edit starts from the committed store value. |
| Failed history write | The live prediction remains valid. Do not mislabel the provider or signal a successful write. | Log one sanitized warning per failed batch and discard it. Keep the tracker advanced so no later poll retries the lost record. |

### Phase 4. Launcher integration and release checks

#### 6. Replace the skeleton polling flag and connect settings

- **Modify** [PluginEntrypoint.kt](../../src/main/java/com/jwwhangbo/tossfront_custom_launcher/plugins/public_transit_times/PluginEntrypoint.kt). Keep its public no-argument constructor and descriptor ID. Replace the interaction mirror and isPollingActive flag with the service. Bind handles and the client synchronously in initialize without reading files. Start pruning, pin collection and coordination under the fresh scope in onStart. Invalidate the run, release timers and clear refreshing flags in onStop. Clear all in-memory state on reset. Let the host wipe secrets and reset cached stores. Do not recreate DataStores or close the shared connection pool.
- In the same file, replace the display toggles and 30-second option with the §4.1 schema. Use a shared interval parser for Home and the coordinator. Pass the two KST defaults to localTimeFlow. Keep the stops destination and both placeholder navigation paths working without starting jobs from Compose.
- **Modify** [strings.xml](../../src/main/res/values/strings.xml). Replace obsolete subway and interval copy with Korean labels for the bus service, 15- and 30-second choices, 1-, 3- and 5-minute choices, background polling, KST start/end times and pinned routes. Retain the public_transit_times_ resource prefix. Avoid promising working stop management while the screen is a placeholder.
- **Modify** [PublicTransitTimesPluginTest.kt](../../src/test/java/com/jwwhangbo/tossfront_custom_launcher/plugins/public_transit_times/PublicTransitTimesPluginTest.kt). Replace assertions for the old toggles, 30/60 choices and Boolean mirror. Assert schema order, resource-backed labels, defaults and destination. Exercise legacy values, initialization without requests, stop followed by scope cancellation, restart with a fresh scope and reset. Simulate host store and secret clearing before onResetData because FakePluginHostContext does not run the host lifecycle.

**Settings assertions** — In PublicTransitTimesPluginTest compare the full ordered schema against the following rows. Preserve the stops destination and remove all references to the old display keys and deleted resources in the same change.

| Section ID | Items in order | Effective defaults |
| --- | --- | --- |
| api | SecretText `transit_api_key`, SingleSelect `refresh_interval_sec` | No secret, options 15 / 30 / 60 / 180 / 300 with 180 selected |
| history | Toggle `background_polling_enabled`, Time `active_hours_start`, Time `active_hours_end` | Enabled, 06:00 and 23:00 KST in 24-hour format. Cleared values use the same defaults. |
| stops | NavigationRow `manage_stops` | Destination `stops` |

**Reset sequence** — Mirror the host in the fixture. Call onStop, cancel the old scope, wipe fake secrets, restore each cached store’s default, restore the settings defaults, invoke onResetData and start a fresh scope only if previously enabled. Assert that an old response cannot set isRefreshing or repopulate a flow. Verify the disabled case starts no jobs.

**Check** — Enable, disable and enable again with the same host. Verify one polling loop and preserved pins. Repeat with a reset and confirm empty pins, history, city cache, live state and no requests until credentials and pins exist again.

### 7. Approved decisions

**Confirmed** — Use the single event loop in step 5 and run network and disk operations in separate jobs. Reject a malformed arrival snapshot for the entire stop as described in step 3.

**Author decision — first background fetch.** Dispatch immediately on first eligibility, including a new stop added during active hours. After an unsuccessful attempt, use the 180-second interval for unseen data. Never treat a failed attempt as permission for another immediate fetch.

**Author decision — history write failure.** Log once and drop the failed batch. Keep the live update and advanced deduplication state. Accept a permanent gap. Do not retain a retry queue. Lifecycle cancellation is not a write failure.

**Author decision — manual refresh.** Cancel and restart for every accepted manual request, including repeated taps. A cancelled call may still consume quota. A timer never preempts a manual request.

**Author decision — offline first use.** If TAGO is unreachable and no cached cities exist, getRegions returns success containing Seoul followed by Gyeonggi. Log a sanitized warning. Keep authentication and subscription errors visible. Never replace a real cached list with the partial result.

**Approved integration rules**

- Wrap typed discovery errors in BusApiException to preserve the specified Result signatures.
- **Upgrade behavior.** The [host loads saved choices over defaults](../../../../app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/plugin/PluginRuntimeManager.kt#L220). A user who never saved a choice gets the new 3-minute default automatically. If the host returns a saved 30 seconds or another unsupported value, use 3 minutes for polling and the Home subtitle. The plugin can only read this preference. The [host settings screen](../../../../app/src/main/java/com/jwwhangbo/tossfront_custom_launcher/ui/screens/settings/PluginSettingsScreen.kt#L758) will show no option selected until the user chooses a supported interval. Verify this case separately from a fresh install.
- Reject invalid reorder lists atomically. The public signature does not specify partial reorder behavior.
- Key replacement takes effect at the next eligible check or manual refresh. Immediate notification would require host support beyond this plugin.

Background polling remains best effort under [ADR 0002](../adr/0002-active-hours-background-polling.md), the plugin-specific exception to the [general guide](../../../SKILLS.md). Do not wake the device to fill history gaps.

### 8. Acceptance scenarios and implementation checkpoints

Turn each row into a named JVM test in the indicated suite. Use a fixed KST date, virtual time and explicit completion barriers. Assert intermediate states, the final state, request counts and any persisted records. Do not rely on a sleep or the order in which independent HTTP requests reach the server.

| Suite | Arrange and act | Required assertions |
| --- | --- | --- |
| BusTransportTest | Supply `a+b/c=` and `a%2Bb%2Fc%3D` in separate requests | The server decodes both to the same value. Each URL has one serviceKey and no double encoding. No logger entry contains either form. |
| BusDiscoveryTest | Start without a cache. Fail the city request with a timeout. Retry successfully with Seoul, a Gyeonggi municipality and one other city. | First call succeeds with Seoul and Gyeonggi, one warning and no stored cache. Second call reaches TAGO and appends only the other city. |
| TopisProviderTest | Search 01234. UID and name return the same stop. Also return virtual stop 00000. Supply route R twice with sequences 4 and 17. | Two search calls, one valid stop with leading zero preserved, two distinguishable route visits. |
| GbisProviderTest | First slot has 61 seconds, 5 minutes, 0 seats and lowPlate 2. Second has 0 seconds, 4 minutes and −1 seats. | ETAs 61 and 240. First is full and double-decker. Second has unknown seats. |
| TagoProviderTest | Receive A at 330, B at 20, A at 60 and A at 120 seconds | A has 60 and 120. B has 20 and no second bus. No cross-route pairing. |
| BusArrivalServiceTest | At 08:00 two pins have predictions. At 08:03 one valid row changes and another lacks a route ID. A second stop succeeds. | First stop retains both 08:00 values with errors, emits no history and clears refreshing. Second stop advances to 08:03. Repeat with a valid omission and assert only the missing route clears. |
| BusArrivalServiceTest | Dispatch call A, hold it, then request manual refresh B. Deliver A’s completion and cleanup after B starts. Repeat with A completing after B. | A receives cancellation. B starts without waiting for A. Only B can clear its refreshing flag, update flows, advance tracking or trip quota. Two dispatches total. |
| PollingCoordinatorTest | Start inactive at 05:59:59 KST with two unattempted stops. At 06:00 one returns ETA 360 and the other ETA 361. | No early calls. One request per stop at 06:00. Only the first runs at 06:03. The second next runs at 06:05. In a separate trial make the first request fail and assert no retry before 06:03. |
| PollingCoordinatorTest | Active hours 22:00–02:00. Evaluate 21:59, 22:00, 01:59 and 02:00. Then set equal endpoints. | Eligibility false, true, true, false. Equal endpoints suspend background polls. Home interaction still enables foreground polling. |
| ArrivalTrackerTest | TAGO first ETA 120 at 08:00. At 08:03 replace it with 209 or 210 in independent trials. | 209 produces no record. 210 records 08:02. An immediate report 179 seconds after that record is suppressed. At 180 seconds it is eligible. |
| BusArrivalServiceTest | At 08:00 vehicle V is at the stop. Fail the history write. At 08:03 V is still at the stop. At 08:06 vehicle W arrives and the store is healthy. | Keep V’s live prediction. One warning, no retry for V, no duplicate at 08:03. Persist only W. No provider error or quota change. |
| ArrivalHistoryTest | Query 00:10 on 2026-12-20 KST, ±60 minutes | Compare Dec 12 at 23:10 through Dec 13 at 01:10 and Dec 5 at 23:10 through Dec 6 at 01:10. Both ends inclusive. Prune Dec 4. |
| PublicTransitTimesPluginTest | Disable during a request, restart, then reset while enabled | One coordinator on restart. Pins survive disable. Reset leaves no pins, records, cached cities, quota pauses or network requests. |

**Run from the repository root.** Each row assumes all preceding steps compile and pass. The filtered runs also compile the plugin and test sources. Use the command in the first row with the filters below for subsequent steps. Each filter is a separate Gradle argument pair.

| After step | Command or filters | Exit condition |
| --- | --- | --- |
| 1 | `./gradlew :plugins:public_transit_times:testDebugUnitTest` | Harness compiles and the two existing skeleton tests still pass. |
| 2 | `--tests '*TransitStoresTest'` | Serializer byte round trips, corruption and persistence checks pass. |
| 3 | `--tests '*BusTransportTest' --tests '*ProviderTest' --tests '*BusDiscoveryTest'` | All three adapters, transport and discovery run locally. |
| 4 | `--tests '*ArrivalTrackerTest' --tests '*ArrivalHistoryTest'` | Both inference paths, weekly boundaries and pruning pass. |
| 5 | `--tests '*PollingCoordinatorTest' --tests '*BusArrivalServiceTest'` | Run race trials in both completion orders. No pending test jobs or unexpected requests. |
| 6 | Full unfiltered step 1 command | Revised entrypoint suite and every previous suite pass together. Check test reports for skipped or absent suites. |

### 9. Verification before merge

Run from the repository root after implementing the changes.

1. Run `./gradlew :plugins:public_transit_times:testDebugUnitTest`. Inspect failures by step. No test should require a real service key.
2. Run `./gradlew assembleDebug` twice without edits. Check the second build reports configuration cache reuse.
3. Run `./gradlew assembleRelease`. Verify release lint and R8 complete and the plugin serializers remain reachable.
4. Open Home, settings and both placeholder routes on a portrait device. Change the interval and clear the time fields. Verify the defaults, back navigation and absence of crashes. Use the service tests to seed pins until Manage Stops is implemented.
5. Check the diff stays inside the plugin. Confirm no credentials, recorded URLs containing keys or generated runtime JSON files are tracked.

---

*Drafted with EGM*
