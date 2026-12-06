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
    const val NO_INTERNET = "Nincs internetkapcsolat. Ellenőrizd a mobilnetet vagy a wifit, és próbáld újra."
    const val TIMEOUT = "A szerver nem válaszolt időben. Próbáld újra kicsit később."
    const val CANNOT_CONNECT = "Nem sikerült kapcsolódni a szerverhez. Ellenőrizd az internetkapcsolatot, és próbáld újra."
    const val SECURE_CONNECTION =
        "Nem sikerült biztonságos kapcsolatot létesíteni. Nyilvános wifin előfordul, hogy előbb be kell jelentkezni."
    const val BAD_RESPONSE = "A szerver váratlan választ küldött. Próbáld újra kicsit később."
    const val UNKNOWN = "Váratlan hiba történt. Próbáld újra."

    /** Egy sikertelen HTTP-válasz üzenete; a [service] a szolgáltatás mássalhangzóval kezdődő neve, pl. „MÁV”. */
    fun http(service: String, code: Int): String = when {
        code == 429 -> "Túl sok kérés ment a $service szerverének. Várj egy percet, és próbáld újra."
        code >= 500 -> "A $service szervere most nem elérhető (hibakód: $code). Próbáld újra kicsit később."
        else -> "A $service szervere hibát jelzett (hibakód: $code). Próbáld újra kicsit később."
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
