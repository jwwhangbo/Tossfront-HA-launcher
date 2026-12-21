# Korean Public Bus APIs Specification Reference (Seoul TOPIS & National TAGO)

> **Purpose**: Primary-source transaction specification for integrating live bus stop search, route discovery, and real-time arrival polling into `tossfront_custom_launcher` (Android / Kotlin / OkHttp + `kotlinx.serialization`).
>
> **Coverage Split**:
> - **Seoul Metropolitan City** → **Seoul TOPIS Bus OpenAPI** (`http://ws.bus.go.kr/api/rest/...`, registered via `data.go.kr`).
> - **All Other Regions (Nationwide outside Seoul)** → **National TAGO Bus OpenAPI** (`https://apis.data.go.kr/1613000/...`, via `data.go.kr`). TAGO's standard `BusSttnInfoInqireService` and `ArvlInfoInqireService` do **not** serve Seoul real-time bus arrivals.

---

## Primary Sources

| Service | Data.go.kr ID | Official Portal URL | Base URL |
| --- | :---: | --- | --- |
| 서울특별시_정류소정보조회 서비스 (TOPIS Station Info) | `15000303` | https://www.data.go.kr/data/15000303/openapi.do | `http://ws.bus.go.kr/api/rest/stationinfo` |
| 서울특별시_버스도착정보조회 서비스 (TOPIS Arrival Info) | `15000314` | https://www.data.go.kr/data/15000314/openapi.do | `http://ws.bus.go.kr/api/rest/arrive` |
| 국토교통부_(TAGO)_버스정류소정보 (TAGO Station Info) | `15098534` | https://www.data.go.kr/data/15098534/openapi.do | `https://apis.data.go.kr/1613000/BusSttnInfoInqireService` |
| 국토교통부_(TAGO)_버스도착정보 (TAGO Arrival Info) | `15098530` | https://www.data.go.kr/data/15098530/openapi.do | `https://apis.data.go.kr/1613000/ArvlInfoInqireService` |

> **Android Network Security Note**: Seoul TOPIS (`ws.bus.go.kr`) serves over **HTTP** (`http://ws.bus.go.kr/...`). Android (`minSdk = 33`) blocks cleartext HTTP by default; you must add a `network_security_config.xml` explicitly allowing cleartext traffic for `ws.bus.go.kr` (do **not** enable global `usesCleartextTraffic="true"`). TAGO (`apis.data.go.kr`) supports **HTTPS**.

---

## Part 1: Seoul TOPIS Bus APIs (`http://ws.bus.go.kr/api/rest/...`)

All Seoul TOPIS REST endpoints use `GET` and share a common response envelope (`comMsgHeader`, `msgHeader`, `msgBody`).

### 1.1 Response Format (`resultType=json` vs XML)
- Default response format is **XML** (`<ServiceResult>`).
- Appending `resultType=json` returns **JSON** on `getStationByName`, `getStationByUid`, `getRouteByStation`, and `getArrInfoByRoute`.
- **Empty result quirk**: When no matching rows exist (e.g., invalid `arsId`, no search match, or service ended), `msgBody.itemList` is returned as JSON **`null`** (not `[]`). Always type `itemList` as `List<T>? = null` in `kotlinx.serialization`.
- **String-typed primitives**: TOPIS JSON serializes most numeric/boolean flags (`traTime1`, `routeType`, `isArrive1`, `isLast1`, `busType1`, `term`, `headerCd`) as **JSON strings** (e.g., `"0"`, `"3"`, `"245"`). Parse defensively or accept `String` and convert.

### 1.2 Common Envelope & `msgHeader.headerCd` Codes

```json
{
  "comMsgHeader": {
    "errMsg": null,
    "responseTime": null,
    "responseMsgID": null,
    "requestMsgID": null,
    "returnCode": null,
    "successYN": null
  },
  "msgHeader": {
    "headerMsg": "정상적으로 처리되었습니다.",
    "headerCd": "0",
    "itemCount": 0
  },
  "msgBody": {
    "itemList": [ ... ]
  }
}
```

| `headerCd` | Typical `headerMsg` | Meaning / Client Handling |
| :---: | --- | --- |
| `"0"` | `정상적으로 처리되었습니다.` | Success. Check `msgBody.itemList` (may still be `null` or empty). |
| `"4"` | `결과가 없습니다.` | No matching stop/route/arrival data. Treat as empty list, not a hard error. *(Needs live verification for exact wording across all 4 endpoints.)* |
| `"7"` / other non-`0` | System / parameter / auth error | Error returned by TOPIS backend (invalid param, service error, or key issue). Surface `headerMsg` in logs and map to domain error. *(Exact numeric table beyond `0`/`4` needs live verification against the attached `.docx` guide on `data.go.kr/15000303`.)* |

> **Gateway Error Caveat**: If the `data.go.kr` API gateway rejects the request (bad `serviceKey`, daily quota exceeded, unapproved API), it bypasses TOPIS entirely and returns **XML** (`<OpenAPI_ServiceResponse><cmmMsgHeader>...</cmmMsgHeader></OpenAPI_ServiceResponse>`) **even when `resultType=json` was requested**. See [Section 2.6](#26-datagokr-gateway-xml-error-responses).

---

### 1.3 Stop Search by Name — `getStationByName`
Searches Seoul bus stops whose name contains the search term.

- **Endpoint**: `GET http://ws.bus.go.kr/api/rest/stationinfo/getStationByName`
- **Service**: `15000303` (서울특별시_정류소정보조회 서비스)

#### Query Parameters
| Parameter | Type | Required | Description |
| --- | --- | :---: | --- |
| `serviceKey` | String | Yes | `data.go.kr` API key (see [Section 3.1](#31-servicekey-encoding-pitfall-okhttp)) |
| `stSrch` | String | Yes | Stop name search keyword (Korean UTF-8 URL-encoded, e.g., `강남역`) |
| `resultType` | String | No | `json` or `xml` (default: `xml`) |

#### Response Fields (`msgBody.itemList[]`)
| Field | Type | Description |
| --- | --- | --- |
| `stId` | String | Internal Seoul station ID (e.g., `"121000012"`) |
| `stNm` | String | Stop name (e.g., `"강남역.역삼세무서"`) |
| `arsId` | String | 5-digit public bus stop number displayed at the stop (e.g., `"22012"`). **Primary key for `getStationByUid`.** Note: some virtual/turnaround stops have `"0"` or `"00000"`. |
| `tmX` | String | Longitude (WGS84, e.g., `"127.027636"`) |
| `tmY` | String | Latitude (WGS84, e.g., `"37.497950"`) |
| `posX` | String | X coordinate (GRS80 / TM projection) |
| `posY` | String | Y coordinate (GRS80 / TM projection) |

#### Sample JSON Response (`getStationByName`)
```json
{
  "comMsgHeader": {
    "errMsg": null,
    "requestMsgID": null,
    "responseMsgID": null,
    "responseTime": null,
    "successYN": null,
    "returnCode": null
  },
  "msgHeader": {
    "headerMsg": "정상적으로 처리되었습니다.",
    "headerCd": "0",
    "itemCount": 0
  },
  "msgBody": {
    "itemList": [
      {
        "stId": "121000012",
        "stNm": "강남역",
        "tmX": "127.028106",
        "tmY": "37.497942",
        "posX": "202485.1234",
        "posY": "444256.5678",
        "arsId": "22012"
      }
    ]
  }
}
```

---

### 1.4 Stop Lookup & All-Route Real-Time Arrivals — `getStationByUid`
**Primary polling endpoint for Seoul.** Returns stop metadata, all routes serving the stop, and live 1st & 2nd bus arrival predictions in **one HTTP call per stop**.

- **Endpoint**: `GET http://ws.bus.go.kr/api/rest/stationinfo/getStationByUid`
- **Service**: `15000303` (서울특별시_정류소정보조회 서비스)

#### Query Parameters
| Parameter | Type | Required | Description |
| --- | --- | :---: | --- |
| `serviceKey` | String | Yes | `data.go.kr` API key |
| `arsId` | String | Yes | 5-digit stop number with leading zeros preserved (e.g., `"01118"`, `"22012"`) |
| `resultType` | String | No | `json` or `xml` (default: `xml`) |

#### Response Fields (`msgBody.itemList[]`) — One item per route passing the stop

**Stop & Route Identity**
| Field | Type | Description |
| --- | --- | --- |
| `arsId` | String | 5-digit stop number (e.g., `"22012"`) |
| `stId` | String | Internal stop ID |
| `stNm` | String | Stop name |
| `busRouteId` | String | Unique route ID (e.g., `"100100022"`) |
| `rtNm` | String | Route number / full display name (e.g., `"146"`, `"강남01"`) |
| `busRouteAbrv` | String | Abbreviated route name (excluding town-bus prefix where applicable; e.g., `"146"`) |
| `routeType` | String | Numeric route type code — see enum table below |
| `adirection` | String | Heading / direction toward terminus (e.g., `"상계주공7단지"`) |
| `nxtStn` | String | Next stop name (or sequence depending on stop; verify string vs numeric on live response) |
| `sectOrd1` / `sectOrd2` | String | Current route section/stop sequence index of the 1st / 2nd approaching bus |
| `staOrd` | String | Stop sequence index of this stop along the route *(useful if ever calling `getArrInfoByRoute`)* |

**1st & 2nd Bus Real-Time Arrival & Vehicle State**
| Field | Type | Description |
| --- | --- | --- |
| `arrmsg1` / `arrmsg2` | String | Human-readable arrival status string (see patterns below) |
| `traTime1` / `traTime2` | String | Estimated travel/arrival time in **seconds** (e.g., `"311"` = 5m 11s; `"0"` when arriving/waiting/ended) |
| `vehId1` / `vehId2` | String | Unique vehicle ID for 1st / 2nd bus (`"0"` when no bus assigned). **Key for actual-arrival / departure tracking.** |
| `stationNm1` / `stationNm2` | String | Name of the stop where the 1st / 2nd bus is currently located / last passed |
| `isArrive1` / `isArrive2` | String | Arrival flag: `"0"` = in transit, `"1"` = arrived at the last reported stop, which may be intermediate |
| `isLast1` / `isLast2` | String | Last-bus-of-day flag: `"0"` = normal, `"1"` = last bus (`막차`) |
| `busType1` / `busType2` | String | Vehicle type: `"0"` = 일반버스 (standard), `"1"` = 저상버스 (low-floor), `"2"` = 굴절버스 (articulated) |
| `rerdie_Div1` / `rerdie_Div2` | String | Crowding/passenger data mode discriminator (e.g., `"4"` = crowding level code). *(Exact JSON casing `rerdie_Div1` vs `rerdieDiv1` needs live verification.)* |
| `reride_Num1` / `reride_Num2` | String | Passenger count or crowding code depending on `rerdie_Div1` (`"3"`=여유, `"4"`=보통, `"5"`=혼잡, `"6"`=매우혼잡). *(Exact JSON casing `reride_Num1` vs `rerideNum1` needs live verification.)* |
| `congestion` (or `congestion1` / `congestion2`) | String | Bus crowding code (`"3"`=여유, `"4"`=보통, `"5"`=혼잡, `"6"`=매우혼잡). *(Note: TOPIS docs/endpoints vary between `congestion`, `congestion1`/`congestion2`, and `congetion1` typo — **needs live verification** on `getStationByUid` JSON output.)* |

**Schedule / Headway**
| Field | Type | Description |
| --- | --- | --- |
| `firstTm` | String | First bus time (typically `YYYYMMDDHHmmss` or `HH:mm` — verify exact format on live response) |
| `lastTm` | String | Last bus time |
| `term` | String | Scheduled dispatch headway in **minutes** (e.g., `"6"`) |

#### `routeType` Enum Mapping (Verified from `bus.go.kr`)
| Code | Korean Name | English / UI Badge Color Guidance |
| :---: | --- | --- |
| `"0"` | 공용 | Shared / Common |
| `"1"` | 공항 | Airport Limousine |
| `"2"` | 마을 | Town / Maeul (Green) |
| `"3"` | 간선 | Trunk / Blue Bus (`#3182F6` / Seoul Blue) |
| `"4"` | 지선 | Branch / Green Bus |
| `"5"` | 순환 | Circular / Yellow Bus |
| `"6"` | 광역 | Express / Red Bus |
| `"7"` | 인천 | Incheon-licensed |
| `"8"` | 경기 | Gyeonggi-licensed |
| `"9"` | 폐지 | Discontinued |
| `"10"` | 관광 | Tour Bus |
| `"13"` | 동행 | Donghaeng (Climate/Companion) |
| `"14"` | 한강 | Hangang Bus |
| `"15"` | 심야 | Night / Owl Bus (`N` routes) |

#### `arrmsg1` / `arrmsg2` Exact String Patterns
Because `arrmsg1`/`arrmsg2` mix formatted durations and Korean status literals, **never** parse them blindly as integers; combine `traTime1`, `isArrive1`, `vehId1`, and pattern matching on `arrmsg1`:
- `"곧 도착"` — Arriving imminently (typically `< 1 min` or at previous stop).
- `"운행종료"` — Service ended for the day.
- `"출발대기"` — Waiting to depart at origin/turnaround terminal.
- `"X분Y초후[N번째 전]"` (e.g., `"5분11초후[2번째 전]"`) — ETA minutes/seconds and remaining stop count `N`.
- `"X분후[N번째 전]"` — Minute-only variant (no seconds).
- `"[막차]"` prefix/suffix may accompany last-bus messages alongside `isLast1 == "1"`.

#### Sample JSON Response (`getStationByUid`)
```json
{
  "comMsgHeader": {
    "errMsg": null,
    "requestMsgID": null,
    "responseMsgID": null,
    "responseTime": null,
    "successYN": null,
    "returnCode": null
  },
  "msgHeader": {
    "headerMsg": "정상적으로 처리되었습니다.",
    "headerCd": "0",
    "itemCount": 0
  },
  "msgBody": {
    "itemList": [
      {
        "arsId": "22012",
        "stId": "121000012",
        "stNm": "강남역",
        "busRouteId": "100100022",
        "rtNm": "146",
        "busRouteAbrv": "146",
        "routeType": "3",
        "adirection": "상계주공7단지",
        "nxtStn": "신논현역",
        "firstTm": "0405",
        "lastTm": "2300",
        "term": "5",
        "vehId1": "111049123",
        "arrmsg1": "5분11초후[2번째 전]",
        "traTime1": "311",
        "stationNm1": "양재역",
        "sectOrd1": "42",
        "isArrive1": "0",
        "isLast1": "0",
        "busType1": "1",
        "rerdie_Div1": "4",
        "reride_Num1": "3",
        "vehId2": "111049456",
        "arrmsg2": "12분30초후[5번째 전]",
        "traTime2": "750",
        "stationNm2": "교육개발원입구",
        "sectOrd2": "39",
        "isArrive2": "0",
        "isLast2": "0",
        "busType2": "0",
        "rerdie_Div2": "4",
        "reride_Num2": "4"
      }
    ]
  }
}
```

---

### 1.5 Routes Passing a Stop — `getRouteByStation`
- **Endpoint**: `GET http://ws.bus.go.kr/api/rest/stationinfo/getRouteByStation`
- **Service**: `15000303`
- **Query Parameters**: `serviceKey` (required), `arsId` (required), `resultType` (optional: `json` / `xml`).
- **Key Response Fields (`msgBody.itemList[]`)**: `busRouteId`, `busRouteNm`, `busRouteAbrv`, `busRouteType`, `stBegin`, `stEnd`, `term`, `firstBusTm`, `lastBusTm`, `length`, `nextBus`.
- **Is it needed?** **No for live polling, optional for stop-setup UI.** `getStationByUid` already returns every route passing the stop *plus* live arrival times in a single call. `getRouteByStation` is only helpful if you want origin/destination names (`stBegin`, `stEnd`) when a user is picking routes in Settings.

---

### 1.6 Specific Route Arrival (Comparison) — `getArrInfoByRoute`
- **Endpoint**: `GET http://ws.bus.go.kr/api/rest/arrive/getArrInfoByRoute`
- **Service**: `15000314` (서울특별시_버스도착정보조회 서비스)
- **Query Parameters**: `serviceKey` (required), `stId` (required), `busRouteId` (required), `ord` (required — stop sequence index along the route), `resultType` (optional: `json` / `xml`).
- **Key Response Fields**: Same arrival payload family as `getStationByUid` (`arrmsg1`/`2`, `traTime1`/`2`, `vehId1`/`2`, `plainNo1`/`2`, `isArrive1`/`2`, `isLast1`/`2`, `busType1`/`2`, `firstTm`, `lastTm`, `term`).
- **Why `getStationByUid` is preferred**:
  1. `getStationByUid` fetches **all routes at a stop in 1 API call** (conserving the `data.go.kr` daily quota of 10,000 requests/day on dev accounts).
  2. `getArrInfoByRoute` requires an extra lookup to know `ord` (stop sequence) per route and consumes `N` calls per stop for `N` pinned routes.
  3. Calling `getStationByUid` only requires registering service `15000303`; you do not even need to apply for `15000314` unless you specifically need `plainNo1` (license plate number).

---

## Part 2: National TAGO Bus APIs (`https://apis.data.go.kr/1613000/...`)

All TAGO endpoints use `GET`, support HTTPS, and request JSON via `_type=json` (note the leading underscore, **not** `resultType`).

### 2.1 City Code List — `getCtyCodeList`
Returns the list of supported municipalities (`citycode`, `cityname`). Required before calling stop search or arrival endpoints.

- **Endpoint**: `GET https://apis.data.go.kr/1613000/BusSttnInfoInqireService/getCtyCodeList`
  - *(An identical `getCtyCodeList` operation also exists under `ArvlInfoInqireService/getCtyCodeList`.)*
- **Service**: `15098534` (or `15098530`)

#### Query Parameters
| Parameter | Type | Required | Description |
| --- | --- | :---: | --- |
| `serviceKey` | String | Yes | `data.go.kr` API key |
| `_type` | String | No | `json` or `xml` (default: `xml`) |

#### Response Fields (`response.body.items.item[]`)
| Field | Type | Description |
| --- | --- | --- |
| `citycode` | Int / String | Municipal city code (e.g., `25` = 대전광역시, `21` = 부산광역시, `31010` = 수원시) |
| `cityname` | String | City name (e.g., `"대전광역시"`) |

> **Seoul Exclusion**: Seoul Metropolitan City (`11`) is **not** served by TAGO's real-time bus arrival API (`ArvlInfoInqireService`). Always route Seoul stops through Seoul TOPIS (`ws.bus.go.kr`). Cache `getCtyCodeList` locally (e.g., 7–30 days) since city codes rarely change.

---

### 2.2 Stop Search by Name or Stop Number — `getSttnNoList`
Searches bus stops within a given `cityCode` by stop name (`nodeNm`) and/or public stop number (`nodeNo`).

- **Endpoint**: `GET https://apis.data.go.kr/1613000/BusSttnInfoInqireService/getSttnNoList`
- **Service**: `15098534` (국토교통부_(TAGO)_버스정류소정보)

#### Query Parameters
| Parameter | Type | Required | Description |
| --- | --- | :---: | --- |
| `serviceKey` | String | Yes | `data.go.kr` API key |
| `cityCode` | String | Yes | City code from `getCtyCodeList` (camelCase `cityCode`) |
| `nodeNm` | String | No | Stop name substring (UTF-8 URL-encoded, camelCase `nodeNm`) |
| `nodeNo` | String | No | Public stop number / ARS-ID (camelCase `nodeNo`) |
| `numOfRows` | Int | No | Page size (default `10`; set e.g. `50` for search) |
| `pageNo` | Int | No | 1-based page index (default `1`) |
| `_type` | String | No | `json` or `xml` |

#### Response Fields (`response.body.items.item[]`)
| Field | Type | Description |
| --- | --- | --- |
| `citycode` | Int | City code (lowercase in response!) |
| `nodeid` | String | Unique TAGO stop ID (e.g., `"DJB8001793"`, `"GGB206000516"`). **Primary key for arrivals.** |
| `nodenm` | String | Stop name (e.g., `"송강전통시장"`) |
| `nodeno` | Int / String | Public stop number (may be omitted/null for some rural stops) |
| `gpslati` | Double | WGS84 Latitude (e.g., `36.433742`) |
| `gpslong` | Double | WGS84 Longitude (e.g., `127.386321`) |

*(Bonus endpoint in the same service `15098534`: `getCrdntPrxmtSttnList` accepts `gpsLati` and `gpsLong` to find nearby stops by coordinates.)*

---

### 2.3 Routes Passing a Stop — `getSttnThrghRouteList`
Returns all bus routes scheduled to pass through a stop (even when no bus is currently approaching).

- **Endpoint**: `GET https://apis.data.go.kr/1613000/BusSttnInfoInqireService/getSttnThrghRouteList`
- **Service**: `15098534`

#### Query Parameters
| Parameter | Type | Required | Description |
| --- | --- | :---: | --- |
| `serviceKey` | String | Yes | `data.go.kr` API key |
| `cityCode` | String | Yes | City code (camelCase `cityCode`) |
| **`nodeid`** | String | Yes | **TRAP: all-lowercase `nodeid`** (unlike `ArvlInfoInqireService` which uses camelCase `nodeId`!). *(Confirmed from `data.go.kr` / TAGO `BusSttnInfoInqireService` docs; verify on first live call.)* |
| `numOfRows` | Int | No | Page size (default `10`; use `100` to avoid pagination truncation) |
| `pageNo` | Int | No | 1-based page index |
| `_type` | String | No | `json` or `xml` |

#### Response Fields (`response.body.items.item[]`)
| Field | Type | Description |
| --- | --- | --- |
| `routeid` | String | Unique TAGO route ID (e.g., `"DJB30300002"`) |
| `routeno` | String / Int | Route number (e.g., `"2"`, `"704"`, `"M4108"` — **JSON can return a bare number `2` or string `"M4108"`, so parse flexibly as String!**) |
| `routetp` | String | Route type label in Korean (e.g., `"급행버스"`, `"간선버스"`, `"지선버스"`, `"마을버스"`, `"일반버스"`, `"좌석버스"`) |
| `startnodenm` | String | Origin stop name |
| `endnodenm` | String | Terminus stop name |

---

### 2.4 All-Route Real-Time Arrivals at a Stop — `getSttnAcctoArvlPrearngeInfoList`
**Primary polling endpoint for nationwide (non-Seoul) stops.** Returns real-time arriving buses for all routes at a stop in one call.

- **Endpoint**: `GET https://apis.data.go.kr/1613000/ArvlInfoInqireService/getSttnAcctoArvlPrearngeInfoList`
- **Service**: `15098530` (국토교통부_(TAGO)_버스도착정보)

#### Query Parameters
| Parameter | Type | Required | Description |
| --- | --- | :---: | --- |
| `serviceKey` | String | Yes | `data.go.kr` API key |
| `cityCode` | String | Yes | City code (camelCase `cityCode`) |
| **`nodeId`** | String | Yes | **camelCase `nodeId`** (differs from `getSttnThrghRouteList`'s lowercase `nodeid`!) |
| `numOfRows` | Int | No | Page size (default `10`! **Always pass `numOfRows=100`** so busy stops aren't truncated at 10 arrivals) |
| `pageNo` | Int | No | 1-based page index (default `1`) |
| `_type` | String | No | `json` or `xml` |

#### Response Fields (`response.body.items.item[]`)
| Field | Type | Description |
| --- | --- | --- |
| `nodeid` | String | Stop ID |
| `nodenm` | String | Stop name |
| `routeid` | String | Route ID |
| `routeno` | String / Int | Route number (can be JSON number or string; parse as String) |
| `routetp` | String | Route type in Korean (e.g., `"급행버스"`, `"일반버스"`, `"마을버스"`) |
| `arrprevstationcnt` | Int | Remaining stops before this stop (e.g., `4`; `0` or `1` when imminent) |
| `arrtime` | Int | Estimated time to arrival in **seconds** (e.g., `269`) |
| `vehicletp` | String | Vehicle type in Korean (e.g., `"일반차량"`, `"저상버스"`; may be absent/empty for some regions) |

#### Critical Behavioral Notes
1. **Multiple approaching buses for the same route**: TAGO returns **one `item` object per approaching bus**, so the **same `routeid` can appear multiple times** in `item[]` (e.g., 1st bus in 3 min and 2nd bus in 18 min). Do **not** index the list by `routeid` directly; group by `routeid` and sort each route's arrivals ascending by `arrtime`.
2. **No `vehId` field**: Unlike Seoul TOPIS, TAGO does **not** expose a vehicle ID (`vehId`). Actual-arrival / departure tracking on TAGO must rely on `arrprevstationcnt` / `arrtime` countdown transitions rather than vehicle ID disappearance.
3. **Only actively approaching buses are returned**: Routes with no bus currently en route (or after service hours) are omitted from `item[]`. Combine with `getSttnThrghRouteList` if you want to display pinned routes with a `"도착 정보 없음"` / `"운행종료"` state.

#### Sample JSON Response (`getSttnAcctoArvlPrearngeInfoList`)
```json
{
  "response": {
    "header": {
      "resultCode": "00",
      "resultMsg": "NORMAL SERVICE."
    },
    "body": {
      "items": {
        "item": [
          {
            "arrprevstationcnt": 4,
            "arrtime": 269,
            "nodeid": "DJB8001793",
            "nodenm": "송강전통시장",
            "routeid": "DJB30300002",
            "routeno": 2,
            "routetp": "급행버스",
            "vehicletp": "저상버스"
          },
          {
            "arrprevstationcnt": 9,
            "arrtime": 810,
            "nodeid": "DJB8001793",
            "nodenm": "송강전통시장",
            "routeid": "DJB30300002",
            "routeno": 2,
            "routetp": "급행버스",
            "vehicletp": "일반차량"
          }
        ]
      },
      "numOfRows": 100,
      "pageNo": 1,
      "totalCount": 2
    }
  }
}
```

---

### 2.5 Specific-Route Real-Time Arrivals (Comparison) — `getSttnAcctoSpcifyRouteBusArvlPrearngeInfoList`
- **Endpoint**: `GET https://apis.data.go.kr/1613000/ArvlInfoInqireService/getSttnAcctoSpcifyRouteBusArvlPrearngeInfoList`
- **Service**: `15098530`
- **Query Parameters**: `serviceKey` (required), `cityCode` (required), `nodeId` (required), `routeId` (required), `numOfRows` (optional), `pageNo` (optional), `_type` (optional).
- **Preference**: Prefer `getSttnAcctoArvlPrearngeInfoList` (1 call per stop for all pinned routes) and filter client-side by pinned `routeid`s.

---

### 2.6 TAGO Envelope, Polymorphic `items` JSON Quirk & `data.go.kr` Gateway Errors

#### Standard TAGO Envelope
- `response.header.resultCode`: `"00"` on success (`resultMsg`: `"NORMAL SERVICE."`).
- `response.body`: `{ items, numOfRows, pageNo, totalCount }`.

#### Polymorphic `items` / `item` JSON Quirk (Must Handle!)
Because `data.go.kr` auto-converts XML to JSON, `response.body.items` changes its JSON type depending on `totalCount`:

| `totalCount` | Actual JSON for `response.body.items` |
| :---: | --- |
| `0` | `"items": ""` (an **empty JSON string**, or occasionally `{}` / `null`) |
| `1` | `"items": { "item": { ... } }` (`item` is a **single JSON object**, NOT an array!) |
| `> 1` | `"items": { "item": [ { ... }, { ... } ] }` (`item` is a **JSON array**) |

A naive `@Serializable data class Items(val item: List<T>)` **will crash** on `totalCount == 0` and `totalCount == 1`.

**Recommended `kotlinx.serialization` Serializer Pattern**:
```kotlin
class TagoItemsSerializer<T>(
    private val itemSerializer: KSerializer<T>,
) : KSerializer<List<T>> {
    override val descriptor: SerialDescriptor = ListSerializer(itemSerializer).descriptor

    override fun deserialize(decoder: Decoder): List<T> {
        val jsonDecoder = decoder as? JsonDecoder
            ?: error("TagoItemsSerializer only supports JSON")
        val element = jsonDecoder.decodeJsonElement()
        // Case 1: totalCount == 0 -> items is "" or JsonNull
        if (element !is JsonObject) return emptyList()
        val itemElement = element["item"] ?: return emptyList()
        return when (itemElement) {
            // Case 2: totalCount > 1 -> items.item is JsonArray
            is JsonArray -> itemElement.map {
                jsonDecoder.json.decodeFromJsonElement(itemSerializer, it)
            }
            // Case 3: totalCount == 1 -> items.item is a single JsonObject
            is JsonObject -> listOf(
                jsonDecoder.json.decodeFromJsonElement(itemSerializer, itemElement)
            )
            else -> emptyList()
        }
    }

    override fun serialize(encoder: Encoder, value: List<T>) {
        ListSerializer(itemSerializer).serialize(encoder, value)
    }
}
```
Also use a flexible string serializer (or `JsonPrimitive.content`) for `routeno` and `nodeno` in TAGO because `data.go.kr` emits pure-digit route numbers like `2` as JSON numbers and alphanumeric ones like `"M4108"` as JSON strings.

#### `data.go.kr` Gateway XML Error Responses
When the `data.go.kr` API gateway itself rejects a request (applies to **both** TOPIS and TAGO), it returns **XML** even if `resultType=json` or `_type=json` was passed:

```xml
<OpenAPI_ServiceResponse>
  <cmmMsgHeader>
    <errMsg>SERVICE ERROR</errMsg>
    <returnAuthMsg>SERVICE_KEY_IS_NOT_REGISTERED_ERROR</returnAuthMsg>
    <returnReasonCode>30</returnReasonCode>
  </cmmMsgHeader>
</OpenAPI_ServiceResponse>
```

**Common `returnReasonCode` Values**:
| Code | `returnAuthMsg` | Meaning |
| :---: | --- | --- |
| `01` | `APPLICATION_ERROR` | Internal server error |
| `02` | `TIMEOUT_ERROR` | Backend timeout |
| `03` | `NODATA_ERROR` | No data (provider-dependent) |
| `04` | `HTTP_ERROR` | Invalid URL / HTTP error |
| `10` | `INVALID_REQUEST_PARAMETER_ERROR` | Invalid query parameter value |
| `11` | `NO_MANDATORY_REQUEST_PARAMETERS_ERROR` | Missing required query parameter |
| `12` | `NO_OPENAPI_SERVICE_ERROR` | Service does not exist or deprecated |
| `20` | `SERVICE_ACCESS_DENIED_ERROR` | API not applied/approved for this key, or suspended |
| `22` | `LIMITED_NUMBER_OF_SERVICE_REQUESTS_EXCEEDS_ERROR` | Daily traffic quota exceeded (default dev quota: 10,000/day) |
| `30` | `SERVICE_KEY_IS_NOT_REGISTERED_ERROR` | Wrong key, newly issued key not yet propagated (~1–2h), or **double-encoded `serviceKey`** |
| `31` | `DEADLINE_HAS_EXPIRED_ERROR` | API usage period expired |
| `32` | `UNREGISTERED_IP_ERROR` | Caller IP not whitelisted (for IP-restricted services) |

**Client Rule**: Before passing a response body to `Json.decodeFromString`, check if the trimmed body starts with `<` (e.g., `<OpenAPI_ServiceResponse>`). If so, extract `<returnReasonCode>` and `<returnAuthMsg>` and surface a typed `DataGoKrGatewayException` instead of a cryptic `SerializationException`.

---

## Part 3: Cross-Cutting Implementation Notes (OkHttp + `kotlinx.serialization`)

### 3.1 `serviceKey` Encoding Pitfall (OkHttp)
`data.go.kr` displays two keys in My Page:
- **일반 인증키 (Encoding)**: Already percent-encoded (contains `%2B`, `%2F`, `%3D`).
- **일반 인증키 (Decoding)**: Raw Base64 string (contains `+`, `/`, `=`).

**Trap**: Passing the **Encoding** key into OkHttp's `addQueryParameter("serviceKey", key)` double-encodes `%` into `%25`, causing `returnReasonCode = 30` (`SERVICE_KEY_IS_NOT_REGISTERED_ERROR`).

**Best Practice in OkHttp**:
- Store the **Decoding (raw)** key in config/BuildConfig and pass it via `HttpUrl.Builder.addQueryParameter("serviceKey", decodedKey)` (OkHttp percent-encodes `+`, `/`, `=` once cleanly).
- *Alternative*: If storing the **Encoding** key, you **must** use `addEncodedQueryParameter("serviceKey", encodedKey)` — never `addQueryParameter`.
- Never mix the two; validate on startup or detect `%2B`/`%2F`/`%3D` if user-entered.

### 3.2 Parameter Casing Traps Summary
| API | Endpoint | Stop ID Param | City Code Param | Format Param |
| --- | --- | --- | --- | --- |
| Seoul TOPIS | `getStationByName` | `stSrch` (name) | N/A | `resultType=json` |
| Seoul TOPIS | `getStationByUid` | `arsId` | N/A | `resultType=json` |
| Seoul TOPIS | `getRouteByStation` | `arsId` | N/A | `resultType=json` |
| Seoul TOPIS | `getArrInfoByRoute` | `stId`, `busRouteId`, `ord` | N/A | `resultType=json` |
| National TAGO | `getCtyCodeList` | N/A | N/A | `_type=json` |
| National TAGO | `getSttnNoList` | `nodeNm` / `nodeNo` | `cityCode` | `_type=json` |
| National TAGO | `getSttnThrghRouteList` | **`nodeid`** (all lowercase!) | `cityCode` | `_type=json` |
| National TAGO | `getSttnAcctoArvlPrearngeInfoList` | **`nodeId`** (camelCase!) | `cityCode` | `_type=json` |
| National TAGO | `getSttnAcctoSpcifyRouteBusArvlPrearngeInfoList` | **`nodeId`**, `routeId` | `cityCode` | `_type=json` |

### 3.3 Unified Domain Model Mapping Table

| Unified Domain Field | Seoul TOPIS (`getStationByUid` / `getStationByName`) | National TAGO (`getSttnAcctoArvlPrearngeInfoList` / `getSttnNoList`) |
| --- | --- | --- |
| **Stop** | | |
| `provider` | `BusProvider.SEOUL_TOPIS` | `BusProvider.NATIONAL_TAGO` |
| `stopId` | `arsId` (primary) / `stId` (secondary) | `nodeid` |
| `cityCode` | `"11"` (implicit / Seoul) | `citycode` |
| `stopName` | `stNm` | `nodenm` |
| `stopNumber` | `arsId` | `nodeno?.toString()` |
| `latitude` / `longitude` | `tmY.toDouble()` / `tmX.toDouble()` | `gpslati` / `gpslong` |
| **Route** | | |
| `routeId` | `busRouteId` | `routeid` |
| `routeName` | `busRouteAbrv` (fallback `rtNm`) | `routeno.toString()` |
| `routeType` | Mapped from numeric `routeType` (`"0"`–`"15"`) | Mapped from Korean `routetp` (`"간선버스"`, `"지선버스"`, etc.) |
| `direction` | `adirection` / `nxtStn` | `endnodenm` (from `getSttnThrghRouteList`) |
| **LiveBusArrival** (ordered list per route, 1st & 2nd bus) | | |
| `etaSeconds` | `traTime1.toIntOrNull()`, `traTime2.toIntOrNull()` | `arrtime` (grouped by `routeid`, sorted ascending) |
| `remainingStops` | Parsed from `[N번째 전]` in `arrmsg1`/`2` (or `staOrd - sectOrd1`) | `arrprevstationcnt` |
| `status` | Derived from `isArrive1/2`, `arrmsg1/2` (`곧 도착`, `출발대기`, `운행종료`) | `ARRIVING_SOON` if `arrprevstationcnt <= 1` or `arrtime <= 60`, else `IN_TRANSIT` |
| `vehicleId` | `vehId1`, `vehId2` (nullable if `"0"`) | `null` (not provided by TAGO) |
| `isLowFloor` | `busType1 == "1"`, `busType2 == "1"` | `vehicletp == "저상버스"` |
| `isLastBus` | `isLast1 == "1"`, `isLast2 == "1"` | `null` (not provided by TAGO) |
| `crowding` | `reride_Num1`/`congestion` (when `rerdie_Div1 == "4"`) | `null` (not provided by TAGO) |

### 3.4 Items Requiring Live Verification on First API Call
Before locking down data classes in production, run one live curl/OkHttp request against each provider and confirm:
1. **TOPIS `getStationByUid` crowding field names**: Confirm exact JSON keys (`congestion` vs `congestion1`/`congestion2`, `rerdie_Div1` vs `rerdieDiv1`, `reride_Num1` vs `rerideNum1`).
2. **TOPIS `headerCd` error codes**: Confirm exact `headerCd` values for "no results" (`"4"`) and invalid parameter errors against live `ws.bus.go.kr` responses.
3. **TAGO `getSttnThrghRouteList` parameter casing**: Confirm lowercase `nodeid` vs camelCase `nodeId` on live `apis.data.go.kr/1613000/BusSttnInfoInqireService/getSttnThrghRouteList`.
4. **TOPIS `firstTm`/`lastTm` & `nxtStn` formats**: Confirm whether `firstTm` is `HHmm` or `YYYYMMDDHHmmss` and whether `nxtStn` is stop name or stop sequence in `getStationByUid`.
