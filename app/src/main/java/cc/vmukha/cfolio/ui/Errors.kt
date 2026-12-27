package cc.vmukha.cfolio.ui

import cc.vmukha.cfolio.data.ErrorResponse
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException

private val json = Json { ignoreUnknownKeys = true }

fun Throwable.isUnauthorized() = this is HttpException && code() == 401

/** Человекочитаемое сообщение; для HTTP берёт поле error из тела ответа бэкенда. */
fun Throwable.userMessage(): String = when (this) {
    is HttpException -> {
        val body = runCatching { response()?.errorBody()?.string() }.getOrNull()
        val msg = body?.let { runCatching { json.decodeFromString<ErrorResponse>(it).error }.getOrNull() }
        when {
            code() == 401 -> "Сессия истекла"
            msg != null -> "$msg (${code()})"
            else -> "Ошибка сервера: ${code()}"
        }
    }
    is IOException -> "Нет связи с сервером"
    else -> message ?: javaClass.simpleName
}

/** Разбор количества: допускает запятую и пробелы. */
fun parseAmount(s: String): Double? =
    s.trim().replace(" ", "").replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }
