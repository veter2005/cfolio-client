package cc.vmukha.cfolio.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.POST
import retrofit2.http.Query

@Serializable
data class LoginRequest(val username: String, val password: String)

@Serializable
data class User(
    val id: Long,
    val username: String,
    @SerialName("is_admin") val isAdmin: Boolean = false,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class LoginResponse(val token: String, val user: User)

interface CfolioApi {
    @POST("api/auth/login")
    suspend fun login(@Body body: LoginRequest): LoginResponse

    @GET("api/auth/me")
    suspend fun me(): User

    @GET("api/portfolio")
    suspend fun portfolio(): Portfolio

    @GET("api/search")
    suspend fun search(@Query("q") q: String): List<CoinInfo>

    @POST("api/assets")
    suspend fun addAsset(@Body body: AddAssetRequest): AssetDto

    @PUT("api/assets/{id}")
    suspend fun updateAsset(@Path("id") id: Long, @Body body: UpdateAssetRequest): StatusResponse

    @DELETE("api/assets/{id}")
    suspend fun deleteAsset(@Path("id") id: Long): StatusResponse

    /** Стоимость портфеля (или одного актива при coin != null) по рыночным ценам. */
    @GET("api/history/coins")
    suspend fun coinHistory(@Query("days") days: Int, @Query("coin") coin: String? = null): List<HistoryPoint>
}

@Serializable
data class AssetWithPrice(
    val id: Long,
    @SerialName("coin_id") val coinId: String,
    val symbol: String,
    val name: String = "",
    val amount: Double,
    @SerialName("added_at") val addedAt: String? = null,
    @SerialName("current_price") val currentPrice: Double = 0.0,
    val value: Double = 0.0,
    @SerialName("change_24h") val change24h: Double = 0.0,
)

@Serializable
data class Portfolio(
    val assets: List<AssetWithPrice> = emptyList(),
    @SerialName("total_value") val totalValue: Double = 0.0,
    @SerialName("change_24h") val change24h: Double = 0.0,
)

@Serializable
data class HistoryPoint(val timestamp: Long, val value: Double)

@Serializable
data class CoinInfo(val id: String, val symbol: String, val name: String = "")

@Serializable
data class AddAssetRequest(
    @SerialName("coin_id") val coinId: String,
    val symbol: String,
    val name: String,
    val amount: Double,
)

@Serializable
data class UpdateAssetRequest(val amount: Double)

@Serializable
data class AssetDto(val id: Long, @SerialName("coin_id") val coinId: String, val symbol: String, val amount: Double)

@Serializable
data class StatusResponse(val status: String? = null)

@Serializable
data class ErrorResponse(val error: String? = null)
