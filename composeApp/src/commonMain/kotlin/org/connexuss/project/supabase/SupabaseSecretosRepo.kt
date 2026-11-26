package org.connexuss.project.supabase

import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.functions.functions
import io.ktor.client.call.body
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import org.connexuss.project.encriptacion.EncriptacionSimetricaForo
import org.connexuss.project.misc.Supabase

/**
 * Claves simétricas (AES) de temas y conversaciones, guardadas en Supabase Vault.
 *
 * La app nunca toca Vault directamente: las dos operaciones pasan por Edge
 * Functions que usan la clave secreta en el servidor y exigen un usuario
 * con la sesión iniciada.
 *   - insertSimpleSecret  → guarda la clave de un tema/conversación nuevo
 *   - getSimpleSecret     → devuelve la clave de un tema/conversación
 */
interface ISecretosRepositorio {
    suspend fun insertarSecretoSimpleConRpc(temaId: String, claveHex: String)
    suspend fun recuperarSecretoSimpleRpc(name: String): EncriptacionSimetricaForo.VaultSecretSelect?
}

class SupabaseSecretosRepo : ISecretosRepositorio {

    override suspend fun insertarSecretoSimpleConRpc(temaId: String, claveHex: String) {
        val response = Supabase.client.functions.invoke(function = "insertSimpleSecret") {
            contentType(ContentType.Application.Json)
            setBody(mapOf("name" to temaId, "secret" to claveHex))
        }
        comprobarRespuesta(response, "insertSimpleSecret")
    }

    override suspend fun recuperarSecretoSimpleRpc(name: String): EncriptacionSimetricaForo.VaultSecretSelect? {
        val response = Supabase.client.functions.invoke(function = "getSimpleSecret") {
            contentType(ContentType.Application.Json)
            setBody(mapOf("name" to name))
        }
        comprobarRespuesta(response, "getSimpleSecret")
        return response.body<EncriptacionSimetricaForo.VaultSecretSelect?>()
    }

    private fun comprobarRespuesta(response: HttpResponse, funcion: String) {
        if (!response.status.isSuccess()) {
            throw RestException(
                error = "Error al invocar $funcion: ${response.status}",
                description = "La Edge Function $funcion devolvió un error",
                response = response,
            )
        }
    }
}
