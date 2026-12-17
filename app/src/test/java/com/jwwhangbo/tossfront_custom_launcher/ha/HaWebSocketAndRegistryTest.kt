package com.jwwhangbo.tossfront_custom_launcher.ha

import com.jwwhangbo.tossfront_custom_launcher.core.log.NoOpAppLogger
import com.jwwhangbo.tossfront_custom_launcher.ha.auth.HaOAuthClient
import com.jwwhangbo.tossfront_custom_launcher.ha.auth.LoopbackOAuthServer
import com.jwwhangbo.tossfront_custom_launcher.ha.discovery.NsdDiscoveryEngine
import com.jwwhangbo.tossfront_custom_launcher.ha.discovery.NsdPlatformAdapter
import com.jwwhangbo.tossfront_custom_launcher.ha.discovery.NsdServiceRef
import com.jwwhangbo.tossfront_custom_launcher.ha.discovery.ResolvedNsdService
import com.jwwhangbo.tossfront_custom_launcher.ha.internal.DefaultHaConnectionManager
import com.jwwhangbo.tossfront_custom_launcher.ha.internal.DefaultHaEntityRegistryRepository
import com.jwwhangbo.tossfront_custom_launcher.ha.model.ConnectionState
import com.jwwhangbo.tossfront_custom_launcher.ha.model.EntityDisplayMetadata
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaDomainPolicy
import com.jwwhangbo.tossfront_custom_launcher.ha.model.HaInvalidFilterPatternException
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
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetAddress
import java.util.Base64
import java.util.Collections
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class HaWebSocketAndRegistryTest {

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

    private class FakeWifiMonitor : WifiNetworkMonitor {
        val events = MutableSharedFlow<Boolean>(extraBufferCapacity = 16)
        override val isWifiConnected: Flow<Boolean> = events
    }

    private class FakeNsdAdapter(
        private val onDiscover: suspend (MutableSharedFlow<NsdServiceRef>) -> Unit = {},
        private val resolved: Map<String, ResolvedNsdService> = emptyMap(),
    ) : NsdPlatformAdapter {
        val discovered = MutableSharedFlow<NsdServiceRef>(extraBufferCapacity = 16)
        override fun discoverServices(serviceType: String): Flow<NsdServiceRef> = discovered
        override suspend fun resolveService(ref: NsdServiceRef): ResolvedNsdService? = resolved[ref.serviceName]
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
    fun `pre-auth refresh, 3-step startup, live discovery denylist, pin import, and revert`() = runBlocking {
        val receivedTypes = CopyOnWriteArrayList<String>()
        val wsServer = MockWebServer()
        val statesJson = """
            [
              {"entity_id":"light.living_main","state":"on","attributes":{"friendly_name":"Living Main","supported_color_modes":["brightness"],"brightness":200}},
              {"entity_id":"climate.ac","state":"cool","attributes":{"friendly_name":"Living AC"}},
              {"entity_id":"weather.forecast_home","state":"partlycloudy","attributes":{"friendly_name":"Forecast Home","supported_features":3}},
              {"entity_id":"light.hidden_led","state":"off","attributes":{"friendly_name":"Hidden LED"}},
              {"entity_id":"light.disabled_lamp","state":"off","attributes":{"friendly_name":"Disabled Lamp"}},
              {"entity_id":"switch.diag_reboot","state":"off","attributes":{"friendly_name":"Diag Reboot"}},
              {"entity_id":"sensor.power_wattage","state":"120","attributes":{"friendly_name":"Power"}},
              {"entity_id":"sun.sun","state":"above_horizon","attributes":{"friendly_name":"Sun"}}
            ]
        """.trimIndent()
        val areasJson = """[{"area_id":"area_living","name":"Living Room"}]"""
        val devicesJson = """[{"id":"dev_1","area_id":"area_living"}]"""
        val entitiesJson = """
            [
              {"entity_id":"light.living_main","device_id":"dev_1","area_id":null,"disabled_by":null,"hidden_by":null,"entity_category":null},
              {"entity_id":"climate.ac","device_id":null,"area_id":"area_living","disabled_by":null,"hidden_by":null,"entity_category":null},
              {"entity_id":"light.hidden_led","device_id":"dev_1","area_id":null,"disabled_by":null,"hidden_by":"user","entity_category":null},
              {"entity_id":"light.disabled_lamp","device_id":"dev_1","area_id":null,"disabled_by":"user","hidden_by":null,"entity_category":null},
              {"entity_id":"switch.diag_reboot","device_id":"dev_1","area_id":null,"disabled_by":null,"hidden_by":null,"entity_category":"diagnostic"}
            ]
        """.trimIndent()

        wsServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.path == "/auth/token") {
                    return MockResponse()
                        .setResponseCode(200)
                        .setBody("""{"access_token":"refreshed-tok","expires_in":1800,"token_type":"Bearer"}""")
                }
                if (request.path == "/api/websocket") {
                    return MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            webSocket.send("""{"type":"auth_required"}""")
                        }

                        override fun onMessage(webSocket: WebSocket, text: String) {
                            val obj = Json.parseToJsonElement(text).jsonObject
                            val type = obj["type"]?.jsonPrimitive?.content.orEmpty()
                            receivedTypes.add(type)
                            val id = obj["id"]?.jsonPrimitive?.int
                            when (type) {
                                "auth" -> {
                                    val token = obj["access_token"]?.jsonPrimitive?.content
                                    if (token == "refreshed-tok") {
                                        webSocket.send("""{"type":"auth_ok"}""")
                                    } else {
                                        webSocket.send("""{"type":"auth_invalid","message":"expired"}""")
                                    }
                                }
                                "get_config" -> webSocket.send("""{"id":$id,"type":"result","success":true,"result":{"location_name":"My Home","version":"2025.2.0"}}""")
                                "get_states" -> webSocket.send("""{"id":$id,"type":"result","success":true,"result":$statesJson}""")
                                "subscribe_events" -> webSocket.send("""{"id":$id,"type":"result","success":true,"result":null}""")
                                "config/area_registry/list" -> webSocket.send("""{"id":$id,"type":"result","success":true,"result":$areasJson}""")
                                "config/device_registry/list" -> webSocket.send("""{"id":$id,"type":"result","success":true,"result":$devicesJson}""")
                                "config/entity_registry/list" -> webSocket.send("""{"id":$id,"type":"result","success":true,"result":$entitiesJson}""")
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
            val store = HaLocalStore.createForFile(File(tempFolder.root, "store1.json"), testScope, NoOpAppLogger)
            val cipher = FakeTokenCipher()
            val nowMs = 1_000_000L

            // Persist session with already-expired access token
            store.saveActiveSession(
                PersistedActiveSession(
                    serverId = "uuid-home",
                    mdnsUuid = "uuid-home",
                    baseUrl = baseUrl,
                    locationName = "Initial Name",
                    version = null,
                    clientId = "http://127.0.0.1:45000",
                    encryptedAccessToken = cipher.encrypt("expired-tok"),
                    encryptedRefreshToken = cipher.encrypt("ref-tok"),
                    accessTokenExpiresAtEpochMs = nowMs - 1_000L,
                ),
            )

            val discoveryEngine = NsdDiscoveryEngine(FakeNsdAdapter(), testScope, NoOpAppLogger)
            val oauthClient = HaOAuthClient(okHttpClient, NoOpAppLogger)
            val wifiMonitor = FakeWifiMonitor()
            val wsSession = HaWebSocketSession(
                okHttpClient = okHttpClient,
                oauthClient = oauthClient,
                localStore = store,
                tokenCipher = cipher,
                discoveryEngine = discoveryEngine,
                wifiMonitor = wifiMonitor,
                scope = testScope,
                logger = NoOpAppLogger,
                clockMs = { nowMs },
            )
            val connectionManager = DefaultHaConnectionManager(
                discoveryEngine = discoveryEngine,
                loopbackOAuthServer = LoopbackOAuthServer(NoOpAppLogger),
                oauthClient = oauthClient,
                tokenCipher = cipher,
                localStore = store,
                wsSession = wsSession,
                scope = testScope,
                logger = NoOpAppLogger,
                clockMs = { nowMs },
            )
            val repo = DefaultHaEntityRegistryRepository(
                wsSession = wsSession,
                localStore = store,
            )

            connectionManager.initialize()
            val connected = withTimeout(5_000L) {
                connectionManager.connectionState.filterIsInstance<ConnectionState.Connected>().first()
            }
            assertEquals("My Home", connected.server.locationName)

            // Verify strictly 3-step startup handshake (no registry queries on auth_ok)
            assertEquals(listOf("auth", "get_config", "get_states", "subscribe_events"), receivedTypes.toList())
            assertTrue(store.readSnapshot().serverProfiles["uuid-home"]?.entityMetadata.isNullOrEmpty())

            // Live discovery fetch: denylist + hidden/disabled/diagnostic filter + device-to-entity Area inheritance
            val discovered = repo.fetchDiscoveredEntities().getOrThrow()
            assertEquals(listOf("climate.ac", "light.living_main", "weather.forecast_home"), discovered.map { it.entityId })
            val livingLight = discovered.first { it.entityId == "light.living_main" }
            val ac = discovered.first { it.entityId == "climate.ac" }
            val weather = discovered.first { it.entityId == "weather.forecast_home" }
            assertEquals("Living Room", livingLight.serverArea)
            assertTrue(livingLight.isSupported)
            assertEquals("Living Room", ac.serverArea)
            assertFalse(ac.isSupported)
            assertTrue(weather.isSupported)
            // Discovery must NOT write unpinned entities to DataStore
            assertTrue(store.readSnapshot().serverProfiles["uuid-home"]?.entityMetadata.isNullOrEmpty())

            // First pin imports {name, area} into DataStore
            repo.pinEntity("light.living_main")
            val afterPin = store.readSnapshot().serverProfiles["uuid-home"]!!
            assertEquals(listOf("light.living_main"), afterPin.pinnedEntityIds)
            assertEquals(EntityDisplayMetadata("Living Main", "Living Room"), afterPin.entityMetadata["light.living_main"])

            // User edits local metadata -> unpin -> re-pin preserves custom Korean metadata
            repo.updateEntityMetadata("light.living_main", name = "거실 메인등", area = "거실")
            repo.unpinEntity("light.living_main")
            assertEquals(emptyList<String>(), store.readSnapshot().serverProfiles["uuid-home"]!!.pinnedEntityIds)
            repo.pinEntity("light.living_main")

            val pinnedSummaries = repo.observePinnedEntities().first()
            assertEquals(1, pinnedSummaries.size)
            assertEquals("거실 메인등", pinnedSummaries.first().name)
            assertEquals("거실", pinnedSummaries.first().area)

            // Manual revert refetches from server and overwrites local metadata
            val reverted = repo.reimportEntityMetadataFromServer("light.living_main").getOrThrow()
            assertEquals(EntityDisplayMetadata("Living Main", "Living Room"), reverted)
            val pinnedAfterRevert = repo.observePinnedEntities().first()
            assertEquals("Living Main", pinnedAfterRevert.first().name)
            assertEquals("Living Room", pinnedAfterRevert.first().area)

            wsSession.stop()
        } finally {
            wsServer.shutdown()
        }
    }

    @Test
    fun `short-circuits reconnect backoff when Wi-Fi recovers and stops permanently on auth_invalid`() = runBlocking {
        val authAttempts = AtomicInteger(0)
        val wsServer = MockWebServer()
        wsServer.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.path == "/auth/token") {
                    return MockResponse().setResponseCode(401).setBody("""{"error":"invalid_grant"}""")
                }
                if (request.path == "/api/websocket") {
                    val count = authAttempts.incrementAndGet()
                    if (count == 1) {
                        // Simulate immediate drop before auth to trigger Reconnecting
                        return MockResponse().setResponseCode(503)
                    }
                    return MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            webSocket.send("""{"type":"auth_required"}""")
                        }

                        override fun onMessage(webSocket: WebSocket, text: String) {
                            val type = Json.parseToJsonElement(text).jsonObject["type"]?.jsonPrimitive?.content
                            if (type == "auth") {
                                webSocket.send("""{"type":"auth_invalid","message":"Invalid access token"}""")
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
            val store = HaLocalStore.createForFile(File(tempFolder.root, "store2.json"), testScope, NoOpAppLogger)
            val cipher = FakeTokenCipher()
            store.saveActiveSession(
                PersistedActiveSession(
                    serverId = "uuid-2",
                    mdnsUuid = null,
                    baseUrl = baseUrl,
                    locationName = "Home",
                    version = null,
                    clientId = "http://127.0.0.1:45001",
                    encryptedAccessToken = cipher.encrypt("bad-tok"),
                    encryptedRefreshToken = cipher.encrypt("bad-ref"),
                    accessTokenExpiresAtEpochMs = Long.MAX_VALUE,
                ),
            )

            val wifiMonitor = FakeWifiMonitor()
            val wsSession = HaWebSocketSession(
                okHttpClient = okHttpClient,
                oauthClient = HaOAuthClient(okHttpClient, NoOpAppLogger),
                localStore = store,
                tokenCipher = cipher,
                discoveryEngine = NsdDiscoveryEngine(FakeNsdAdapter(), testScope, NoOpAppLogger),
                wifiMonitor = wifiMonitor,
                scope = testScope,
                logger = NoOpAppLogger,
                baseRetryDelayMs = 60_000L, // Long backoff that MUST be short-circuited by Wi-Fi recovery
                maxRetryDelayMs = 60_000L,
                jitterFactor = { 0.0 },
            )

            wsSession.start()

            // Wait for Reconnecting state after 503 failure
            withTimeout(5_000L) {
                wsSession.connectionState.filterIsInstance<ConnectionState.Reconnecting>().first()
            }

            // Trigger Wi-Fi regained -> immediately short-circuits the 60s backoff
            wifiMonitor.events.emit(true)

            // Second attempt hits auth_invalid -> refresh returns 401 -> terminal AuthFailed
            val authFailed = withTimeout(5_000L) {
                wsSession.connectionState.filterIsInstance<ConnectionState.AuthFailed>().first()
            }
            assertEquals(baseUrl, authFailed.serverUrl)
            wsSession.stop()
        } finally {
            wsServer.shutdown()
        }
    }

    @Test
    fun `auto-heals DHCP IP drift via mDNS uuid lookup when saved host is unreachable`() = runBlocking {
        // Start a live server on the "new" DHCP port
        val newServer = MockWebServer()
        newServer.dispatcher = object : Dispatcher() {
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
                                "get_config" -> webSocket.send("""{"id":$id,"type":"result","success":true,"result":{"location_name":"Healed Home","version":"2025.2.0"}}""")
                                "get_states" -> webSocket.send("""{"id":$id,"type":"result","success":true,"result":[]}""")
                                "subscribe_events" -> webSocket.send("""{"id":$id,"type":"result","success":true,"result":null}""")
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
        newServer.start()

        // Bind and immediately shut down a server to get a guaranteed-closed dead port
        val deadServer = MockWebServer()
        deadServer.start()
        val deadUrl = "http://127.0.0.1:${deadServer.port}"
        deadServer.shutdown()

        try {
            val healedUrl = "http://127.0.0.1:${newServer.port}"
            val store = HaLocalStore.createForFile(File(tempFolder.root, "store3.json"), testScope, NoOpAppLogger)
            val cipher = FakeTokenCipher()
            store.saveActiveSession(
                PersistedActiveSession(
                    serverId = "uuid-dhcp",
                    mdnsUuid = "uuid-dhcp",
                    baseUrl = deadUrl,
                    locationName = "Old Home",
                    version = null,
                    clientId = "http://127.0.0.1:45002",
                    encryptedAccessToken = cipher.encrypt("good-tok"),
                    encryptedRefreshToken = cipher.encrypt("good-ref"),
                    accessTokenExpiresAtEpochMs = Long.MAX_VALUE,
                ),
            )

            // Fake NSD adapter that immediately emits the new DHCP address when queried
            val nsdAdapter = object : NsdPlatformAdapter {
                override fun discoverServices(serviceType: String): Flow<NsdServiceRef> =
                    kotlinx.coroutines.flow.flowOf(NsdServiceRef("Home", serviceType))

                override suspend fun resolveService(ref: NsdServiceRef): ResolvedNsdService =
                    ResolvedNsdService(
                        serviceName = "Home",
                        hostAddresses = listOf(InetAddress.getByName("127.0.0.1")),
                        port = newServer.port,
                        txtRecords = mapOf("uuid" to "uuid-dhcp", "location_name" to "Healed Home"),
                    )
            }

            val wsSession = HaWebSocketSession(
                okHttpClient = okHttpClient,
                oauthClient = HaOAuthClient(okHttpClient, NoOpAppLogger),
                localStore = store,
                tokenCipher = cipher,
                discoveryEngine = NsdDiscoveryEngine(nsdAdapter, testScope, NoOpAppLogger),
                wifiMonitor = FakeWifiMonitor(),
                scope = testScope,
                logger = NoOpAppLogger,
                dhcpLookupTimeoutMs = 2_000L,
            )

            wsSession.start()
            val connected = withTimeout(5_000L) {
                wsSession.connectionState.filterIsInstance<ConnectionState.Connected>().first()
            }
            assertEquals(healedUrl, connected.server.baseUrl)
            assertEquals(healedUrl, store.readSnapshot().activeSession?.baseUrl)
            wsSession.stop()
        } finally {
            newServer.shutdown()
        }
    }

    @Test
    fun `supports viewing and editing wildcard and regex blacklist and priority whitelist per server`() = runBlocking {
        val statesJson = """
            [
              {"entity_id":"light.living_main","state":"on","attributes":{"friendly_name":"Living Main"}},
              {"entity_id":"light.secret_42","state":"off","attributes":{"friendly_name":"Secret 42"}},
              {"entity_id":"climate.ac","state":"cool","attributes":{"friendly_name":"Living AC"}},
              {"entity_id":"sensor.power_wattage","state":"120","attributes":{"friendly_name":"Power"}},
              {"entity_id":"sensor.indoor_temp_1","state":"23.5","attributes":{"friendly_name":"Indoor Temp 1"}},
              {"entity_id":"sun.sun","state":"above_horizon","attributes":{"friendly_name":"Sun"}},
              {"entity_id":"sensor.hidden_secret","state":"1","attributes":{"friendly_name":"Hidden Secret"}}
            ]
        """.trimIndent()
        val entitiesJson = """
            [
              {"entity_id":"sensor.hidden_secret","device_id":null,"area_id":null,"disabled_by":null,"hidden_by":"user","entity_category":null}
            ]
        """.trimIndent()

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
                                "get_states" -> webSocket.send("""{"id":$id,"type":"result","success":true,"result":$statesJson}""")
                                "subscribe_events" -> webSocket.send("""{"id":$id,"type":"result","success":true,"result":null}""")
                                "config/area_registry/list" -> webSocket.send("""{"id":$id,"type":"result","success":true,"result":[]}""")
                                "config/device_registry/list" -> webSocket.send("""{"id":$id,"type":"result","success":true,"result":[]}""")
                                "config/entity_registry/list" -> webSocket.send("""{"id":$id,"type":"result","success":true,"result":$entitiesJson}""")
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
            val store = HaLocalStore.createForFile(File(tempFolder.root, "filters.json"), testScope, NoOpAppLogger)
            val cipher = FakeTokenCipher()
            store.saveActiveSession(
                PersistedActiveSession(
                    serverId = "uuid-filter-a",
                    mdnsUuid = "uuid-filter-a",
                    baseUrl = baseUrl,
                    locationName = "Server A",
                    version = "2025.2.0",
                    clientId = "http://127.0.0.1:47000",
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
                discoveryEngine = NsdDiscoveryEngine(FakeNsdAdapter(), testScope, NoOpAppLogger),
                wifiMonitor = FakeWifiMonitor(),
                scope = testScope,
                logger = NoOpAppLogger,
            )
            val repo = DefaultHaEntityRegistryRepository(wsSession = wsSession, localStore = store)

            wsSession.start()
            withTimeout(5_000L) {
                wsSession.connectionState.filterIsInstance<ConnectionState.Connected>().first()
            }

            // 1. Default lists return empty whitelist + 21 default domain blacklist patterns (leaving weather.* discoverable)
            val initialLists = repo.getDiscoveryFilterLists()
            assertEquals(emptyList<String>(), initialLists.whitelist)
            assertEquals(21, HaDomainPolicy.EXCLUDED_DOMAINS.size)
            assertFalse("weather.*" in initialLists.blacklist)
            assertEquals(HaDomainPolicy.DEFAULT_BLACKLIST, initialLists.blacklist)
            assertTrue("sensor.*" in initialLists.blacklist)
            assertEquals(initialLists, repo.observeDiscoveryFilterLists().first())

            // 2. Edit blacklist using bare domain ("climate"), wildcard ("sensor.*"), and regex ("/^light\\.secret_\\d+$/")
            assertTrue(
                repo.setDiscoveryBlacklist(
                    listOf("sensor.*", "sun.*", "climate", """/^light\.secret_\d+$/"""),
                ).isSuccess,
            )
            assertEquals(
                listOf("light.living_main"),
                repo.fetchDiscoveredEntities().getOrThrow().map { it.entityId },
            )

            // 3. Edit whitelist using wildcard ("sensor.indoor_temp_?") and regex ("/^sun\\.sun$/"):
            //    whitelist supersedes blacklist, while hidden_by ("sensor.hidden_secret") stays excluded!
            assertTrue(
                repo.setDiscoveryWhitelist(
                    listOf("sensor.indoor_temp_?", """/^sun\.sun$/""", "sensor.hidden_*"),
                ).isSuccess,
            )
            val updatedLists = repo.getDiscoveryFilterLists()
            assertEquals(listOf("sensor.indoor_temp_?", """/^sun\.sun$/""", "sensor.hidden_*"), updatedLists.whitelist)
            assertEquals(listOf("sensor.*", "sun.*", "climate", """/^light\.secret_\d+$/"""), updatedLists.blacklist)

            val filteredIds = repo.fetchDiscoveredEntities().getOrThrow().map { it.entityId }
            assertEquals(
                listOf("sensor.indoor_temp_1", "light.living_main", "sun.sun"),
                filteredIds,
            )

            // 4. Invalid regex fails fast with HaInvalidFilterPatternException and preserves existing lists
            val badRegexResult = repo.setDiscoveryWhitelist(listOf("/[unclosed/"))
            assertTrue(badRegexResult.exceptionOrNull() is HaInvalidFilterPatternException)
            val emptyRegexResult = repo.setDiscoveryBlacklist(listOf("//"))
            assertTrue(emptyRegexResult.exceptionOrNull() is HaInvalidFilterPatternException)
            assertEquals(updatedLists, repo.getDiscoveryFilterLists())

            // 5. Switching to Server B exposes fresh default lists while Server A retains its custom lists
            store.saveActiveSession(
                PersistedActiveSession(
                    serverId = "uuid-filter-b",
                    mdnsUuid = "uuid-filter-b",
                    baseUrl = baseUrl,
                    locationName = "Server B",
                    version = "2025.2.0",
                    clientId = "http://127.0.0.1:47001",
                    encryptedAccessToken = cipher.encrypt("tok"),
                    encryptedRefreshToken = cipher.encrypt("ref"),
                    accessTokenExpiresAtEpochMs = Long.MAX_VALUE,
                ),
            )
            assertEquals(emptyList<String>(), repo.getDiscoveryFilterLists().whitelist)
            assertEquals(HaDomainPolicy.DEFAULT_BLACKLIST, repo.getDiscoveryFilterLists().blacklist)

            wsSession.stop()
        } finally {
            wsServer.shutdown()
        }
    }
}
