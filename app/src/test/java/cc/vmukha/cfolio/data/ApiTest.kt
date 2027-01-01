package cc.vmukha.cfolio.data

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Контракт с бэкендом cfolio: пути, заголовки, имена полей JSON. */
class ApiTest {
    private lateinit var server: MockWebServer
    private var token: String? = null
    private lateinit var api: CfolioApi

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
        api = ApiFactory.create(server.url("/").toString()) { token }
    }

    @After fun tearDown() = server.shutdown()

    private fun enqueue(body: String, code: Int = 200) =
        server.enqueue(MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body))

    private fun bodyJson() = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject

    @Test fun normalizeBaseUrl() {
        assertEquals("https://cfolio.vmukha.cc/", ApiFactory.normalizeBaseUrl(" cfolio.vmukha.cc "))
        assertEquals("https://x.y/api/", ApiFactory.normalizeBaseUrl("https://x.y/api"))
        assertEquals("http://localhost:8080/", ApiFactory.normalizeBaseUrl("http://localhost:8080/"))
    }

    @Test fun `login posts credentials without auth header and parses user`() = runTest {
        enqueue("""{"token":"jwt","user":{"id":7,"username":"vm","is_admin":true,"created_at":"2026-01-01T00:00:00Z","extra":1}}""")
        val r = api.login(LoginRequest("vm", "secret"))
        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/api/auth/login", req.path)
        assertNull(req.getHeader("Authorization"))
        val body = Json.parseToJsonElement(req.body.readUtf8()).jsonObject
        assertEquals("vm", body["username"]!!.jsonPrimitive.content)
        assertEquals("secret", body["password"]!!.jsonPrimitive.content)
        assertEquals("jwt", r.token)
        assertEquals(7L, r.user.id)
        assertTrue(r.user.isAdmin)
    }

    @Test fun `bearer token is sent after login`() = runTest {
        token = "abc"
        enqueue("""{"assets":[],"total_value":0,"change_24h":0}""")
        api.portfolio()
        assertEquals("Bearer abc", server.takeRequest().getHeader("Authorization"))
    }

    @Test fun `portfolio parses snake_case fields`() = runTest {
        enqueue("""{"assets":[{"id":1,"user_id":7,"coin_id":"bitcoin","symbol":"btc","name":"Bitcoin","amount":0.5,
            "added_at":"2026-12-01T10:00:00Z","current_price":90000,"value":45000,"change_24h":-1.5,"price_change_24h":0}],
            "total_value":45000,"change_24h":-1.5}""")
        val p = api.portfolio()
        val a = p.assets.single()
        assertEquals("bitcoin", a.coinId)
        assertEquals(90000.0, a.currentPrice, 0.0)
        assertEquals(-1.5, a.change24h, 0.0)
        assertEquals(45000.0, p.totalValue, 0.0)
    }

    @Test fun `coin history passes days and optional coin`() = runTest {
        enqueue("""[{"timestamp":1767000000000,"value":1.5}]""")
        enqueue("[]")
        val pts = api.coinHistory(30)
        api.coinHistory(7, "ethereum")
        assertEquals("/api/history/coins?days=30", server.takeRequest().path)
        assertEquals("/api/history/coins?days=7&coin=ethereum", server.takeRequest().path)
        assertEquals(1767000000000L, pts.single().timestamp)
    }

    @Test fun `history all parses total and per-coin series`() = runTest {
        enqueue("""{"total":[{"timestamp":1,"value":10},{"timestamp":2,"value":12}],
            "coins":{"bitcoin":[{"timestamp":1,"value":7}],"ethereum":[]}}""")
        val r = api.historyAll(365)
        assertEquals("/api/history/all?days=365", server.takeRequest().path)
        assertEquals(2, r.total.size)
        assertEquals(setOf("bitcoin", "ethereum"), r.coins.keys)
        assertEquals(7.0, r.coins.getValue("bitcoin").single().value, 0.0)
    }

    @Test fun `history all on old backend is 404`() = runTest {
        server.enqueue(MockResponse().setResponseCode(404).setBody("404 page not found"))
        val e = runCatching { api.historyAll(30) }.exceptionOrNull()
        assertTrue(e is retrofit2.HttpException && e.code() == 404)
    }

    @Test fun `add asset uses snake_case keys`() = runTest {
        enqueue("""{"id":5,"coin_id":"bitcoin","symbol":"BTC","amount":1}""", 201)
        api.addAsset(AddAssetRequest("bitcoin", "BTC", "Bitcoin", 1.0))
        val b = bodyJson()
        assertEquals(setOf("coin_id", "symbol", "name", "amount"), b.keys)
    }

    @Test fun `update and delete asset paths`() = runTest {
        enqueue("""{"status":"ok"}"""); enqueue("""{"status":"ok"}""")
        api.updateAsset(5, UpdateAssetRequest(2.0))
        api.deleteAsset(5)
        server.takeRequest().let { assertEquals("PUT /api/assets/5", "${it.method} ${it.path}") }
        server.takeRequest().let { assertEquals("DELETE /api/assets/5", "${it.method} ${it.path}") }
    }

    // Go-структуры без JSON-тегов на бэкенде → ключи с заглавной буквы.
    @Test fun `change password uses capitalized keys`() = runTest {
        enqueue("""{"status":"ok"}""")
        api.changeMyPassword(ChangePasswordRequest("old", "newpass12"))
        assertEquals(setOf("OldPassword", "NewPassword"), bodyJson().keys)
    }

    @Test fun `admin create user and reset password use capitalized keys`() = runTest {
        enqueue("""{"id":9,"username":"bob","is_admin":false}""", 201)
        enqueue("""{"status":"ok"}""")
        api.adminCreateUser(AdminCreateUserRequest("bob", "password1", false))
        assertEquals(setOf("Username", "Password", "IsAdmin"), bodyJson().keys)
        api.adminResetPassword(9, AdminPasswordRequest("password2"))
        assertEquals(setOf("Password"), bodyJson().keys)
    }

    @Test fun `create invite sends expires_hours and parses invite`() = runTest {
        enqueue("""{"token":"deadbeef","created_by":1,"created_by_name":"vm","expires_at":"2027-01-03T00:00:00Z","used_at":null,"used_by":null,"created_at":"2026-12-31T00:00:00Z"}""", 201)
        val inv = api.adminCreateInvite(CreateInviteRequest(72))
        assertEquals(72, bodyJson()["expires_hours"]!!.jsonPrimitive.content.toInt())
        assertEquals("deadbeef", inv.token)
        assertNull(inv.usedAt)
    }

    @Test fun `providers health parses nanosecond cooldown`() = runTest {
        enqueue("""[{"name":"binance","healthy":true,"failures":0,"cooldown_end_unix":0},
            {"name":"coingecko","healthy":false,"failures":3,"cooldown_end_unix":1767200000000000000}]""")
        val p = api.adminProviders()
        assertTrue(p[0].healthy)
        assertFalse(p[1].healthy)
        assertEquals(1767200000000000000L, p[1].cooldownEnd)
    }
}
