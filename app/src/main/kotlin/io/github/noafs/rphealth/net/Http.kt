package io.github.noafs.rphealth.net

import io.github.noafs.rphealth.BuildConfig
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request

/** Una respuesta con su código de HTTP. */
interface Coded { val code: Int }

/** El único cliente de internet del juego. Android no deja pedir MKCOL ni MOVE con el suyo. */
val http: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        // Una redirección se llevaría las claves a otro sitio.
        .followRedirects(false)
        .followSslRedirects(false)
        .build()
}

fun request(url: String): Request.Builder = try {
    Request.Builder().url(url).header("User-Agent", "RPHealth/${BuildConfig.VERSION_NAME}")
} catch (e: IllegalArgumentException) {
    throw java.io.IOException("Dirección imposible", e)
}
