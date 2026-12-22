package github.shkesar.tictactoe

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.plugins.timeout
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.Parameters
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.readUTF8Line
import io.ktor.utils.io.errors.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

@Serializable
data class FirebaseRoom(
    val hostUid: String,
    val guestUid: String? = null,
    val variant: String,
    val game: String,
    val current: String = Player.X.name,
    val scoreX: Int = 0,
    val scoreO: Int = 0,
    val draws: Int = 0,
    val round: Int = 0,
    val over: Boolean = false,
) {
    fun toGameState(): GameState {
        val gameVariant = Variant.entries.firstOrNull { it.name == variant }
            ?: throw FirebaseRoomException("The room has an unsupported game variant.")
        val playerToMove = Player.entries.firstOrNull { it.name == current }
            ?: throw FirebaseRoomException("The room has an invalid turn.")
        if (scoreX < 0 || scoreO < 0 || draws < 0 || round < 0) {
            throw FirebaseRoomException("The room contains invalid scores.")
        }
        val decodedGame = decodeGame(gameVariant)
        if (decodedGame.encode() != game || decodedGame.isOver != over) {
            throw FirebaseRoomException("The room contains an invalid game state.")
        }
        return GameState(
            mode = Mode.ONLINE,
            variant = gameVariant,
            game = decodedGame,
            current = playerToMove,
            scoreX = scoreX,
            scoreO = scoreO,
            draws = draws,
            round = round,
        )
    }

    private fun decodeGame(variant: Variant): Game {
        val allowedCells = setOf('X', 'O', '-')
        return if (variant == Variant.ULTIMATE) {
            val parts = game.split('|')
            val active = parts.getOrNull(1)?.toIntOrNull()
            val last = parts.getOrNull(2)?.toIntOrNull()
            if (
                parts.size != 3 ||
                parts[0].length != 81 ||
                parts[0].any { it !in allowedCells } ||
                active == null || active !in -1..8 ||
                last == null || last !in -1..80
            ) {
                throw FirebaseRoomException("The room contains an invalid Ultimate board.")
            }
            UltimatePosition.decode(game)
        } else {
            val separator = game.indexOf('|')
            if (
                separator != 9 ||
                game.take(9).any { it !in allowedCells } ||
                game.drop(10).any { it !in '0'..'8' }
            ) {
                throw FirebaseRoomException("The room contains an invalid board.")
            }
            val position = Position.decode(variant, game)
            val occupied = (0..8).filter { position.board[it] != null }.toSet()
            if (position.order.distinct().size != position.order.size || position.order.toSet() != occupied) {
                throw FirebaseRoomException("The room contains invalid move order.")
            }
            position
        }
    }

    companion object {
        fun from(state: GameState, hostUid: String, guestUid: String?) = FirebaseRoom(
            hostUid = hostUid,
            guestUid = guestUid,
            variant = state.variant.name,
            game = state.game.encode(),
            current = state.current.name,
            scoreX = state.scoreX,
            scoreO = state.scoreO,
            draws = state.draws,
            round = state.round,
            over = state.isOver,
        )
    }
}

/** An online-play failure. [message] is shown to players; technical details go in [cause]. */
class FirebaseRoomException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** What Firebase actually answered, kept for debugging rather than shown to players. */
class FirebaseResponseError(val status: Int, val details: String) : Exception("Firebase returned $status: $details")

class FirebaseRooms(
    private val client: HttpClient,
    private val store: KeyValueStore,
    private val apiKey: String = FirebaseConfig.API_KEY,
    databaseUrl: String = FirebaseConfig.DATABASE_URL,
) {
    private val databaseUrl = databaseUrl.trimEnd('/')
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }
    private val auth = FirebaseAnonymousAuth(client, store, apiKey)

    fun close() = client.close()

    suspend fun createRoom(variant: Variant): Pair<String, FirebaseRoom> {
        ensureConfigured()
        val identity = auth.identity()
        val code = List(8) { ROOM_CODE_ALPHABET.random(Random) }.joinToString("")
        val room = FirebaseRoom(
            hostUid = identity.uid,
            variant = variant.name,
            game = Game.new(variant).encode(),
        )
        val response = databaseRequest(code, HttpMethod.Put, roomBody(room))
        requireSuccess(response, "Could not create a room.")
        return code to room
    }

    suspend fun joinRoom(rawCode: String): Pair<String, FirebaseRoom> {
        ensureConfigured()
        val code = normalizeRoomCode(rawCode)
        val identity = auth.identity()
        val claim = databaseRequest("$code/guestUid", HttpMethod.Put, json.encodeToString(identity.uid))
        requireSuccess(claim, "That room is unavailable or already has two players.")
        val response = databaseRequest(code, HttpMethod.Get)
        requireSuccess(response, "Could not load the room after joining.")
        val room = decodeRoom(response.bodyAsText())
        if (room.guestUid != identity.uid) {
            throw FirebaseRoomException("That room was claimed by another player.")
        }
        if (room.hostUid == identity.uid) {
            leaveRoom(code, Player.O)
            throw FirebaseRoomException("That's your own room. Join it from another device.")
        }
        return code to room
    }

    fun observeRoom(code: String): Flow<FirebaseRoom> = flow {
        var room: FirebaseRoom? = null
        while (currentCoroutineContext().isActive) {
            streamRoom(code) { path, data ->
                when (path) {
                    "" -> {
                        val payload = data ?: throw FirebaseRoomException("The room was closed.")
                        room = decodeRoom(payload.toString())
                    }
                    "guestUid" -> room = room?.copy(guestUid = data?.jsonPrimitive?.contentOrNull)
                }
                room?.let { emit(it) }
            }
            delay(1.seconds)
        }
    }

    suspend fun updateRoom(code: String, player: Player, room: FirebaseRoom) {
        val identity = auth.identity()
        val expectedUid = if (player == Player.X) room.hostUid else room.guestUid
        if (identity.uid != expectedUid) {
            throw FirebaseRoomException("You're no longer in that room.")
        }
        val response = databaseRequest(code, HttpMethod.Put, roomBody(room))
        requireSuccess(response, "Could not send your move.")
    }

    suspend fun leaveRoom(code: String, player: Player) {
        val response = if (player == Player.X) {
            databaseRequest(code, HttpMethod.Delete)
        } else {
            databaseRequest("$code/guestUid", HttpMethod.Put, "null")
        }
        requireSuccess(response)
    }

    private suspend fun streamRoom(code: String, onEvent: suspend (String, JsonElement?) -> Unit) =
        withFirebaseNetworkErrors {
            val token = auth.identity().idToken
            val url = "$databaseUrl/rooms/$code.json?auth=${token.encodeQueryParameter()}"
            client.prepareGet(url) {
                header(HttpHeaders.Accept, "text/event-stream")
                timeout { requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS }
            }.execute { response ->
                requireSuccess(response)
                val channel = response.bodyAsChannel()
                var eventType = ""
                val eventData = StringBuilder()

                suspend fun dispatchEvent() {
                    if (eventData.isEmpty()) return
                    if (eventType == "cancel" || eventType == "auth_revoked") {
                        throw FirebaseRoomException(
                            "Lost the connection to the room.",
                            FirebaseResponseError(0, "$eventType: $eventData"),
                        )
                    }
                    val event = try {
                        json.decodeFromString<RoomStreamEvent>(eventData.toString())
                    } catch (error: SerializationException) {
                        throw FirebaseRoomException("The room couldn't be read. Try starting a new room.", error)
                    }
                    onEvent(event.path.trim('/'), event.data)
                    eventType = ""
                    eventData.clear()
                }

                while (!channel.isClosedForRead) {
                    val line = channel.readUTF8Line() ?: break
                    when {
                        line.isEmpty() -> dispatchEvent()
                        line.startsWith(":") -> Unit
                        line.startsWith("event:") -> eventType = line.substringAfter(':').trim()
                        line.startsWith("data:") -> {
                            if (eventData.isNotEmpty()) eventData.append('\n')
                            eventData.append(line.substringAfter(':').trimStart())
                        }
                    }
                }
                dispatchEvent()
            }
        }

    private suspend fun databaseRequest(path: String, method: HttpMethod, body: String? = null): HttpResponse =
        withFirebaseNetworkErrors {
            val token = auth.identity().idToken
            val printSilent = if (method == HttpMethod.Get) "" else "&print=silent"
            val url = "$databaseUrl/rooms/$path.json?auth=${token.encodeQueryParameter()}$printSilent"
            client.request(url) {
                this.method = method
                expectSuccess = false
                if (body != null) {
                    contentType(ContentType.Application.Json)
                    setBody(body)
                }
            }
        }

    private suspend fun requireSuccess(response: HttpResponse, message: String = "Something went wrong. Please try again.") {
        if (response.status.isSuccess()) return
        val details = response.bodyAsText().take(240)
        throw FirebaseRoomException(message, FirebaseResponseError(response.status.value, details))
    }

    /**
     * The room as JSON plus [UPDATED_AT], a server timestamp. A scheduled job
     * (.github/workflows/cleanup-rooms.yml) deletes rooms not updated for 24 hours,
     * which is what the privacy policy promises.
     */
    private fun roomBody(room: FirebaseRoom): String {
        val fields = json.encodeToJsonElement(FirebaseRoom.serializer(), room).jsonObject
        return JsonObject(fields + (UPDATED_AT to SERVER_TIMESTAMP)).toString()
    }

    private fun decodeRoom(value: String): FirebaseRoom {
        val room = try {
            json.decodeFromString<FirebaseRoom>(value)
        } catch (error: SerializationException) {
            throw FirebaseRoomException("The room couldn't be read. Try starting a new room.", error)
        }
        room.toGameState()
        return room
    }

    private fun ensureConfigured() {
        if (apiKey.isBlank() || !databaseUrl.startsWith("https://")) {
            throw FirebaseRoomException("Online play isn't available.")
        }
    }

    private fun normalizeRoomCode(value: String): String {
        val code = value.filterNot(Char::isWhitespace).uppercase()
        if (code.length != 8 || code.any { it !in ROOM_CODE_ALPHABET }) {
            throw FirebaseRoomException("Enter the 8-character room code.")
        }
        return code
    }

    @Serializable
    private data class RoomStreamEvent(val path: String, val data: JsonElement?)

    private companion object {
        const val ROOM_CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        const val UPDATED_AT = "updatedAt"
        val SERVER_TIMESTAMP = JsonObject(mapOf(".sv" to JsonPrimitive("timestamp")))
    }
}

@Serializable
private data class FirebaseAuthResponse(
    val localId: String,
    val idToken: String,
    val refreshToken: String,
    val expiresIn: String,
)

@Serializable
private data class FirebaseRefreshResponse(
    val user_id: String,
    val id_token: String,
    val refresh_token: String,
    val expires_in: String,
)

private class FirebaseAnonymousAuth(
    private val client: HttpClient,
    private val store: KeyValueStore,
    private val apiKey: String,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private var cached: FirebaseIdentity? = null
    private var transientRefreshToken: String? = null
    private var expiresAt: TimeMark = TimeSource.Monotonic.markNow()

    suspend fun identity(): FirebaseIdentity {
        if (cached != null && !expiresAt.hasPassedNow()) return cached!!
        val refreshToken = if (persistFirebaseAuth) store.get(REFRESH_TOKEN_KEY) else transientRefreshToken
        val identity = if (refreshToken == null) createAnonymousUser() else refreshIdentity(refreshToken)
        cached = identity
        expiresAt = TimeSource.Monotonic.markNow() + identity.expiresIn.seconds
        if (persistFirebaseAuth) {
            store.put(REFRESH_TOKEN_KEY, identity.refreshToken)
        } else {
            transientRefreshToken = identity.refreshToken
        }
        return identity
    }

    private suspend fun createAnonymousUser(): FirebaseIdentity {
        val response = withFirebaseNetworkErrors {
            client.post("https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=${apiKey.encodeQueryParameter()}") {
                expectSuccess = false
                contentType(ContentType.Application.Json)
                setBody("""{"returnSecureToken":true}""")
            }
        }
        val text = response.bodyAsText()
        if (!response.status.isSuccess()) {
            throw FirebaseRoomException(
                "Couldn't start online play. Please try again.",
                FirebaseResponseError(response.status.value, text.take(240)),
            )
        }
        val auth = json.decodeFromString<FirebaseAuthResponse>(text)
        return FirebaseIdentity(auth.localId, auth.idToken, auth.refreshToken, auth.expiresIn.toLong())
    }

    private suspend fun refreshIdentity(refreshToken: String): FirebaseIdentity {
        val response = withFirebaseNetworkErrors {
            client.post("https://securetoken.googleapis.com/v1/token?key=${apiKey.encodeQueryParameter()}") {
                expectSuccess = false
                setBody(
                    FormDataContent(Parameters.build {
                        append("grant_type", "refresh_token")
                        append("refresh_token", refreshToken)
                    })
                )
            }
        }
        val text = response.bodyAsText()
        if (!response.status.isSuccess()) {
            throw FirebaseRoomException(
                "Couldn't start online play. Please try again.",
                FirebaseResponseError(response.status.value, text.take(240)),
            )
        }
        val auth = json.decodeFromString<FirebaseRefreshResponse>(text)
        return FirebaseIdentity(auth.user_id, auth.id_token, auth.refresh_token, auth.expires_in.toLong())
    }

    private companion object {
        const val REFRESH_TOKEN_KEY = "firebase.refreshToken"
    }
}

private suspend fun <T> withFirebaseNetworkErrors(block: suspend () -> T): T =
    try {
        block()
    } catch (error: CancellationException) {
        throw error
    } catch (error: HttpRequestTimeoutException) {
        throw FirebaseRoomException("The connection timed out. Please try again.", error)
    } catch (error: IOException) {
        throw FirebaseRoomException("Can't connect. Check your internet connection.", error)
    }

private fun String.encodeQueryParameter(): String =
    buildString {
        for (byte in encodeToByteArray()) {
            val value = byte.toInt() and 0xff
            if (value in 'A'.code..'Z'.code || value in 'a'.code..'z'.code ||
                value in '0'.code..'9'.code || value in listOf('-'.code, '_'.code, '.'.code, '~'.code)
            ) {
                append(value.toChar())
            } else {
                append('%')
                append("0123456789ABCDEF"[value shr 4])
                append("0123456789ABCDEF"[value and 0x0f])
            }
        }
    }

private data class FirebaseIdentity(
    val uid: String,
    val idToken: String,
    val refreshToken: String,
    val expiresIn: Long,
)
