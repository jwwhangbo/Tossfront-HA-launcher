# Public Transit Arrival Time APIs in South Korea — Technical Research

**Project:** `tossfront_custom_launcher` (Toss Front 1st Gen countertop home launcher, Android `minSdk = 33`)  
**Scope:** Primary-source evaluation of APIs and datasets for displaying **bus and subway arrival times** on a single-household countertop dashboard in South Korea.

---

## 1. Executive Summary

- **Naver Maps / Naver Cloud Platform (NCP):** **No.** NCP Maps does **not** expose any public API for real-time bus/subway arrival times, transit timetables, or programmatic public transit routing. Its `Directions 5/15` APIs are strictly for car driving navigation, and its transit support is limited to visual map overlays in the interactive Map SDK.
- **Kakao Maps / Kakao Developers / Kakao Mobility:** **No for stop/station arrivals.** Neither `KakaoBus` nor `KakaoMetro` exposes a public Open API for real-time bus/subway arrivals or station timetables. Kakao Developers and Kakao Mobility (affiliate/partner program) only offer **origin-to-destination multimodal transit route planning**, not stop-level arrival boards.
- **Static Bus Timetables (`data.go.kr` / KTDB GTFS):** **Not viable for live urban bus countdowns, but very effective for subways.** Korean city bus datasets on `data.go.kr` generally publish only origin/terminus first & last bus times (`첫차/막차`) and headway intervals (`배차간격`), not fixed per-stop arrival schedules. Even KTDB's nationwide GTFS (`stop_times.txt`) is a research dataset updated roughly once a year. By contrast, **static subway timetables** (weekday/Saturday/holiday per-station schedules) are accurate and readily available via official APIs.
- **Top Realistic Options for This Launcher:**
  1. **Direct Korean Government / Municipal Open APIs (Recommended for Pilot):** Free, official, and well within daily quotas for a single household:
     - **Subway (Real-Time + Static):** Seoul Open Data Plaza (`data.seoul.go.kr`) `realtimeStationArrival` + `SearchSTNTimeTableByIDService` (or TAGO `SubwayInfo` for static timetables nationwide).
     - **Bus (Real-Time):** Seoul TOPIS (`ws.bus.go.kr` via `data.go.kr`) for Seoul stops + National TAGO (`ArvlInfoInqireService` via `data.go.kr`) for all non-Seoul regions (and/or Gyeonggi GBIS `busarrivalservice/v2` for richer Gyeonggi fields like remaining seats).
  2. **Home Assistant Intermediary (Optional Architecture):** Poll the Korean Open APIs from the user's already-connected **Home Assistant** instance (via REST sensors / custom integration) so the Android launcher reads unified entities over local LAN, avoids embedding API keys on-device, and sidesteps Android cleartext HTTP restrictions for `ws.bus.go.kr`.
  3. **Commercial APIs (ODsay LAB / TMAP / Google):** **Not recommended** for live arrival polling. ODsay's Basic free tier was reduced to **30 calls/day**, its real-time bus endpoints (`realtimeStation`) were delisted from public docs, and it has no real-time subway API. TMAP (10 free calls/day) and Google Maps only provide route planning, not stop arrival boards.

---

## 2. Comparison Matrix

| Provider | Bus Real-Time | Subway Real-Time | Static Timetables | Geographic Coverage | Portal / Infra | Pricing & Quotas | DX / Reliability Notes |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **Naver Cloud Platform (Maps)** | No | No | No | South Korea (Maps/Car only) | `ncloud.com` | Paid / free tier for Maps & Car Directions | No transit arrival or transit routing REST API; only map tiles, geocoding, and car `Directions 5/15`. |
| **Kakao Developers / Mobility** | No | No | No | South Korea | `developers.kakao.com` / `developers.kakaomobility.com` | Free quota (Kakao Map) / Partner contract (Mobility) | Multimodal O→D route search only; no `KakaoBus`/`KakaoMetro` stop arrival API. |
| **Seoul Open Data Plaza (`data.seoul.go.kr`)** | No (see TOPIS below) | **Yes** (`realtimeStationArrival`) | **Yes** (Subway `SearchSTNTimeTableByIDService`) | Seoul Metro 1–9 + metro lines (Suin-Bundang, Shinbundang, GTX-A, etc.) | Seoul's own infra (`swopenAPI.seoul.go.kr`, `openAPI.seoul.go.kr:8088`) | **Free**; 1,000 calls/day default (expandable via showcase) | Native JSON; separate from `data.go.kr`; instant key issuance; timetable API limited to Seoul Metro operated lines. |
| **Seoul Bus (TOPIS / `ws.bus.go.kr`)** | **Yes** (`getStationByUid`, `getArrInfoByRoute`) | No | First/last bus only (`getBustimeByStation`) | Seoul only | Registered on `data.go.kr`; hosted on `ws.bus.go.kr` | **Free**; standard `data.go.kr` dev quota (~1,000–10,000/day) | `http://` only (needs Android cleartext config or proxy); XML default; `serviceKey` double-encoding gotcha. |
| **National TAGO (`data.go.kr`)** | **Yes** (`ArvlInfoInqireService`) | No | **Yes** (Subway `SubwayInfo`; Bus headway/first-last only) | Nationwide **excluding Seoul** (Bus); Nationwide (Subway static) | `data.go.kr` (`apis.data.go.kr/1613000/...`) | **Free**; ~1,000–10,000 calls/day (upgradable) | HTTPS + JSON (`_type=json`); requires `cityCode` + `nodeId`; excludes Seoul buses. |
| **Gyeonggi-do GBIS (`data.go.kr`)** | **Yes** (`busarrivalservice/v2`) | No | First/last & headway | Gyeonggi-do | `data.go.kr` (`apis.data.go.kr/6410000/...`) | **Free**; ~1,000 calls/day default (upgradable) | HTTPS + JSON (`_type=json`); includes remaining seats (`remainSeatCnt1`) and low-floor bus flag. |
| **ODsay LAB (`lab.odsay.com`)** | Delisted/Private (`realtimeStation`) | No | **Yes** (`subwayTimeTable`) | Nationwide | `api.odsay.com` | **Basic: 30 calls/day**; Flex: 25 KRW/call (VAT excl.) | Too restrictive on free tier for polling; no real-time subway; requires IP/domain/package registration. |
| **TMAP / SK Open API** | No | No | No (GTFS route planning only) | Nationwide | `openapi.sk.com` | **Free: 10 calls/day**; Paid: 0.55–0.88 KRW/call | O→D route planning & summary only; hard-blocked after 10 free calls/day. |
| **Google Maps Platform** | Limited/No standalone board | Limited/No standalone board | Route planning only (`Routes API`) | Global (KR restricted) | Google Cloud | Pay-as-you-go (monthly credit) | No stop arrival board API; KR spatial data export restrictions limit local transit telemetry & walking legs. |

---

## 3. Detailed Findings by Provider

### 3.1 Naver Maps / Naver Cloud Platform (NCP)

- **Primary Sources:**
  - NCP Maps Product Overview: https://www.ncloud.com/product/applicationService/maps
  - NCP Maps Official Documentation: https://api.ncloud-docs.com/
- **What Is Exposed:**
  - **Map Display:** Web Dynamic Map API (v3), Mobile Dynamic Map SDK (Android/iOS), Static Map API, Map Style Editor.
  - **Navigation:** `Directions 5` (up to 5 waypoints) and `Directions 15` (up to 15 waypoints) — **car/driving routes only**.
  - **Location:** `Geocoding` and `Reverse Geocoding`.
  - **Deep Linking:** Naver Map App URL Scheme.
- **Public Transit Gaps:**
  - NCP does **not** offer any public REST API for bus arrival times, subway arrival times, station timetables, or programmatic multi-modal public transit routing.
  - Interactive maps only allow toggling visual transit layers on the map canvas.
  - *Implication for `AGENTS.md`:* Naver Maps can still be used for map rendering or geocoding/address lookup if needed, but **cannot** serve as the arrival-time data source.

### 3.2 Kakao Maps / Kakao Developers / Kakao Mobility

- **Primary Sources:**
  - Kakao Developers: https://developers.kakao.com/
  - Kakao Mobility Developers: https://developers.kakaomobility.com/
- **What Is Exposed:**
  - **Kakao Local API (`developers.kakao.com`):** Keyword/category POI search (useful for finding subway station coordinates/names, but returns no arrival or schedule data).
  - **Kakao Map Public Transit Route API (`developers.kakao.com`) & Kakao Mobility Public Transit Directions API (`developers.kakaomobility.com`):**
    - Endpoint (Mobility Affiliate): `GET https://apis-navi.kakaomobility.com/affiliate/publictransit/v1/multimodal/directions` (requires `Authorization: KakaoAK ${REST_API_KEY}` and affiliate/partner approval on Kakao Mobility).
    - Returns origin-to-destination (`start` → `goal`) multimodal transit routes (`BUS`, `SUBWAY`, `BUS_AND_SUBWAY`), total travel time, fare, and step details.
- **Public Transit Arrival Gaps:**
  - Neither **KakaoBus (`카카오버스`)** nor **KakaoMetro (`카카오지하철`)** exposes a public Open API on `developers.kakao.com` for stop-level real-time bus arrivals, real-time train arrivals, or station timetables (confirmed in Kakao Developers documentation and official DevTalk responses).

### 3.3 Korean Public / Government Open APIs

A key architectural detail in South Korea is that **not all transit APIs live on `data.go.kr`**: Seoul's subway APIs run on **Seoul Open Data Plaza (`data.seoul.go.kr`)**, while Seoul's bus APIs are registered on **`data.go.kr`** but hosted on Seoul's TOPIS server (`ws.bus.go.kr`), and non-Seoul nationwide bus/subway APIs run on **`data.go.kr` (TAGO / GBIS)**.

#### A. Seoul Open Data Plaza (`data.seoul.go.kr`) — Subway Real-Time & Timetables
Runs on Seoul Metropolitan Government's own infrastructure, independent of `data.go.kr` outages and keys.

1. **Real-Time Subway Arrival (`서울시 지하철 실시간 도착정보` / `realtimeStationArrival`)**
   - **Primary Source:** `data.seoul.go.kr` (Dataset `OA-12764`)
   - **Endpoint:**
     ```text
     http://swopenAPI.seoul.go.kr/api/subway/{API_KEY}/json/realtimeStationArrival/{START_INDEX}/{END_INDEX}/{STATION_NAME}
     ```
     *(Note: Official docs document `http://`, though `https://swopenAPI.seoul.go.kr` is generally supported and should be verified at integration time.)*
   - **Coverage:** Seoul Metro Lines 1–9 (`1001`–`1009`) plus major metropolitan lines such as Suin-Bundang (`1075`), Shinbundang (`1077`), Gyeongui-Jungang, Airport Railroad, and GTX-A (`1032`).
   - **Key Response Fields (JSON):** `subwayId`, `updnLine` (`0` up/inner, `1` down/outer), `trainLineNm`, `barvlDt` (ETA in seconds), `btrainSttus` (`일반`/`급행`/`ITX`), `arvlMsg2` (e.g., `[2분 후]`, `진입`, `도착`), `arvlMsg3`, `arvlCd` (`0`–`5`, `99`).
   - **Auth & Quota:** Free API key issued on `data.seoul.go.kr`. Default quota is **1,000 calls/day**; submitting a usage showcase (`활용사례`) lifts or raises the limit.

2. **Subway Station Timetable (`서울교통공사_역코드로 지하철 열차 시간표 검색` / `SearchSTNTimeTableByIDService`)**
   - **Primary Source:** `data.seoul.go.kr` (Dataset `OA-101`)
   - **Endpoint:**
     ```text
     http://openAPI.seoul.go.kr:8088/{API_KEY}/json/SearchSTNTimeTableByIDService/{START}/{END}/{STATION_CD}/{WEEK_TAG}/{INOUT_TAG}
     ```
     - `WEEK_TAG`: `1` (Weekday), `2` (Saturday), `3` (Sunday/Holiday)
     - `INOUT_TAG`: `1` (Up/Inner), `2` (Down/Outer)
   - **Key Response Fields (JSON/XML):** `STATION_CD`, `STATION_NM`, `TRAIN_NO`, `ARRIVETIME`, `LEFTTIME`, `ORIGINSTATION`, `DESTSTATION`, `EXPRESS_YN`.
   - **Scope Caveat:** Covers Seoul Metro operated sections (Lines 1–9); Korail-operated sections or private lines (e.g., Shinbundang, AREX) may be missing and require TAGO `SubwayInfo` as a complement.

#### B. Seoul Bus Arrival (TOPIS / `ws.bus.go.kr` via `data.go.kr`)
- **Primary Sources:**
  - `서울특별시_정류소정보조회 서비스`: https://www.data.go.kr/data/15000303/openapi.do
  - `서울특별시_버스도착정보조회 서비스`: https://www.data.go.kr/data/15000314/openapi.do
- **Key Endpoints:**
  - **Stop-wide arrival board (recommended for a launcher card):**
    `http://ws.bus.go.kr/api/rest/stationinfo/getStationByUid?serviceKey={KEY}&arsId={5_DIGIT_STOP_ID}`
    Returns all bus routes serving that stop along with 1st/2nd bus ETAs, vehicle plate numbers, and congestion in a single request.
  - **Route-specific arrival:**
    `http://ws.bus.go.kr/api/rest/arrive/getArrInfoByRoute` (requires `stId`, `busRouteId`, `ord`) and `getArrInfoByRouteAll`.
- **Auth & Quota:** Registered and auto-approved on `data.go.kr` (free dev quota typically 1,000–10,000 calls/day).
- **DX & Reliability Caveats:**
  - **HTTP only (`http://ws.bus.go.kr`):** Does not reliably support HTTPS. On Android (`minSdk = 33`), cleartext HTTP is blocked by default, requiring either a domain-scoped `network_security_config.xml` exception for `ws.bus.go.kr` or routing through an HTTPS proxy / Home Assistant.
  - **XML default:** Returns XML (`ServiceResult`) by default; JSON support depends on endpoint parameters and should be verified per operation, or parsed via XML.
  - **`serviceKey` encoding pitfall:** `data.go.kr` issues both URL-encoded and decoded keys; HTTP clients that auto-encode query parameters (like Retrofit/Ktor) will double-encode the Encoding key unless the Decoding key is passed.

#### C. Gyeonggi-do Bus (GBIS via `data.go.kr`)
- **Primary Source:** `경기도_버스도착정보 조회`: https://www.data.go.kr/data/15080346/openapi.do
- **Base URL:** `https://apis.data.go.kr/6410000/busarrivalservice/v2`
- **Key Endpoints:**
  - `/getBusArrivalListv2` (all routes at a `stationId`)
  - `/getBusArrivalItemv2` (specific `stationId` + `routeId`)
- **Format & Fields:** Supports **HTTPS** and **JSON** (`_type=json` or `format=json`). Returns `predictTime1` (minutes), `locationNo1` (stops away), `plateNo1`, `remainSeatCnt1` (remaining seats on intercity/red buses), and `lowPlate1` (low-floor bus flag).
- **Auth & Quota:** `data.go.kr` auto-approved dev account (~1,000 calls/day default; expandable via production account request).

#### D. National TAGO (`국토교통부 TAGO` via `data.go.kr`)
- **Primary Sources:**
  - `국토교통부_(TAGO)_버스도착정보`: https://www.data.go.kr/data/15098530/openapi.do
  - `국토교통부_(TAGO)_지하철정보`: https://www.data.go.kr/data/15098554/openapi.do
- **TAGO Bus Arrival (`ArvlInfoInqireService`):**
  - **Coverage:** Nationwide municipalities (metropolitan cities, Gyeonggi-do, provincial cities/counties) **excluding Seoul**. (Seoul buses must be queried via Seoul TOPIS `ws.bus.go.kr`.)
  - **Usage:** Look up `cityCode` once, then query arrivals by `cityCode` + `nodeId` (stop ID). Supports HTTPS and JSON (`_type=json`).
  - **Quota:** Standard `data.go.kr` policy (typically 1,000–10,000 calls/day; expandable).
- **TAGO Subway Info (`https://apis.data.go.kr/1613000/SubwayInfo`):**
  - **Operations:** `GetKwrdFndSubwaySttnList` (station search), `GetSubwaySttnAcctoSchdulList` (per-station weekday/Saturday/holiday timetables), `GetSubwaySttnExitAcctoBusRouteList`.
  - **Important Limitation:** Provides **static timetables only — no real-time train arrival predictions**.

### 3.4 Commercial / Third-Party Korean Transit APIs

#### A. ODsay LAB (`lab.odsay.com`)
- **Primary Sources:**
  - ODsay LAB API Reference: https://lab.odsay.com/guide/releaseReference
  - ODsay LAB Pricing / Plans: https://lab.odsay.com/
- **Capabilities & Gaps:**
  - Offers nationwide station search, multimodal route planning, and static subway timetables (`https://api.odsay.com/v1/api/subwayTimeTable`).
  - **No real-time subway arrival API:** ODsay explicitly does not provide a dedicated live subway arrival endpoint.
  - **Real-time bus arrival (`realtimeStation` / `realtimeRoute`) delisted:** Per ODsay policy changes, these endpoints were **removed/made private** from the public Release Reference documentation (though legacy keys may still call them). Relying on undocumented/delisted endpoints is risky for a new project.
- **Pricing & Quotas:**
  - **Basic (Free):** **30 calls/day** (reduced from earlier higher free limits). Polling even 2 stops every 2 minutes for 1 hour consumes 60 calls — exhausting the free tier in 30 minutes.
  - **Flex (Pay-as-you-go):** **25 KRW/call** (VAT excluded).
  - **Standard / Premium:** Custom enterprise inquiries (100,000+/day).
- **Auth/Setup:** Requires registering the client platform (web domain, server public IP, or mobile app package) in the ODsay console.

#### B. TMAP / SK Open API (`openapi.sk.com`)
- **Primary Sources:**
  - SK Open API / TMAP Mobility Public Transit API: https://openapi.sk.com/ (TMAP 대중교통 API)
- **Capabilities:** GTFS-based **origin-to-destination route planning** (`대중교통 API`) and **route summary** (`대중교통 요약정보 API`). Does **not** expose standalone stop-level real-time bus/subway arrival boards.
- **Pricing & Quotas:**
  - **FREE Tier:** **10 calls/day** per API (hard-blocked when exceeded).
  - **Pay-as-you-go:** 0.88 KRW/call (full route) / 0.55 KRW/call (summary), VAT included.

#### C. Google Maps Platform
- **Primary Sources:**
  - Google Maps Platform Routes API: https://developers.google.com/maps/documentation/routes
- **Capabilities & South Korea Constraints:**
  - Google Maps Platform has **no standalone stop departure board / real-time arrival endpoint** (only origin-to-destination `Routes API` with `travelMode: TRANSIT`).
  - Due to South Korea's long-standing spatial data export restrictions under the *Act on Construction and Management of Spatial Information*, driving and standalone walking directions are restricted, walking segments inside transit routes lack turn-by-turn detail, and hyper-local real-time transit arrival telemetry is far less complete than domestic Korean BIS APIs (even as conditional map-export policies gradually evolve).

---

## 4. Evaluation of Static Bus Timetables

> **Hypothesis evaluated:** *"We may be able to use the arrival timetable from `data.go.kr` for buses since that's static data."*

### Why Static Timetables Fail for Korean Urban Buses
1. **No Per-Stop Scheduled Timetables in `data.go.kr` Bus APIs:**
   - Standard Korean public bus datasets (TAGO `BusRouteInfoInqireService`, Korea Transportation Safety Authority `한국교통안전공단_버스 노선 및 시간표 정보`, Seoul `getBustimeByStation`) provide **origin/terminus first & last bus times (`첫차/막차`)**, **daily trip counts**, and **headway intervals (`배차간격`, e.g., 8–12 min)** — **not** exact per-stop arrival times.
   - Only low-frequency rural, intercity, or selected suburban routes publish fixed departure timetables, and even those are typically **origin departure times (`기점 출발 시간표`)** rather than mid-route stop times.
2. **KTDB GTFS (`ktdb.go.kr`) Is Not Suitable for Live Consumer Countdowns:**
   - The Korea Transport Database (KTDB, `ktdb.go.kr`) publishes a nationwide GTFS package containing `stops`, `routes`, `trips`, and `stop_times`.
   - However, KTDB GTFS is built for **national transport accessibility research** and is updated roughly **once a year** (e.g., referencing a prior year's March weekday snapshot). Route changes, seasonal schedule edits, and real-world traffic render it stale for daily departure decisions.
3. **Operational Reality on Shared Roads:**
   - Urban buses share lanes with mixed traffic and experience **bus bunching (`배차 밀림`)**, signal delays, and weather slowdowns. Interpolating arrival times from origin departures + headway produces large cumulative errors at mid-route stops.

### Why Static Timetables *Do* Work Well for Subways
- Subways run on dedicated grade-separated tracks with high schedule adherence.
- Official per-station weekday, Saturday, and Sunday/holiday timetables are available directly from **Seoul Open Data Plaza (`SearchSTNTimeTableByIDService`)** and **TAGO (`GetSubwaySttnAcctoSchdulList`)**.
- **Best Practice:** Cache static subway timetables locally (refreshing once a week or on demand) for instant zero-quota countdowns and offline fallback, and layer **real-time subway arrivals (`realtimeStationArrival`)** on top for live position, express train status, and delay handling.

---

## 5. Recommended Options for a Countertop Home Launcher

### Polling Budget Reality Check (Single Household)
A countertop home launcher for one household has **very low request volume**:
- Suppose a household pins **2 bus stops + 1 subway station** (3 API calls per refresh).
- Polling every **60 seconds** during active hours (e.g., 16 hours/day = 960 refreshes):
  - **2 bus stops:** 1,920 calls/day (or **480 calls/day** if polling every 2 minutes, or **<300 calls/day** if polling only when the screen is active / Home tab is visible and backing off at night).
  - **1 subway station:** 960 calls/day at 60s intervals (fits inside `data.seoul.go.kr`'s default **1,000 calls/day** free tier; or **~300–480 calls/day** with smart 2-minute / screen-on polling + local second-by-second countdown interpolation).
- With **smart polling** (poll only when the Home tab is foregrounded, 60–90s interval during commute/active hours, local 1-second UI countdown between polls, pause overnight after last train/bus), a single household stays comfortably under **500 calls/day per provider** — 100% free on official Korean Open APIs.

### Option 1: Direct Korean Government & Municipal Open APIs (Recommended for Pilot)
- **Bus (Seoul):** Seoul TOPIS `getStationByUid` (`ws.bus.go.kr`, key via `data.go.kr`) — 1 call per pinned stop returns all routes.
- **Bus (Non-Seoul / Nationwide):** TAGO `ArvlInfoInqireService` (`data.go.kr`, HTTPS + JSON); optionally swap in Gyeonggi GBIS `getBusArrivalListv2` for Gyeonggi stops to get remaining seat counts (`remainSeatCnt1`).
- **Subway (Seoul Metro Area):** Seoul Open Data Plaza `realtimeStationArrival` (`data.seoul.go.kr`, native JSON) + cached `SearchSTNTimeTableByIDService` / TAGO `SubwayInfo` for static fallback.
- **Pros:** 100% free, authoritative real-time data, generous quotas for a single device, zero recurring cost.
- **Cons / Engineering Work:** Must abstract 2–3 slightly different schemas behind a clean `TransitProvider` interface; needs `network_security_config.xml` cleartext exception for `ws.bus.go.kr` (if calling directly from Android) and careful `data.go.kr` `serviceKey` handling.

### Option 2: Home Assistant as Transit Aggregator (Best Long-Term DX for This Project)
- Since `tossfront_custom_launcher` **already connects to Home Assistant** for the Home tab:
  - Configure Home Assistant (via REST sensors, `command_line`, or a lightweight HACS/custom Python integration) to poll Seoul Open Data Plaza / TOPIS / TAGO / GBIS on a schedule and expose normalized transit entities (e.g., `sensor.bus_stop_gangnam`, `sensor.subway_line2_yeoksam`).
  - The Android launcher reads those entities over the existing Home Assistant WebSocket/REST connection.
- **Pros:**
  - API keys stay on the local Home Assistant server, not hardcoded in the APK.
  - Sidesteps Android cleartext HTTP restrictions (`ws.bus.go.kr`) and XML parsing on-device.
  - Enables Home Assistant automations later (e.g., flash entryway light when the bus is 3 minutes away).
- **Cons:** Adds setup steps on the Home Assistant side; won't work if the user hasn't connected Home Assistant yet (unless paired with Option 1 as a direct fallback).

### Option 3: Static Subway Timetable Only + Real-Time Bus API (Minimal Quota / Offline-Resilient)
- Use cached **TAGO `SubwayInfo` / Seoul `SearchSTNTimeTableByIDService`** locally on-device for subway countdowns (nearly 0 daily API calls), and use real-time Open APIs (**TOPIS / TAGO / GBIS**) **only for buses** where static timetables do not work.
- **Pros:** Cuts daily API calls by ~33–50%, works offline for subways, eliminates needing a `data.seoul.go.kr` key if using TAGO for both non-Seoul buses and nationwide subway timetables.
- **Cons:** Subway card won't reflect live train delays, skips, or express train real-time positions.
