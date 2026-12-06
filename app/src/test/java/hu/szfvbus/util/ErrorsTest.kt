package hu.szfvbus.util

import hu.szfvbus.data.api.ApiException
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class ErrorsTest {
    @Test
    fun noInternetHidesTheEnglishSystemMessage() {
        val e = ApiException(ErrorMessages.CANNOT_CONNECT, UnknownHostException("Unable to resolve host \"mavplusz.hu\""))
        assertEquals(ErrorMessages.NO_INTERNET, e.userMessage())
    }

    @Test
    fun networkErrorsByKind() {
        assertEquals(ErrorMessages.TIMEOUT, ApiException("x", SocketTimeoutException("timeout")).userMessage())
        assertEquals(ErrorMessages.CANNOT_CONNECT, ApiException("x", ConnectException("Failed to connect")).userMessage())
    }

    @Test
    fun ownHungarianMessagesStayUnchanged() {
        val http = ApiException(ErrorMessages.http("MÁV", 503))
        assertEquals("A MÁV szervere most nem elérhető (hibakód: 503). Próbáld újra kicsit később.", http.userMessage())
        assertEquals("Ismeretlen megálló", UserFacingException("Ismeretlen megálló").userMessage())
    }

    @Test
    fun technicalErrorsGetAGenericMessage() {
        assertEquals(ErrorMessages.BAD_RESPONSE, SerializationException("Unexpected JSON token").userMessage())
        assertEquals(ErrorMessages.UNKNOWN, IllegalStateException("Attempt to invoke virtual method").userMessage())
    }
}
