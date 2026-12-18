package com.example.partesplayer

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import org.json.JSONArray
import org.json.JSONObject

/**
 * Único player do app. Ele fica no processo do app, então a tela e o serviço
 * de notificação usam a mesma música e a mesma fila.
 * A fila (ids, música atual e posição) é salva sempre que muda.
 */
object Reproducao {

    private const val PREFS = "partes"
    private lateinit var ctx: Context

    lateinit var player: ExoPlayer
        private set

    class FilaSalva(val ids: List<String>, val indice: Int, val pos: Long)

    fun iniciar(context: Context) {
        if (::player.isInitialized) return
        ctx = context.applicationContext
        player = ExoPlayer.Builder(ctx)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
        player.addListener(object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) {
                if (events.contains(Player.EVENT_TIMELINE_CHANGED) ||
                    events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION) ||
                    events.contains(Player.EVENT_IS_PLAYING_CHANGED) ||
                    events.contains(Player.EVENT_POSITION_DISCONTINUITY)
                ) {
                    salvar()
                }
            }
        })
    }

    fun salvar() {
        if (!::player.isInitialized) return
        val ids = JSONArray()
        for (i in 0 until player.mediaItemCount) {
            ids.put(player.getMediaItemAt(i).mediaId)
        }
        val obj = JSONObject()
            .put("ids", ids)
            .put("indice", player.currentMediaItemIndex)
            .put("pos", player.currentPosition)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString("fila", obj.toString())
            .apply()
    }

    fun filaSalva(context: Context): FilaSalva? {
        val texto = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("fila", null) ?: return null
        return try {
            val obj = JSONObject(texto)
            val arr = obj.getJSONArray("ids")
            FilaSalva(List(arr.length()) { arr.getString(it) }, obj.getInt("indice"), obj.getLong("pos"))
        } catch (e: Exception) {
            null
        }
    }
}
