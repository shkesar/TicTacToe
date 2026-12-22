package github.shkesar.tictactoe

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeout
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class FirebaseRoomsTest {
    @Test
    fun createsRoomWithAnAnonymousIdentity() = runTest {
        var roomPath = ""
        var roomBody = ""
        val client = HttpClient(MockEngine { request ->
            if (request.url.host == AUTH_HOST) {
                respond(authResponse("host-uid"))
            } else {
                assertEquals(HttpMethod.Put, request.method)
                roomPath = request.url.encodedPath
                roomBody = (request.body as TextContent).text
                respond("", HttpStatusCode.NoContent)
            }
        })
        val rooms = FirebaseRooms(client, MemoryStore(), API_KEY, DATABASE_URL)

        val (code, room) = rooms.createRoom(Variant.ULTIMATE)

        assertTrue(code.matches(Regex("[A-HJ-NP-Z2-9]{8}")))
        assertEquals("/rooms/$code.json", roomPath)
        assertEquals("host-uid", room.hostUid)
        assertEquals(Variant.ULTIMATE.name, room.variant)
        // The server stamps the time, which the room cleanup job relies on.
        val sent = Json.parseToJsonElement(roomBody).jsonObject
        assertEquals("""{".sv":"timestamp"}""", sent["updatedAt"].toString())
        assertEquals("host-uid", sent["hostUid"]?.jsonPrimitive?.content)
        rooms.close()
    }

    @Test
    fun firebaseIdentityPersistenceMatchesPlatformPolicy() = runTest {
        val store = MemoryStore()
        var signedUpUsers = 0
        var latestUid = ""
        val client = HttpClient(MockEngine { request ->
            when (request.url.host) {
                AUTH_HOST -> {
                    val uid = "user-${++signedUpUsers}"
                    latestUid = uid
                    respond(authResponse(uid))
                }
                TOKEN_HOST -> respond(refreshAuthResponse(latestUid))
                else -> respond("", HttpStatusCode.NoContent)
            }
        })
        val firstRooms = FirebaseRooms(client, store, API_KEY, DATABASE_URL)
        val secondRooms = FirebaseRooms(client, store, API_KEY, DATABASE_URL)

        val firstUid = firstRooms.createRoom(Variant.CLASSIC).second.hostUid
        val secondUid = secondRooms.createRoom(Variant.CLASSIC).second.hostUid

        if (persistFirebaseAuth) {
            assertEquals(firstUid, secondUid)
        } else {
            assertNotEquals(firstUid, secondUid)
        }
        firstRooms.close()
    }

    @Test
    fun joinsRoomAndReadsItsInitialGameState() = runTest {
        val room = FirebaseRoom(
            hostUid = "host-uid",
            guestUid = "guest-uid",
            variant = Variant.INFINITE.name,
            game = Game.new(Variant.INFINITE).encode(),
        )
        val client = HttpClient(MockEngine { request ->
            if (request.url.host == AUTH_HOST) {
                respond(authResponse("guest-uid"))
            } else if (request.method == HttpMethod.Put) {
                assertTrue(request.url.encodedPath.endsWith("/guestUid.json"))
                respond("", HttpStatusCode.NoContent)
            } else {
                respond(Json.encodeToString(room))
            }
        })
        val rooms = FirebaseRooms(client, MemoryStore(), API_KEY, DATABASE_URL)

        val (code, joined) = rooms.joinRoom("abcdefgh")

        assertEquals("ABCDEFGH", code)
        assertEquals(room, joined)
        rooms.close()
    }

    @Test
    fun receivesFirebaseRealtimeDatabasePutEvents() = runTest {
        val room = FirebaseRoom(
            hostUid = "host-uid",
            guestUid = "guest-uid",
            variant = Variant.CLASSIC.name,
            game = Game.new(Variant.CLASSIC).encode(),
        )
        val event = """{"path":"/","data":${Json.encodeToString(room)}}"""
        val client = HttpClient(MockEngine { request ->
            if (request.url.host == AUTH_HOST) {
                respond(authResponse("guest-uid"))
            } else {
                respond(
                    content = ByteReadChannel("event: put\ndata: $event\n\n"),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "text/event-stream"),
                )
            }
        }) {
            install(HttpTimeout)
        }
        val rooms = FirebaseRooms(client, MemoryStore(), API_KEY, DATABASE_URL)

        val received = rooms.observeRoom("ABCDEFGH").first()

        assertEquals(room, received)
        rooms.close()
    }

    private fun authResponse(uid: String) =
        """{"localId":"$uid","idToken":"test-token","refreshToken":"refresh-token","expiresIn":"3600"}"""

    private fun refreshAuthResponse(uid: String) =
        """{"user_id":"$uid","id_token":"refreshed-token","refresh_token":"refreshed-refresh-token","expires_in":"3600"}"""

    private class MemoryStore : KeyValueStore {
        private val entries = mutableMapOf<String, String>()

        override fun get(key: String): String? = entries[key]
        override fun put(key: String, value: String) {
            entries[key] = value
        }
    }

    private companion object {
        const val API_KEY = "public-test-key"
        const val AUTH_HOST = "identitytoolkit.googleapis.com"
        const val TOKEN_HOST = "securetoken.googleapis.com"
        const val DATABASE_URL = "https://demo-default-rtdb.firebaseio.com"
    }
}
