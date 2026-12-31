package cc.vmukha.cfolio.ui

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class ErrorsTest {
    private fun http(code: Int, body: String) =
        HttpException(Response.error<Any>(code, body.toResponseBody("application/json".toMediaType())))

    @Test fun `parseAmount accepts comma, dot and spaces`() {
        assertEquals(0.5, parseAmount("0,5")!!, 0.0)
        assertEquals(1234.5, parseAmount(" 1 234.5 ")!!, 1e-9)
        assertEquals(1e-8, parseAmount("0.00000001")!!, 0.0)
    }

    @Test fun `parseAmount rejects zero, negative and garbage`() {
        listOf("", "0", "-1", "abc", "1,2,3", "NaN", "Infinity").forEach { assertNull(it, parseAmount(it)) }
    }

    @Test fun `userMessage takes error field from backend json`() {
        assertEquals("amount must be greater than zero (400)",
            http(400, """{"error":"amount must be greater than zero"}""").userMessage())
    }

    @Test fun `userMessage falls back to status code`() {
        assertEquals("Ошибка сервера: 502", http(502, "<html>bad gateway</html>").userMessage())
    }

    @Test fun `401 is session expired`() {
        val e = http(401, "unauthorized")
        assertTrue(e.isUnauthorized())
        assertEquals("Сессия истекла", e.userMessage())
        assertFalse(http(403, "forbidden").isUnauthorized())
    }

    @Test fun `io error is no connection`() {
        assertEquals("Нет связи с сервером", IOException("boom").userMessage())
    }
}
