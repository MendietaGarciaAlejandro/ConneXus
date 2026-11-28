package org.connexuss.project.interfaces.notificaciones

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.decodeRecord
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import org.connexuss.project.comunicacion.Post
import org.connexuss.project.misc.Supabase
import org.connexuss.project.misc.UsuarioPrincipal

val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

class HiloState(hiloId: String) {
    // Expuesto a la UI
    var newPostsCount: MutableState<Int> = mutableStateOf(0)

    private val scope: CoroutineScope = MainScope()
    // Creamos un solo canal que reusaremos
    private val channel: RealtimeChannel =
        Supabase.client.realtime.channel("public:post")

    private fun startListeningToNewPosts(currentIdhilo: String) {
        runCatching {
            channel
                .postgresChangeFlow<PostgresAction.Insert>(schema = "public") {
                    table = "post"
                }
                .map { it.decodeRecord<Post>() }
                .filter { it.idHilo == currentIdhilo }
                .filter { it.idFirmante != UsuarioPrincipal?.idUnico }
                .onEach { newPostsCount.value++ }
                .launchIn(scope)
        }.onFailure { e ->
            // Si ya estás suscrito o cualquier otro fallo, simplemente lo ignoras
            println("⚠️ No se pudo iniciar el flow de cambios: ${e.message}")
        }
    }

    init {
        scope.launch {
            startListeningToNewPosts(hiloId)
            // Suscríbete SOLO si no ha habido excepción al montar el flow
            try {
                channel.subscribe()
            } catch (e: Exception) {
                // loguea, pero no rompas la app
                println("⚠️ No se pudo subscribe al canal de realtime: ${e.message}")
            }
        }
    }

    /** Llamar para detener la escucha (por ejemplo al desmontar el Composable) */
    suspend fun stop() {
        // intenta limpiar, pero sin lanzar
        runCatching { channel.unsubscribe() }
        scope.cancel()
    }

    /** Resetear contador (por ejemplo al pulsar refresh) */
    fun reset() {
        newPostsCount.value = 0
    }

    private fun onNewPost() {
        newPostsCount.value++
    }

    fun resetCounter() {
        newPostsCount = mutableStateOf(0)
    }
}
