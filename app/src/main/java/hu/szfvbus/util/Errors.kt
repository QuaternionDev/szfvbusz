package hu.szfvbus.util

import kotlinx.serialization.SerializationException
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * Hiba, amelynek az üzenete magyarul, a felhasználónak szól, így változtatás nélkül megjeleníthető.
 * A technikai részletek a [cause]-ban maradnak.
 */
open class UserFacingException(message: String, cause: Throwable? = null) : IOException(message, cause)

object ErrorMessages {
    val NO_INTERNET: String
        get() = tr(
            "Nincs internetkapcsolat. Ellenőrizd a mobilnetet vagy a wifit, és próbáld újra.",
            "No internet connection. Check your mobile data or Wi-Fi and try again.",
        )
    val TIMEOUT: String
        get() = tr(
            "A szerver nem válaszolt időben. Próbáld újra kicsit később.",
            "The server did not respond in time. Try again a little later.",
        )
    val CANNOT_CONNECT: String
        get() = tr(
            "Nem sikerült kapcsolódni a szerverhez. Ellenőrizd az internetkapcsolatot, és próbáld újra.",
            "Could not connect to the server. Check your internet connection and try again.",
        )
    val SECURE_CONNECTION: String
        get() = tr(
            "Nem sikerült biztonságos kapcsolatot létesíteni. Nyilvános wifin előfordul, hogy előbb be kell jelentkezni.",
            "Could not establish a secure connection. On public Wi-Fi you may need to sign in first.",
        )
    val BAD_RESPONSE: String
        get() = tr(
            "A szerver váratlan választ küldött. Próbáld újra kicsit később.",
            "The server sent an unexpected response. Try again a little later.",
        )
    val UNKNOWN: String get() = tr("Váratlan hiba történt. Próbáld újra.", "Something went wrong. Try again.")

    /** Egy sikertelen HTTP-válasz üzenete; a [service] a szolgáltatás mássalhangzóval kezdődő neve, pl. „MÁV”. */
    fun http(service: String, code: Int): String = when {
        code == 429 -> tr(
            "Túl sok kérés ment a $service szerverének. Várj egy percet, és próbáld újra.",
            "Too many requests were sent to the $service server. Wait a minute and try again.",
        )
        code >= 500 -> tr(
            "A $service szervere most nem elérhető (hibakód: $code). Próbáld újra kicsit később.",
            "The $service server is not available right now (error code: $code). Try again a little later.",
        )
        else -> tr(
            "A $service szervere hibát jelzett (hibakód: $code). Próbáld újra kicsit később.",
            "The $service server reported an error (error code: $code). Try again a little later.",
        )
    }
}

/**
 * Felhasználóbarát, magyar hibaüzenet. A hálózati hibák angol rendszerüzenetei (például „Unable to resolve
 * host…”) nem jutnak ki: a hiba fajtája szerinti magyarázat jelenik meg helyettük.
 */
fun Throwable.userMessage(): String {
    val chain = generateSequence(this) { it.cause }.take(MAX_CAUSE_DEPTH).toList()
    return when {
        chain.any { it is UnknownHostException } -> ErrorMessages.NO_INTERNET
        chain.any { it is SocketTimeoutException } -> ErrorMessages.TIMEOUT
        chain.any { it is ConnectException || it is NoRouteToHostException } -> ErrorMessages.CANNOT_CONNECT
        chain.any { it is SSLException } -> ErrorMessages.SECURE_CONNECTION
        this is UserFacingException -> message?.takeIf { it.isNotBlank() } ?: ErrorMessages.UNKNOWN
        chain.any { it is SerializationException } -> ErrorMessages.BAD_RESPONSE
        else -> ErrorMessages.UNKNOWN
    }
}

private const val MAX_CAUSE_DEPTH = 8
