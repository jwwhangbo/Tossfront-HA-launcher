package com.jwwhangbo.tossfront_custom_launcher.ha

import com.jwwhangbo.tossfront_custom_launcher.core.log.NoOpAppLogger
import com.jwwhangbo.tossfront_custom_launcher.ha.auth.HaOAuthClient
import com.jwwhangbo.tossfront_custom_launcher.ha.discovery.NsdDiscoveryEngine
import com.jwwhangbo.tossfront_custom_launcher.ha.discovery.NsdPlatformAdapter
import com.jwwhangbo.tossfront_custom_launcher.ha.discovery.NsdServiceRef
import com.jwwhangbo.tossfront_custom_launcher.ha.discovery.ResolvedNsdService
import com.jwwhangbo.tossfront_custom_launcher.ha.internal.DefaultHaWeatherRepository
import com.jwwhangbo.tossfront_custom_launcher.ha.model.ConnectionState
import com.jwwhangbo.tossfront_custom_launcher.ha.model.EntityDisplayMetadata
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaControlException
import com.jwwhangbo.tossfront_custom_launcher.ha.model.WeatherCondition
import com.jwwhangbo.tossfront_custom_launcher.ha.model.WeatherForecastType
import com.jwwhangbo.tossfront_custom_launcher.ha.store.EncryptedPayload
import com.jwwhangbo.tossfront_custom_launcher.ha.store.HaLocalStore
import com.jwwhangbo.tossfront_custom_launcher.ha.store.PersistedActiveSession
import com.jwwhangbo.tossfront_custom_launcher.ha.store.TokenCipher
import com.jwwhangbo.tossfront_custom_launcher.ha.ws.HaWebSocketSession
import com.jwwhangbo.tossfront_custom_launcher.ha.ws.WifiNetworkMonitor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

class HaWeatherRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var okHttpClient: OkHttpClient
    private lateinit var testScope: CoroutineScope

    private class FakeTokenCipher : TokenCipher {
        override fun encrypt(plaintext: String): EncryptedPayload =
            EncryptedPayload("iv", Base64.getEncoder().encodeToString(plaintext.toByteArray()))

        override fun decrypt(payload: EncryptedPayload): String =
            Base64.getDecoder().decode(payload.ciphertextBase64).toString(Charsets.UTF_8)
    }

    private class NoOpWifiMonitor : WifiNetworkMonitor {
        override val isWifiConnected: Flow<Boolean> = emptyFlow()
    }

    private class NoOpNsdAdapter : NsdPlatformAdapter {
        override fun discoverServices(serviceType: String): Flow<NsdServiceRef> = emptyFlow()
        override suspend fun resolveService(ref: NsdServiceRef): ResolvedNsdService? = null
    }

    @Before
    fun setUp() {
        okHttpClient = OkHttpClient.Builder().build()
        testScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    @After
    fun tearDown() {
        testScope.cancel()
    }

    @Test
    fun `maps all standard weather conditions, unavailable, unknown, and supported_features bitmasks`() {
        val expected = mapOf(
            "clear-night" to WeatherCondition.CLEAR_NIGHT,
            "cloudy" to WeatherCondition.CLOUDY,
            "exceptional" to WeatherCondition.EXCEPTIONAL,
            "fog" to WeatherCondition.FOG,
            "hail" to WeatherCondition.HAIL,
            "lightning" to WeatherCondition.LIGHTNING,
            "lightning-rainy" to WeatherCondition.LIGHTNING_RAINY,
            "partlycloudy" to WeatherCondition.PARTLY_CLOUDY,
            "pouring" to WeatherCondition.POURING,
            "rainy" to WeatherCondition.RAINY,
            "snowy" to WeatherCondition.SNOWY,
            "snowy-rainy" to WeatherCondition.SNOWY_RAINY,
            "sunny" to WeatherCondition.SUNNY,
            "windy" to WeatherCondition.WINDY,
            "windy-variant" to WeatherCondition.WINDY_VARIANT,
            "unavailable" to WeatherCondition.UNAVAILABLE,
            "unknown" to WeatherCondition.UNAVAILABLE,
            "" to WeatherCondition.UNAVAILABLE,
            "   " to WeatherCondition.UNAVAILABLE,
            "volcanic-ash" to WeatherCondition.UNKNOWN,
        )
        for ((raw, condition) in expected) {
            assertEquals("Mismatch for '$raw'", condition, WeatherCondition.fromHaState(raw))
        }
        assertEquals(WeatherCondition.UNAVAILABLE, WeatherCondition.fromHaState(null))

        assertEquals(emptySet<WeatherForecastType>(), WeatherForecastType.fromSupportedFeatures(null))
        assertEquals(emptySet<WeatherForecastType>(), WeatherForecastType.fromSupportedFeatures(0))
        assertEquals(setOf(WeatherForecastType.DAILY), WeatherForecastType.fromSupportedFeatures(1))
        assertEquals(setOf(WeatherForecastType.HOURLY), WeatherForecastType.fromSupportedFeatures(2))
        assertEquals(setOf(WeatherForecastType.TWICE_DAILY), WeatherForecastType.fromSupportedFeatures(4))
        assertEquals(
            setOf(WeatherForecastType.DAILY, WeatherForecastType.HOURLY),
            WeatherForecastType.fromSupportedFeatures(3),
        )
        assertEquals(
            setOf(WeatherForecastType.DAILY, WeatherForecastType.HOURLY, WeatherForecastType.TWICE_DAILY),
            WeatherForecastType.fromSupportedFeatures(7),
        )
        assertEquals(600_000L, DefaultHaWeatherRepository.DEFAULT_REFRESH_INTERVAL_MS)
    }

    @Test
    fun `observes pinned weather in order, decodes attributes and live state_changed, fetches forecasts on demand, and fast-fails invalid requests`() = runBlocking {
        val sentServiceCalls = CopyOnWriteArrayList<JsonObject>()
        val serverSocketRef = AtomicReference<WebSocket?>()
        val failNextCall = AtomicBoolean(false)
        val clock = AtomicLong(1_700_000_000_000L)

        val initialStatesJson = """
            [
              {
                "entity_id": "weather.forecast_home",
                "state": "partlycloudy",
                "attributes": {
                  "friendly_name": "Forecast Home",
                  "temperature": 21.5,
                  "temperature_unit": "°C",
                  "apparent_temperature": 20.8,
                  "dew_point": 12.1,
                  "humidity": 58,
                  "pressure": 1013.2,
                  "pressure_unit": "hPa",
                  "wind_speed": 14.4,
                  "wind_speed_unit": "km/h",
                  "wind_bearing": 215.0,
                  "wind_gust_speed": 22.0,
                  "cloud_coverage": 40.0,
                  "uv_index": 3.5,
                  "visibility": 10.0,
                  "visibility_unit": "km",
                  "precipitation_unit": "mm",
                  "ozone": 290.0,
                  "supported_features": 3
                }
              },
              {
                "entity_id": "weather.custom_station",
                "state": "dust-storm",
                "attributes": {
                  "friendly_name": "Custom Station",
                  "temperature": 28.0,
                  "wind_bearing": "NW",
                  "supported_features": 0
                }
              },
              {
                "entity_id": "weather.offline_sensor",
                "state": "unavailable",
                "attributes": {
                  "friendly_name": "Offline Weather",
                  "supported_features": 7
                }
              }
            ]
        """.trimIndent()

        val wsServer = MockWebServer()
        wsServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.path == "/api/websocket") {
                    return MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            serverSocketRef.set(webSocket)
                            webSocket.send("""{"type":"auth_required"}""")
                        }

                        override fun onMessage(webSocket: WebSocket, text: String) {
                            val obj = Json.parseToJsonElement(text).jsonObject
                            val type = obj["type"]?.jsonPrimitive?.content.orEmpty()
                            val id = obj["id"]?.jsonPrimitive?.int
                            when (type) {
                                "auth" -> webSocket.send("""{"type":"auth_ok"}""")
                                "get_config" -> webSocket.send("""{"id":$id,"type":"result","success":true,"result":{"location_name":"Home","version":"2025.2.0"}}""")
                                "get_states" -> webSocket.send("""{"id":$id,"type":"result","success":true,"result":$initialStatesJson}""")
                                "subscribe_events" -> webSocket.send("""{"id":$id,"type":"result","success":true,"result":null}""")
                                "call_service" -> {
                                    sentServiceCalls.add(obj)
                                    if (failNextCall.getAndSet(false)) {
                                        webSocket.send("""{"id":$id,"type":"result","success":false,"error":{"code":"service_error","message":"Forecast backend error"}}""")
                                        return
                                    }
                                    val serviceData = obj["service_data"]!!.jsonObject
                                    val entityId = serviceData["entity_id"]!!.jsonPrimitive.content
                                    val forecastType = serviceData["type"]!!.jsonPrimitive.content
                                    val entriesJson = if (forecastType == "daily") {
                                        """
                                        [
                                          {
                                            "datetime": "2026-12-18T00:00:00+09:00",
                                            "condition": "sunny",
                                            "temperature": 12.0,
                                            "templow": 3.0,
                                            "apparent_temperature": 11.0,
                                            "precipitation": 0.0,
                                            "precipitation_probability": 10,
                                            "humidity": 45,
                                            "pressure": 1020.0,
                                            "wind_speed": 8.5,
                                            "wind_bearing": 180.0,
                                            "wind_gust_speed": 14.0,
                                            "cloud_coverage": 15.0,
                                            "uv_index": 4.0,
                                            "is_daytime": true
                                          }
                                        ]
                                        """.trimIndent()
                                    } else {
                                        """
                                        [
                                          {
                                            "datetime": "2026-12-17T22:00:00+09:00",
                                            "condition": "clear-night",
                                            "temperature": 18.0,
                                            "precipitation_probability": 5,
                                            "is_daytime": false
                                          }
                                        ]
                                        """.trimIndent()
                                    }
                                    webSocket.send(
                                        """{"id":$id,"type":"result","success":true,"result":{"response":{"$entityId":{"forecast":$entriesJson}}}}""",
                                    )
                                }
                            }
                        }

                        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                            webSocket.close(code, reason)
                        }
                    })
                }
                return MockResponse().setResponseCode(404)
            }
        }
        wsServer.start()

        try {
            val baseUrl = wsServer.url("/").toString().trimEnd('/')
            val store = HaLocalStore.createForFile(File(tempFolder.root, "weather1.json"), testScope, NoOpAppLogger)
            val cipher = FakeTokenCipher()
            store.saveActiveSession(
                PersistedActiveSession(
                    serverId = "uuid-weather",
                    mdnsUuid = null,
                    baseUrl = baseUrl,
                    locationName = "Home",
                    version = "2025.2.0",
                    clientId = "http://127.0.0.1:46100",
                    encryptedAccessToken = cipher.encrypt("tok"),
                    encryptedRefreshToken = cipher.encrypt("ref"),
                    accessTokenExpiresAtEpochMs = Long.MAX_VALUE,
                ),
            )
            store.setPinnedEntityIds(
                serverId = "uuid-weather",
                entityIds = listOf("weather.custom_station", "weather.forecast_home", "weather.missing_city"),
                metadataForNewPins = mapOf(
                    "weather.custom_station" to EntityDisplayMetadata("옥상 기상대", "옥상"),
                    "weather.forecast_home" to EntityDisplayMetadata("우리집 날씨", "거실"),
                    "weather.missing_city" to EntityDisplayMetadata("제주 날씨", "여행"),
                ),
            )

            val wsSession = HaWebSocketSession(
                okHttpClient = okHttpClient,
                oauthClient = HaOAuthClient(okHttpClient, NoOpAppLogger),
                localStore = store,
                tokenCipher = cipher,
                discoveryEngine = NsdDiscoveryEngine(NoOpNsdAdapter(), testScope, NoOpAppLogger),
                wifiMonitor = NoOpWifiMonitor(),
                scope = testScope,
                logger = NoOpAppLogger,
            )
            val repo = DefaultHaWeatherRepository(
                wsSession = wsSession,
                localStore = store,
                scope = testScope,
                logger = NoOpAppLogger,
                refreshIntervalMs = 600_000L,
                clockMs = { clock.get() },
            )

            // Fast-fail Disconnected before connecting
            assertTrue(
                repo.getForecast("weather.forecast_home", WeatherForecastType.DAILY).exceptionOrNull()
                    is HaControlException.Disconnected,
            )
            assertTrue(
                repo.refreshPinnedWeather().exceptionOrNull() is HaControlException.Disconnected,
            )

            wsSession.start()
            withTimeout(5_000L) {
                wsSession.connectionState.filterIsInstance<ConnectionState.Connected>().first()
            }

            // Wait for initial periodic refresh to populate daily + hourly for pinned weather.forecast_home
            val pinned = withTimeout(5_000L) {
                repo.observePinnedWeather().first { list ->
                    val home = list.firstOrNull { it.entityId == "weather.forecast_home" }
                    home != null &&
                        WeatherForecastType.DAILY in home.forecasts &&
                        WeatherForecastType.HOURLY in home.forecasts
                }
            }
            assertEquals(
                listOf("weather.custom_station", "weather.forecast_home", "weather.missing_city"),
                pinned.map { it.entityId },
            )

            // Verify unknown non-blank state preserves rawCondition and isAvailable = true
            val custom = pinned[0]
            assertEquals("옥상 기상대", custom.name)
            assertEquals("옥상", custom.area)
            assertEquals(WeatherCondition.UNKNOWN, custom.condition)
            assertEquals("dust-storm", custom.rawCondition)
            assertTrue(custom.isAvailable)
            assertNull(custom.windBearing) // string "NW" tolerated without breaking decode

            // Verify full measurement decoding + local metadata + cached forecasts
            val home = pinned[1]
            assertEquals("우리집 날씨", home.name)
            assertEquals("거실", home.area)
            assertEquals(WeatherCondition.PARTLY_CLOUDY, home.condition)
            assertEquals("partlycloudy", home.rawCondition)
            assertTrue(home.isAvailable)
            assertEquals(21.5, home.temperature!!, 0.001)
            assertEquals("°C", home.temperatureUnit)
            assertEquals(20.8, home.apparentTemperature!!, 0.001)
            assertEquals(12.1, home.dewPoint!!, 0.001)
            assertEquals(58.0, home.humidity!!, 0.001)
            assertEquals(1013.2, home.pressure!!, 0.001)
            assertEquals("hPa", home.pressureUnit)
            assertEquals(14.4, home.windSpeed!!, 0.001)
            assertEquals("km/h", home.windSpeedUnit)
            assertEquals(215.0, home.windBearing!!, 0.001)
            assertEquals(22.0, home.windGustSpeed!!, 0.001)
            assertEquals(40.0, home.cloudCoverage!!, 0.001)
            assertEquals(3.5, home.uvIndex!!, 0.001)
            assertEquals(10.0, home.visibility!!, 0.001)
            assertEquals("km", home.visibilityUnit)
            assertEquals("mm", home.precipitationUnit)
            assertEquals(290.0, home.ozone!!, 0.001)
            assertEquals(
                setOf(WeatherForecastType.DAILY, WeatherForecastType.HOURLY),
                home.supportedForecastTypes,
            )

            val dailyEntry = home.forecasts[WeatherForecastType.DAILY]!!.entries.single()
            assertEquals(WeatherCondition.SUNNY, dailyEntry.condition)
            assertEquals(12.0, dailyEntry.temperature!!, 0.001)
            assertEquals(3.0, dailyEntry.temperatureLow!!, 0.001)
            assertEquals(10.0, dailyEntry.precipitationProbability!!, 0.001)
            assertEquals(true, dailyEntry.isDaytime)

            // Verify offline pinned placeholder
            val missing = pinned[2]
            assertEquals("제주 날씨", missing.name)
            assertEquals("여행", missing.area)
            assertEquals(WeatherCondition.UNAVAILABLE, missing.condition)
            assertFalse(missing.isAvailable)

            // Verify return_response = true on call_service frames
            assertTrue(sentServiceCalls.isNotEmpty())
            val firstCall = sentServiceCalls.first()
            assertEquals("weather", firstCall["domain"]?.jsonPrimitive?.content)
            assertEquals("get_forecasts", firstCall["service"]?.jsonPrimitive?.content)
            assertEquals(true, firstCall["return_response"]?.jsonPrimitive?.boolean)

            // On-demand getForecast + refreshWeather updates fetchedAtEpochMs
            clock.set(1_700_000_123_000L)
            val refreshedDaily = repo.getForecast("weather.forecast_home", WeatherForecastType.DAILY).getOrThrow()
            assertEquals(1_700_000_123_000L, refreshedDaily.fetchedAtEpochMs)

            clock.set(1_700_000_456_000L)
            val refreshedWeather = repo.refreshWeather("weather.forecast_home").getOrThrow()
            assertEquals(1_700_000_456_000L, refreshedWeather.forecasts[WeatherForecastType.HOURLY]!!.fetchedAtEpochMs)

            // Live state_changed updates observeWeather
            serverSocketRef.get()!!.send(
                """{"type":"event","event":{"event_type":"state_changed","data":{"entity_id":"weather.forecast_home","new_state":{"entity_id":"weather.forecast_home","state":"rainy","attributes":{"friendly_name":"Forecast Home","temperature":16.0,"temperature_unit":"°C","supported_features":3}}}}}""",
            )
            val updated = withTimeout(5_000L) {
                repo.observeWeather("weather.forecast_home").first { it?.condition == WeatherCondition.RAINY }
            }
            assertEquals(16.0, updated!!.temperature!!, 0.001)

            // Fast-fail validation sends zero WS traffic
            val countBeforeFastFail = sentServiceCalls.size
            assertTrue(
                repo.getForecast("weather.forecast_home", WeatherForecastType.TWICE_DAILY).exceptionOrNull()
                    is HaControlException.UnsupportedCapability,
            )
            assertTrue(
                repo.getForecast("weather.does_not_exist", WeatherForecastType.DAILY).exceptionOrNull()
                    is HaControlException.EntityNotFound,
            )
            assertTrue(
                repo.getForecast("light.not_weather", WeatherForecastType.DAILY).exceptionOrNull()
                    is HaControlException.EntityNotFound,
            )
            assertTrue(
                repo.getForecast("weather.offline_sensor", WeatherForecastType.DAILY).exceptionOrNull()
                    is HaControlException.EntityUnavailable,
            )
            assertEquals(countBeforeFastFail, sentServiceCalls.size)

            // ServerRejected mapping
            failNextCall.set(true)
            val rejected = repo.getForecast("weather.forecast_home", WeatherForecastType.DAILY).exceptionOrNull()
            assertTrue(rejected is HaControlException.ServerRejected)
            assertEquals("service_error", (rejected as HaControlException.ServerRejected).code)

            // Cache retains last good forecast after transient failure
            val afterError = repo.observeWeather("weather.forecast_home").first()!!
            assertTrue(WeatherForecastType.DAILY in afterError.forecasts)

            wsSession.stop()
        } finally {
            wsServer.shutdown()
        }
    }

    @Test
    fun `runs periodic refresh, deduplicates concurrent fetches, stops on unpin or disconnect, and clears cache on sign-out`() = runBlocking {
        val dailyCallCount = AtomicInteger(0)
        val failPeriodic = AtomicBoolean(false)
        val holdNextCall = AtomicBoolean(false)
        val releaseHeldCall = CompletableDeferred<Unit>()
        val heldCallStarted = CompletableDeferred<Unit>()

        val wsServer = MockWebServer()
        wsServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.path == "/api/websocket") {
                    return MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            webSocket.send("""{"type":"auth_required"}""")
                        }

                        override fun onMessage(webSocket: WebSocket, text: String) {
                            val obj = Json.parseToJsonElement(text).jsonObject
                            val type = obj["type"]?.jsonPrimitive?.content.orEmpty()
                            val id = obj["id"]?.jsonPrimitive?.int
                            when (type) {
                                "auth" -> webSocket.send("""{"type":"auth_ok"}""")
                                "get_config" -> webSocket.send("""{"id":$id,"type":"result","success":true,"result":{"location_name":"Home","version":"2025.2.0"}}""")
                                "get_states" -> webSocket.send("""{"id":$id,"type":"result","success":true,"result":[{"entity_id":"weather.home","state":"sunny","attributes":{"friendly_name":"Home","supported_features":1}}]}""")
                                "subscribe_events" -> webSocket.send("""{"id":$id,"type":"result","success":true,"result":null}""")
                                "call_service" -> {
                                    val count = dailyCallCount.incrementAndGet()
                                    if (holdNextCall.getAndSet(false)) {
                                        testScope.launch {
                                            heldCallStarted.complete(Unit)
                                            releaseHeldCall.await()
                                            webSocket.send(
                                                """{"id":$id,"type":"result","success":true,"result":{"response":{"weather.home":{"forecast":[{"datetime":"2026-12-18T00:00:00+09:00","condition":"sunny","temperature":$count}]}}}}""",
                                            )
                                        }
                                        return
                                    }
                                    if (failPeriodic.get()) {
                                        webSocket.send("""{"id":$id,"type":"result","success":false,"error":{"code":"transient","message":"busy"}}""")
                                    } else {
                                        webSocket.send(
                                            """{"id":$id,"type":"result","success":true,"result":{"response":{"weather.home":{"forecast":[{"datetime":"2026-12-18T00:00:00+09:00","condition":"sunny","temperature":$count}]}}}}""",
                                        )
                                    }
                                }
                            }
                        }

                        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                            webSocket.close(code, reason)
                        }
                    })
                }
                return MockResponse().setResponseCode(404)
            }
        }
        wsServer.start()

        try {
            val baseUrl = wsServer.url("/").toString().trimEnd('/')
            val store = HaLocalStore.createForFile(File(tempFolder.root, "weather2.json"), testScope, NoOpAppLogger)
            val cipher = FakeTokenCipher()
            store.saveActiveSession(
                PersistedActiveSession(
                    serverId = "uuid-periodic",
                    mdnsUuid = null,
                    baseUrl = baseUrl,
                    locationName = "Home",
                    version = "2025.2.0",
                    clientId = "http://127.0.0.1:46101",
                    encryptedAccessToken = cipher.encrypt("tok"),
                    encryptedRefreshToken = cipher.encrypt("ref"),
                    accessTokenExpiresAtEpochMs = Long.MAX_VALUE,
                ),
            )
            store.setPinnedEntityIds(
                serverId = "uuid-periodic",
                entityIds = listOf("weather.home"),
                metadataForNewPins = mapOf("weather.home" to EntityDisplayMetadata("Home", null)),
            )

            val wsSession = HaWebSocketSession(
                okHttpClient = okHttpClient,
                oauthClient = HaOAuthClient(okHttpClient, NoOpAppLogger),
                localStore = store,
                tokenCipher = cipher,
                discoveryEngine = NsdDiscoveryEngine(NoOpNsdAdapter(), testScope, NoOpAppLogger),
                wifiMonitor = NoOpWifiMonitor(),
                scope = testScope,
                logger = NoOpAppLogger,
            )
            val repo = DefaultHaWeatherRepository(
                wsSession = wsSession,
                localStore = store,
                scope = testScope,
                logger = NoOpAppLogger,
                refreshIntervalMs = 120L,
            )

            wsSession.start()
            withTimeout(5_000L) {
                wsSession.connectionState.filterIsInstance<ConnectionState.Connected>().first()
            }

            // Periodic refresh fires initially and then repeats on interval
            withTimeout(5_000L) {
                while (dailyCallCount.get() < 2) {
                    delay(20L)
                }
            }
            val cachedBeforeFailure = repo.observeWeather("weather.home").first()!!
                .forecasts[WeatherForecastType.DAILY]!!

            // Transient failure retains prior cached forecast
            failPeriodic.set(true)
            val countAtFailureStart = dailyCallCount.get()
            withTimeout(5_000L) {
                while (dailyCallCount.get() <= countAtFailureStart) {
                    delay(20L)
                }
            }
            val cachedDuringFailure = repo.observeWeather("weather.home").first()!!
                .forecasts[WeatherForecastType.DAILY]!!
            assertEquals(cachedBeforeFailure, cachedDuringFailure)
            failPeriodic.set(false)

            // Unpinning stops periodic refresh
            store.setPinnedEntityIds(
                serverId = "uuid-periodic",
                entityIds = emptyList(),
                metadataForNewPins = emptyMap(),
            )
            delay(80L)
            val countAfterUnpin = dailyCallCount.get()
            delay(300L)
            assertEquals(countAfterUnpin, dailyCallCount.get())

            // Concurrent on-demand requests for same (entityId, type) are deduplicated into 1 WS call
            val countBeforeDedup = dailyCallCount.get()
            holdNextCall.set(true)
            val firstReq = async { repo.getForecast("weather.home", WeatherForecastType.DAILY) }
            withTimeout(5_000L) { heldCallStarted.await() }
            val secondReq = async { repo.getForecast("weather.home", WeatherForecastType.DAILY) }
            delay(40L)
            releaseHeldCall.complete(Unit)

            val firstRes = firstReq.await().getOrThrow()
            val secondRes = secondReq.await().getOrThrow()
            assertEquals(firstRes, secondRes)
            assertEquals(countBeforeDedup + 1, dailyCallCount.get())

            // Sign-out clears in-memory forecast cache
            store.clearActiveSession()
            val afterSignOut = withTimeout(5_000L) {
                repo.observeWeather("weather.home").first { it != null && it.forecasts.isEmpty() }
            }
            assertTrue(afterSignOut!!.forecasts.isEmpty())

            wsSession.stop()
        } finally {
            wsServer.shutdown()
        }
    }

    @Test
    fun `fails with CommandTimeout when Home Assistant never responds to weather get_forecasts`() = runBlocking {
        val wsServer = MockWebServer()
        wsServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.path == "/api/websocket") {
                    return MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            webSocket.send("""{"type":"auth_required"}""")
                        }

                        override fun onMessage(webSocket: WebSocket, text: String) {
                            val obj = Json.parseToJsonElement(text).jsonObject
                            val type = obj["type"]?.jsonPrimitive?.content.orEmpty()
                            val id = obj["id"]?.jsonPrimitive?.int
                            when (type) {
                                "auth" -> webSocket.send("""{"type":"auth_ok"}""")
                                "get_config" -> webSocket.send("""{"id":$id,"type":"result","success":true,"result":{"location_name":"Home","version":"2025.2.0"}}""")
                                "get_states" -> webSocket.send("""{"id":$id,"type":"result","success":true,"result":[{"entity_id":"weather.slow","state":"cloudy","attributes":{"supported_features":1}}]}""")
                                "subscribe_events" -> webSocket.send("""{"id":$id,"type":"result","success":true,"result":null}""")
                                // Intentionally never respond to call_service
                            }
                        }

                        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                            webSocket.close(code, reason)
                        }
                    })
                }
                return MockResponse().setResponseCode(404)
            }
        }
        wsServer.start()

        try {
            val baseUrl = wsServer.url("/").toString().trimEnd('/')
            val store = HaLocalStore.createForFile(File(tempFolder.root, "weather_timeout.json"), testScope, NoOpAppLogger)
            val cipher = FakeTokenCipher()
            store.saveActiveSession(
                PersistedActiveSession(
                    serverId = "uuid-weather-timeout",
                    mdnsUuid = null,
                    baseUrl = baseUrl,
                    locationName = "Home",
                    version = "2025.2.0",
                    clientId = "http://127.0.0.1:46102",
                    encryptedAccessToken = cipher.encrypt("tok"),
                    encryptedRefreshToken = cipher.encrypt("ref"),
                    accessTokenExpiresAtEpochMs = Long.MAX_VALUE,
                ),
            )

            val wsSession = HaWebSocketSession(
                okHttpClient = okHttpClient,
                oauthClient = HaOAuthClient(okHttpClient, NoOpAppLogger),
                localStore = store,
                tokenCipher = cipher,
                discoveryEngine = NsdDiscoveryEngine(NoOpNsdAdapter(), testScope, NoOpAppLogger),
                wifiMonitor = NoOpWifiMonitor(),
                scope = testScope,
                logger = NoOpAppLogger,
                commandTimeoutMs = 200L,
            )
            val repo = DefaultHaWeatherRepository(
                wsSession = wsSession,
                localStore = store,
                scope = testScope,
                logger = NoOpAppLogger,
            )

            wsSession.start()
            withTimeout(5_000L) {
                wsSession.connectionState.filterIsInstance<ConnectionState.Connected>().first()
            }

            val result = repo.getForecast("weather.slow", WeatherForecastType.DAILY)
            assertTrue(
                "Expected CommandTimeout, got ${result.exceptionOrNull()}",
                result.exceptionOrNull() is HaControlException.CommandTimeout,
            )
            wsSession.stop()
        } finally {
            wsServer.shutdown()
        }
    }
}
