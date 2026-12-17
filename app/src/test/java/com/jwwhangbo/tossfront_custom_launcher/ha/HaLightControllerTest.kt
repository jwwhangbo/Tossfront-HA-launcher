package com.jwwhangbo.tossfront_custom_launcher.ha

import com.jwwhangbo.tossfront_custom_launcher.core.log.NoOpAppLogger
import com.jwwhangbo.tossfront_custom_launcher.ha.auth.HaOAuthClient
import com.jwwhangbo.tossfront_custom_launcher.ha.discovery.NsdDiscoveryEngine
import com.jwwhangbo.tossfront_custom_launcher.ha.discovery.NsdPlatformAdapter
import com.jwwhangbo.tossfront_custom_launcher.ha.discovery.NsdServiceRef
import com.jwwhangbo.tossfront_custom_launcher.ha.discovery.ResolvedNsdService
import com.jwwhangbo.tossfront_custom_launcher.ha.internal.DefaultHaLightController
import com.jwwhangbo.tossfront_custom_launcher.ha.model.ConnectionState
import com.jwwhangbo.tossfront_custom_launcher.ha.model.EntityDisplayMetadata
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaControlException
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HsColor
import com.jwwhangbo.tossfront_custom_launcher.ha.model.LightColorMode
import com.jwwhangbo.tossfront_custom_launcher.ha.model.LightPowerState
import com.jwwhangbo.tossfront_custom_launcher.ha.model.RgbColor
import com.jwwhangbo.tossfront_custom_launcher.ha.model.haBrightnessToPercent
import com.jwwhangbo.tossfront_custom_launcher.ha.model.percentToHaBrightness
import com.jwwhangbo.tossfront_custom_launcher.ha.store.EncryptedPayload
import com.jwwhangbo.tossfront_custom_launcher.ha.store.HaLocalStore
import com.jwwhangbo.tossfront_custom_launcher.ha.store.PersistedActiveSession
import com.jwwhangbo.tossfront_custom_launcher.ha.store.TokenCipher
import com.jwwhangbo.tossfront_custom_launcher.ha.ws.HaWebSocketSession
import com.jwwhangbo.tossfront_custom_launcher.ha.ws.WifiNetworkMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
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
import java.util.concurrent.atomic.AtomicReference

class HaLightControllerTest {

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
    fun `maps light capabilities, mired fallback, pin order, offline placeholders, clamping, mutually exclusive payloads, and state_changed source of truth`() = runBlocking {
        val sentServiceCalls = CopyOnWriteArrayList<JsonObject>()
        val serverSocketRef = AtomicReference<WebSocket?>()
        val initialStatesJson = """
            [
              {
                "entity_id": "light.desk_lamp",
                "state": "on",
                "attributes": {
                  "friendly_name": "Desk Lamp",
                  "supported_color_modes": ["color_temp", "hs"],
                  "color_mode": "hs",
                  "brightness": 1,
                  "color_temp_kelvin": 3500,
                  "min_color_temp_kelvin": 2000,
                  "max_color_temp_kelvin": 6500,
                  "hs_color": [120.0, 50.0],
                  "rgb_color": [128, 255, 128]
                }
              },
              {
                "entity_id": "light.legacy_mired",
                "state": "on",
                "attributes": {
                  "friendly_name": "Legacy Bulb",
                  "supported_color_modes": ["color_temp"],
                  "color_mode": "color_temp",
                  "brightness": 128,
                  "color_temp": 250,
                  "min_mireds": 153,
                  "max_mireds": 500
                }
              },
              {
                "entity_id": "light.wall_relay",
                "state": "off",
                "attributes": {
                  "friendly_name": "Wall Relay",
                  "supported_color_modes": ["onoff"],
                  "color_mode": "onoff"
                }
              },
              {
                "entity_id": "light.offline_strip",
                "state": "unavailable",
                "attributes": {
                  "friendly_name": "Offline Strip",
                  "supported_color_modes": ["rgb"]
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
                                    val service = obj["service"]?.jsonPrimitive?.content
                                    val entityId = obj["service_data"]?.jsonObject?.get("entity_id")?.jsonPrimitive?.content
                                    if (entityId == "light.wall_relay" && service == "toggle") {
                                        webSocket.send("""{"id":$id,"type":"result","success":false,"error":{"code":"service_error","message":"Relay jammed"}}""")
                                    } else {
                                        webSocket.send("""{"id":$id,"type":"result","success":true,"result":null}""")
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
            assertEquals(1, haBrightnessToPercent(1))
            assertEquals(204, percentToHaBrightness(80))
            assertEquals(0, percentToHaBrightness(0))

            val baseUrl = wsServer.url("/").toString().trimEnd('/')
            val store = HaLocalStore.createForFile(File(tempFolder.root, "lights.json"), testScope, NoOpAppLogger)
            val cipher = FakeTokenCipher()
            store.saveActiveSession(
                PersistedActiveSession(
                    serverId = "uuid-lights",
                    mdnsUuid = null,
                    baseUrl = baseUrl,
                    locationName = "Home",
                    version = "2025.2.0",
                    clientId = "http://127.0.0.1:46000",
                    encryptedAccessToken = cipher.encrypt("tok"),
                    encryptedRefreshToken = cipher.encrypt("ref"),
                    accessTokenExpiresAtEpochMs = Long.MAX_VALUE,
                ),
            )
            // Pin lights in custom order, including one light missing from get_states
            store.setPinnedEntityIds(
                serverId = "uuid-lights",
                entityIds = listOf("light.wall_relay", "light.desk_lamp", "light.missing_bulb"),
                metadataForNewPins = mapOf(
                    "light.wall_relay" to EntityDisplayMetadata("복도 스위치", "복도"),
                    "light.desk_lamp" to EntityDisplayMetadata("책상 스탠드", "서재"),
                    "light.missing_bulb" to EntityDisplayMetadata("베란다등", "베란다"),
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
            val controller = DefaultHaLightController(wsSession = wsSession, localStore = store)

            // Fast-fail Disconnected before connecting
            assertTrue(controller.turnOn("light.desk_lamp").exceptionOrNull() is HaControlException.Disconnected)

            wsSession.start()
            withTimeout(5_000L) {
                wsSession.connectionState.filterIsInstance<ConnectionState.Connected>().first()
            }

            // Verify pinned order + missing placeholder rendered as UNAVAILABLE with saved {name, area}
            val pinnedLights = controller.observePinnedLights().first()
            assertEquals(
                listOf("light.wall_relay", "light.desk_lamp", "light.missing_bulb"),
                pinnedLights.map { it.entityId },
            )
            val missing = pinnedLights[2]
            assertEquals("베란다등", missing.name)
            assertEquals("베란다", missing.area)
            assertEquals(LightPowerState.UNAVAILABLE, missing.powerState)

            // Verify desk_lamp capability derivation & 1/255 -> 1% brightness & both HS + RGB
            val desk = pinnedLights[1]
            assertEquals("책상 스탠드", desk.name)
            assertEquals("서재", desk.area)
            assertEquals(1, desk.brightnessPercent)
            assertTrue(desk.supportsBrightness)
            assertTrue(desk.supportsColorTemp)
            assertTrue(desk.supportsColor)
            assertEquals(HsColor(120f, 50f), desk.hsColor)
            assertEquals(RgbColor(128, 255, 128), desk.rgbColor)
            assertEquals(LightColorMode.COLOR, desk.activeColorMode)

            // Verify legacy mired -> Kelvin conversion
            val legacy = controller.observeLight("light.legacy_mired").first()!!
            assertEquals(4000, legacy.colorTempKelvin)
            assertEquals(2000, legacy.minColorTempKelvin)
            assertEquals(6535, legacy.maxColorTempKelvin)
            assertEquals(LightColorMode.COLOR_TEMP, legacy.activeColorMode)

            // setColorTemperature clamps 7200 -> 6500, maps 80% -> 204, excludes hs_color/rgb_color
            assertTrue(controller.setColorTemperature("light.desk_lamp", kelvin = 7200, brightnessPercent = 80).isSuccess)
            val tempCall = sentServiceCalls.last()
            assertEquals("turn_on", tempCall["service"]?.jsonPrimitive?.content)
            val tempData = tempCall["service_data"]!!.jsonObject
            assertEquals(6500, tempData["color_temp_kelvin"]?.jsonPrimitive?.int)
            assertEquals(204, tempData["brightness"]?.jsonPrimitive?.int)
            assertNull(tempData["hs_color"])
            assertNull(tempData["rgb_color"])

            // setHsColor clamps hue/sat and excludes rgb_color/color_temp_kelvin
            assertTrue(controller.setHsColor("light.desk_lamp", hue = 400f, saturation = -5f).isSuccess)
            val hsData = sentServiceCalls.last()["service_data"]!!.jsonObject
            assertEquals(360f, hsData["hs_color"]!!.jsonArray[0].jsonPrimitive.content.toFloat())
            assertEquals(0f, hsData["hs_color"]!!.jsonArray[1].jsonPrimitive.content.toFloat())
            assertNull(hsData["rgb_color"])
            assertNull(hsData["color_temp_kelvin"])

            // setRgbColor clamps channels to 0..255 and excludes hs_color/color_temp_kelvin
            assertTrue(controller.setRgbColor("light.desk_lamp", red = 300, green = -10, blue = 128).isSuccess)
            val rgbData = sentServiceCalls.last()["service_data"]!!.jsonObject
            assertEquals(listOf(255, 0, 128), rgbData["rgb_color"]!!.jsonArray.map { it.jsonPrimitive.int })
            assertNull(rgbData["hs_color"])
            assertNull(rgbData["color_temp_kelvin"])

            // setBrightness(0) dispatches light.turn_off
            assertTrue(controller.setBrightness("light.desk_lamp", 0).isSuccess)
            assertEquals("turn_off", sentServiceCalls.last()["service"]?.jsonPrimitive?.content)

            // State did NOT optimistically mutate to OFF before state_changed arrives
            assertEquals(LightPowerState.ON, controller.observeLight("light.desk_lamp").first()!!.powerState)

            // Inject state_changed event -> observeLight updates strictly from HA event
            serverSocketRef.get()!!.send(
                """{"type":"event","event":{"event_type":"state_changed","data":{"entity_id":"light.desk_lamp","new_state":{"entity_id":"light.desk_lamp","state":"off","attributes":{"friendly_name":"Desk Lamp","supported_color_modes":["color_temp","hs"]}}}}}""",
            )
            val updatedDesk = withTimeout(5_000L) {
                controller.observeLight("light.desk_lamp").first { it?.powerState == LightPowerState.OFF }
            }
            assertEquals(LightPowerState.OFF, updatedDesk!!.powerState)

            // Fast-fail errors (no WS traffic sent)
            val countBeforeFastFail = sentServiceCalls.size
            assertTrue(controller.setRgbColor("light.wall_relay", 255, 0, 0).exceptionOrNull() is HaControlException.UnsupportedCapability)
            assertTrue(controller.turnOn("light.does_not_exist").exceptionOrNull() is HaControlException.EntityNotFound)
            assertTrue(controller.turnOn("light.offline_strip").exceptionOrNull() is HaControlException.EntityUnavailable)
            assertEquals(countBeforeFastFail, sentServiceCalls.size)

            // ServerRejected mapping
            val rejected = controller.toggle("light.wall_relay").exceptionOrNull()
            assertTrue(rejected is HaControlException.ServerRejected)
            assertEquals("service_error", (rejected as HaControlException.ServerRejected).code)

            wsSession.stop()
        } finally {
            wsServer.shutdown()
        }
    }

    @Test
    fun `fails with CommandTimeout when Home Assistant never responds to call_service`() = runBlocking {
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
                                "get_states" -> webSocket.send("""{"id":$id,"type":"result","success":true,"result":[{"entity_id":"light.slow","state":"off","attributes":{"supported_color_modes":["onoff"]}}]}""")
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
            val store = HaLocalStore.createForFile(File(tempFolder.root, "timeout.json"), testScope, NoOpAppLogger)
            val cipher = FakeTokenCipher()
            store.saveActiveSession(
                PersistedActiveSession(
                    serverId = "uuid-timeout",
                    mdnsUuid = null,
                    baseUrl = baseUrl,
                    locationName = "Home",
                    version = "2025.2.0",
                    clientId = "http://127.0.0.1:46001",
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
            val controller = DefaultHaLightController(wsSession = wsSession, localStore = store)

            wsSession.start()
            withTimeout(5_000L) {
                wsSession.connectionState.filterIsInstance<ConnectionState.Connected>().first()
            }

            val result = controller.turnOn("light.slow")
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
