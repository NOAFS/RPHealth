package io.github.noafs.rphealth.link

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.util.Log
import io.github.noafs.rphealth.RPHealthApp
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * La puerta por la que Urdimbre lee cómo van el héroe y el poblado. Está abierta sin permiso porque las dos apps
 * pueden tener firmas distintas: [UrdimbreLink.answer] comprueba quién llama. Solo existe [call]; lo demás no hace nada.
 */
class StateProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle = try {
        val app = context!!.applicationContext as RPHealthApp
        app.link.answer(caller(app.packageManager), method, extras?.getByteArray("request")) {
            // Se cuenta lo último guardado, sin ponerse a jugar el tiempo pasado.
            runBlocking { withTimeoutOrNull(WAIT_MILLIS) { app.repository.stateForUrdimbre() } }
        }
    } catch (e: Exception) {
        // Sin el mensaje, que podría llevar datos.
        Log.w("RPHealth", "No se ha podido contestar: ${e.javaClass.name} en ${e.stackTrace.take(6)}")
        UrdimbreLink.error("failed")
    }

    /** El nombre lo verifica Android. Además tiene que ser la única app de su uid. null si no está claro quién llama. */
    private fun caller(packages: PackageManager): String? = try {
        callingPackage?.takeIf { packages.getPackagesForUid(Binder.getCallingUid())?.singleOrNull() == it }
    } catch (_: RuntimeException) {
        // Si el nombre no es de quien llama o no viene, Android 11 y anteriores lanzan un error en vez de devolver null.
        null
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?) = 0

    private companion object {
        const val WAIT_MILLIS = 3_000L
    }
}
