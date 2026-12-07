package github.shkesar.tictactoe

object FirebaseConfig {
    const val API_KEY = "AIzaSyCFieKKlkJ-7uOEE2oJFNy8mfnA6KZU8_Q"
    const val DATABASE_URL = "https://tic-tac-toe-ultimate-4eec1-default-rtdb.firebaseio.com"

    val isConfigured: Boolean
        get() = API_KEY.isNotBlank() && DATABASE_URL.startsWith("https://")
}
