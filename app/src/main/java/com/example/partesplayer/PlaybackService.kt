package com.example.partesplayer

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.media3.common.util.BitmapLoader
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import java.util.concurrent.Executors

/** Marca no Intent da notificação: o app abre direto na tela "Tocando agora". */
const val EXTRA_TOCANDO = "abrir_tocando"

private const val TAMANHO_CAPA = 512

/**
 * Serviço que mostra a notificação de mídia (capa, título, pausa, próxima)
 * e mantém a reprodução viva quando o app sai da tela ou é tirado dos recentes.
 */
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null
    private var capas: CapaLoader? = null

    override fun onCreate() {
        super.onCreate()
        Reproducao.iniciar(this)

        // Tocar na notificação abre o app direto na tela "Tocando agora".
        val abrir = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TOCANDO, true)
        }
        val toque = PendingIntent.getActivity(
            this, 0, abrir,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val loader = CapaLoader(this)
        capas = loader
        val nova = MediaSession.Builder(this, Reproducao.player)
            .setBitmapLoader(loader)
            .setSessionActivity(toque)
            .build()
        session = nova
        // O app toca direto no player, sem MediaController. Sem registrar a sessão aqui,
        // o serviço não sabe dela e a notificação de mídia nunca aparece.
        addSession(nova)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** Tirar dos recentes não encerra o serviço: a música continua e a notificação fica. */
    override fun onTaskRemoved(rootIntent: Intent?) {
    }

    override fun onDestroy() {
        session?.release()
        session = null
        capas?.liberar()
        capas = null
        super.onDestroy()
    }
}

/**
 * Carrega a capa de cada música pela própria faixa, e não pelo álbum. O Android junta no mesmo
 * "álbum" músicas soltas que têm o mesmo nome de álbum, e aí a notificação mostrava a capa de outra música.
 */
class CapaLoader(private val ctx: Context) : BitmapLoader {

    private val exec = MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor())
    private val cache = LruCache<String, Bitmap>(8)

    fun liberar() {
        exec.shutdown()
    }

    override fun supportsMimeType(mimeType: String): Boolean = mimeType.startsWith("image/")

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
        exec.submit<Bitmap> {
            BitmapFactory.decodeByteArray(data, 0, data.size)
                ?: throw IllegalArgumentException("Imagem inválida")
        }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> =
        exec.submit<Bitmap> {
            capaDaFaixa(uri) ?: throw IllegalStateException("Música sem capa")
        }

    private fun capaDaFaixa(uri: Uri): Bitmap? {
        val chave = uri.toString()
        val guardada = synchronized(cache) { cache.get(chave) }
        if (guardada != null) return guardada
        val nova = lerCapa(uri) ?: return null
        synchronized(cache) { cache.put(chave, nova) }
        return nova
    }

    private fun lerCapa(uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                return ctx.contentResolver.loadThumbnail(uri, Size(TAMANHO_CAPA, TAMANHO_CAPA), null)
            } catch (e: Exception) {
                // sem capa pelo sistema: tenta ler direto do arquivo
            }
        }
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(ctx, uri)
            val bytes = r.embeddedPicture
            if (bytes != null) BitmapFactory.decodeByteArray(bytes, 0, bytes.size) else null
        } catch (e: Exception) {
            null
        } finally {
            r.release()
        }
    }
}
