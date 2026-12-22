package github.shkesar.tictactoe

object FirebaseConfig {
    const val API_KEY = "AIzaSyCFieKKlkJ-7uOEE2oJFNy8mfnA6KZU8_Q"
    const val DATABASE_URL = "https://tic-tac-toe-ultimate-4eec1-default-rtdb.firebaseio.com"

    val isConfigured: Boolean
        get() = API_KEY.isNotBlank() && DATABASE_URL.startsWith("https://")
}

/** The modes offered to players: Online only when Firebase is set up. */
val availableModes: List<Mode> =
    Mode.entries.filter { it != Mode.ONLINE || FirebaseConfig.isConfigured }

/** Privacy policy, published with the website (composeApp/src/wasmJsMain/resources/privacy.html). */
const val PRIVACY_POLICY_URL = "https://shkesar.github.io/TicTacToe/privacy.html"
