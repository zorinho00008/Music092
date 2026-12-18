package com.example.partesplayer

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.LruCache
import android.util.Size
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.PopupMenu
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.concurrent.Executors
import kotlin.math.abs

private val BG = 0xFF0E0E13.toInt()
private val SURF = 0xFF1A1A22.toInt()
private val SURF2 = 0xFF262632.toInt()
private val ACC = 0xFFB388FF.toInt()
private val TXT = 0xFFFFFFFF.toInt()
private val SUB = 0xFF9A9AAA.toInt()
private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
private val PALETTE = intArrayOf(
    0xFF7C4DFF.toInt(), 0xFFFF4081.toInt(), 0xFF00B8A9.toInt(), 0xFFFF8F00.toInt(), 0xFF448AFF.toInt()
)

/** Uma música. [pasta] é a subpasta de primeiro nível ("" se estiver direto na pasta escolhida). */
data class Song(
    val id: String,
    val title: String,
    val artist: String,
    val pasta: String,
    val arquivo: String,
    val albumId: Long
)

/** Uma playlist: uma subpasta da pasta escolhida. */
class Pasta(val nome: String, val musicas: MutableList<Song>)

private class Row(
    val root: LinearLayout, val img: ImageView,
    val t1: TextView, val t2: TextView, val badge: TextView, val more: Ico
)

class FilaVH(
    val root: LinearLayout, val alca: Ico, val img: ImageView,
    val t1: TextView, val t2: TextView, val more: Ico
) : RecyclerView.ViewHolder(root)

/** Ícones desenhados em código (grade 24x24), sem precisar de arquivos de imagem. */
class Ico(c: Context, var type: Int, var col: Int = Color.WHITE) : View(c) {
    companion object {
        const val PLAY = 0; const val PAUSE = 1; const val NEXT = 2; const val PREV = 3
        const val SHUF = 4; const val REP = 5; const val DOWN = 6; const val MORE = 7; const val BACK = 8
        const val QUEUE = 9; const val HANDLE = 10
    }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    fun set(t: Int, color: Int = col) { type = t; col = color; invalidate() }

    private fun path(v: FloatArray, close: Boolean): Path {
        val pa = Path()
        pa.moveTo(v[0], v[1])
        var i = 2
        while (i < v.size) { pa.lineTo(v[i], v[i + 1]); i += 2 }
        if (close) pa.close()
        return pa
    }

    override fun onDraw(cv: Canvas) {
        val w = width - paddingLeft - paddingRight
        val h = height - paddingTop - paddingBottom
        val s = minOf(w, h) / 24f
        cv.save()
        cv.translate(paddingLeft + (w - 24 * s) / 2, paddingTop + (h - 24 * s) / 2)
        cv.scale(s, s)
        p.color = col
        p.strokeWidth = 2f
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        fun fill(vararg v: Float) { p.style = Paint.Style.FILL; cv.drawPath(path(v, true), p) }
        fun line(vararg v: Float) { p.style = Paint.Style.STROKE; cv.drawPath(path(v, false), p) }
        when (type) {
            PLAY -> fill(7f, 4f, 7f, 20f, 20f, 12f)
            PAUSE -> { fill(6f, 4f, 10f, 4f, 10f, 20f, 6f, 20f); fill(14f, 4f, 18f, 4f, 18f, 20f, 14f, 20f) }
            NEXT -> { fill(5f, 5f, 5f, 19f, 15f, 12f); fill(16f, 5f, 19f, 5f, 19f, 19f, 16f, 19f) }
            PREV -> { fill(19f, 5f, 19f, 19f, 9f, 12f); fill(5f, 5f, 8f, 5f, 8f, 19f, 5f, 19f) }
            SHUF -> {
                line(3f, 7f, 7f, 7f, 17f, 17f, 19f, 17f)
                line(3f, 17f, 7f, 17f, 10f, 14f)
                line(14f, 10f, 17f, 7f, 19f, 7f)
                fill(18f, 14f, 22f, 17f, 18f, 20f)
                fill(18f, 4f, 22f, 7f, 18f, 10f)
            }
            REP -> {
                line(4f, 12f, 4f, 7f, 17f, 7f)
                line(20f, 12f, 20f, 17f, 7f, 17f)
                fill(16f, 4f, 21f, 7f, 16f, 10f)
                fill(8f, 14f, 3f, 17f, 8f, 20f)
            }
            DOWN -> line(5f, 9f, 12f, 16f, 19f, 9f)
            MORE -> {
                p.style = Paint.Style.FILL
                cv.drawCircle(5f, 12f, 2f, p)
                cv.drawCircle(12f, 12f, 2f, p)
                cv.drawCircle(19f, 12f, 2f, p)
            }
            BACK -> line(15f, 5f, 8f, 12f, 15f, 19f)
            QUEUE -> {
                line(4f, 6f, 16f, 6f)
                line(4f, 12f, 16f, 12f)
                line(4f, 18f, 11f, 18f)
                fill(16f, 15f, 21f, 18.5f, 16f, 22f)
            }
            HANDLE -> {
                line(6f, 9f, 18f, 9f)
                line(6f, 15f, 18f, 15f)
            }
        }
        cv.restore()
    }
}

class MainActivity : AppCompatActivity() {

    private val player: ExoPlayer
        get() = Reproducao.player

    private val partes = PartesManager()

    private val songs = mutableListOf<Song>()
    private val byId = HashMap<String, Song>()
    private val pastas = mutableListOf<Pasta>()
    private var root: String? = null
    private var pastaAberta: Pasta? = null
    private var semPermissao = false

    private var listaPastas: List<Pasta> = emptyList()
    private var listaMusicas: List<Song> = emptyList()

    private var tab = 0
    private var pick = false
    private val picked = mutableListOf<String>()
    private var contexto: List<String> = emptyList()
    private var shuffleOn = false
    private var repeatOn = false
    private var seeking = false

    private val ui = Handler(Looper.getMainLooper())
    private val io = Executors.newFixedThreadPool(2)
    private val covers = LruCache<String, Bitmap>(100)
    private val prefs by lazy { getSharedPreferences("partes", Context.MODE_PRIVATE) }

    private val pickFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        onPastaEscolhida(uri)
    }

    private val listenerPlayer = object : Player.Listener {
        override fun onEvents(p: Player, events: Player.Events) { atualizarFilaTela() }
        override fun onIsPlayingChanged(isPlaying: Boolean) { refreshPlayState() }
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { showCurrent(mediaItem?.mediaId) }
    }

    private lateinit var list: ListView
    private lateinit var empty: TextView
    private lateinit var search: EditText
    private lateinit var actions: LinearLayout
    private lateinit var dica: TextView
    private lateinit var titulo: TextView
    private lateinit var btnVoltar: Ico
    private lateinit var btnPasta: TextView
    private lateinit var songAdapter: BaseAdapter
    private lateinit var folderAdapter: BaseAdapter
    private lateinit var groupAdapter: BaseAdapter

    private lateinit var mini: LinearLayout
    private lateinit var miniImg: ImageView
    private lateinit var miniT1: TextView
    private lateinit var miniT2: TextView
    private lateinit var miniPlay: Ico

    private lateinit var full: LinearLayout
    private lateinit var fullImg: ImageView
    private lateinit var fullT1: TextView
    private lateinit var fullT2: TextView
    private lateinit var chip: TextView
    private lateinit var seek: SeekBar
    private lateinit var tCur: TextView
    private lateinit var tTot: TextView
    private lateinit var fullPlay: Ico
    private lateinit var shufIco: Ico
    private lateinit var repIco: Ico

    private lateinit var filaTela: LinearLayout
    private lateinit var raiz: FrameLayout
    private lateinit var filaLista: RecyclerView
    private lateinit var filaContador: TextView
    private lateinit var filaAdapter: FilaAdapter

    private val ticker = object : Runnable {
        override fun run() {
            val d = player.duration
            if (full.visibility == View.VISIBLE && d > 0) {
                seek.max = d.toInt()
                if (!seeking) {
                    seek.progress = player.currentPosition.toInt()
                    tCur.text = fmt(player.currentPosition)
                }
                tTot.text = fmt(d)
            }
            ui.postDelayed(this, 500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Reproducao.iniciar(this)
        startService(Intent(this, PlaybackService::class.java))
        partes.carregarDe(prefs.getString("grupos", "") ?: "")
        root = prefs.getString("root", null)
        buildUi()
        tratarIntent(intent)
        player.addListener(listenerPlayer)
        ui.post(ticker)
        pedirPermissoes()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        tratarIntent(intent)
    }

    /** Veio do toque na notificação: abre direto a tela "Tocando agora". */
    private fun tratarIntent(i: Intent?) {
        if (i == null || !i.getBooleanExtra(EXTRA_TOCANDO, false)) return
        i.removeExtra(EXTRA_TOCANDO)
        filaTela.animate().cancel()
        filaTela.visibility = View.GONE
        filaTela.translationX = 0f
        full.visibility = View.VISIBLE
    }

    // ---------- ajudantes ----------
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun lp(w: Int, h: Int, wt: Float = 0f) = LinearLayout.LayoutParams(w, h, wt)
    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()
    private fun fmt(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)
    private fun songUri(id: String): Uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id.toLong())

    private fun bg(col: Int, r: Int) = GradientDrawable().apply { setColor(col); cornerRadius = dp(r).toFloat() }

    private fun tv(t: String, sp: Float, col: Int, bold: Boolean = false) = TextView(this).apply {
        text = t; textSize = sp; setTextColor(col); maxLines = 1; ellipsize = TextUtils.TruncateAt.END
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun ico(t: Int, col: Int = TXT, pad: Int = 8, click: () -> Unit): Ico =
        Ico(this, t, col).apply { setPadding(dp(pad), dp(pad), dp(pad), dp(pad)); setOnClickListener { click() } }

    private fun round(v: View, r: Int) {
        v.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, o: Outline) { o.setRoundRect(0, 0, view.width, view.height, dp(r).toFloat()) }
        }
        v.clipToOutline = true
    }

    /** Monta o item do player com título, artista e capa (usada pela notificação). */
    private fun itemDe(id: String): MediaItem? {
        val s = byId[id] ?: return null
        // A capa é da própria faixa (o CapaLoader do serviço lê por ela). Pelo álbum, músicas
        // que o Android junta no mesmo "álbum" acabavam com a capa de outra música.
        val meta = MediaMetadata.Builder()
            .setTitle(s.title)
            .setArtist(s.artist)
            .setArtworkUri(songUri(id))
            .build()
        return MediaItem.Builder()
            .setUri(songUri(id))
            .setMediaId(id)
            .setMediaMetadata(meta)
            .build()
    }

    // ---------- interface ----------
    private fun buildUi() {
        songAdapter = object : BaseAdapter() {
            override fun getCount() = listaMusicas.size
            override fun getItem(i: Int): Any = listaMusicas[i]
            override fun getItemId(i: Int) = i.toLong()
            override fun getView(i: Int, v: View?, p: ViewGroup?): View {
                val r = (v?.tag as? Row) ?: newRow()
                val s = listaMusicas[i]
                r.t1.text = s.title
                r.t2.text = s.artist
                loadCover(s, 156, r.img)
                r.more.visibility = View.GONE
                r.more.setOnClickListener(null)
                r.badge.visibility = View.VISIBLE
                r.badge.textSize = 12f
                val idx = picked.indexOf(s.id)
                val g = partes.grupoDaFaixa(s.id)
                when {
                    pick && idx >= 0 -> { r.badge.text = "${idx + 1}"; r.badge.setTextColor(BG); r.badge.background = bg(ACC, 14) }
                    g != null -> { r.badge.text = "P${g.faixas.indexOf(s.id) + 1}/${g.faixas.size}"; r.badge.setTextColor(ACC); r.badge.background = bg(SURF2, 12) }
                    else -> { r.badge.text = ""; r.badge.background = null }
                }
                r.root.setBackgroundColor(if (pick && idx >= 0) SURF else Color.TRANSPARENT)
                return r.root
            }
        }

        folderAdapter = object : BaseAdapter() {
            override fun getCount() = listaPastas.size
            override fun getItem(i: Int): Any = listaPastas[i]
            override fun getItemId(i: Int) = i.toLong()
            override fun getView(i: Int, v: View?, p: ViewGroup?): View {
                val r = (v?.tag as? Row) ?: newRow()
                val pasta = listaPastas[i]
                r.t1.text = pasta.nome
                r.t2.text = "${pasta.musicas.size} músicas"
                loadCover(pasta.musicas[0], 156, r.img)
                r.badge.visibility = View.GONE
                r.more.visibility = View.VISIBLE
                r.more.setOnClickListener { menuDaPasta(it, pasta) }
                r.root.setBackgroundColor(Color.TRANSPARENT)
                return r.root
            }
        }

        groupAdapter = object : BaseAdapter() {
            override fun getCount() = partes.listarGrupos().size
            override fun getItem(i: Int): Any = partes.listarGrupos()[i]
            override fun getItemId(i: Int) = i.toLong()
            override fun getView(i: Int, v: View?, p: ViewGroup?): View {
                val r = (v?.tag as? Row) ?: newRow()
                val g = partes.listarGrupos()[i]
                r.t1.text = g.nome
                r.t2.text = g.faixas.mapIndexed { k, id -> "${k + 1}. ${byId[id]?.title ?: "?"}" }.joinToString("   ")
                byId[g.faixas[0]]?.let { loadCover(it, 156, r.img) }
                r.more.visibility = View.GONE
                r.more.setOnClickListener(null)
                r.badge.visibility = View.VISIBLE
                r.badge.textSize = 12f
                r.badge.text = "${g.faixas.size} partes"
                r.badge.setTextColor(ACC)
                r.badge.background = bg(SURF2, 12)
                r.root.setBackgroundColor(Color.TRANSPARENT)
                return r.root
            }
        }

        val rootF = RaizFila(this).apply { setBackgroundColor(BG) }
        raiz = rootF
        val main = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(16), dp(20), dp(8))
        }
        btnVoltar = ico(Ico.BACK, TXT, 8) { voltarNivel() }
        titulo = tv("Partes Player", 24f, TXT, true)
        btnPasta = tv("Escolher pasta", 13f, ACC, true).apply {
            gravity = Gravity.CENTER
            background = bg(SURF2, 18)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            setOnClickListener { escolherPasta() }
        }
        header.addView(btnVoltar, lp(dp(40), dp(40)))
        header.addView(titulo, lp(0, WRAP, 1f).apply { leftMargin = dp(8) })
        header.addView(btnPasta, lp(WRAP, WRAP))
        main.addView(header, lp(MATCH, WRAP))

        search = EditText(this).apply {
            hint = "Buscar música ou artista"; setHintTextColor(SUB); setTextColor(TXT); textSize = 15f
            isSingleLine = true; background = bg(SURF2, 24); setPadding(dp(18), dp(10), dp(18), dp(10))
            addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(s: Editable?) { atualizarLista() }
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            })
        }
        main.addView(search, lp(MATCH, WRAP).apply { setMargins(dp(16), 0, dp(16), dp(8)) })

        // barra única: abas + ações, arrastável pro lado quando não cabe
        actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val barraScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipToPadding = false
            setPadding(dp(12), 0, dp(12), dp(4))
            addView(actions, FrameLayout.LayoutParams(WRAP, WRAP))
        }
        main.addView(barraScroll, lp(MATCH, WRAP))

        dica = tv("Toque nas músicas na ordem: parte 1, 2, 3…", 12f, SUB).apply {
            maxLines = 2
            ellipsize = null
            setPadding(dp(20), 0, dp(20), dp(8))
            visibility = View.GONE
        }
        main.addView(dica, lp(MATCH, WRAP))

        list = ListView(this).apply {
            divider = null; selector = ColorDrawable(Color.TRANSPARENT); clipToPadding = false; setPadding(0, 0, 0, dp(8))
        }
        empty = tv("", 15f, SUB).apply { gravity = Gravity.CENTER; setPadding(dp(32), dp(64), dp(32), 0); maxLines = 6; ellipsize = null }
        list.emptyView = empty
        val frame = FrameLayout(this)
        frame.addView(list)
        frame.addView(empty)
        main.addView(frame, lp(MATCH, 0, 1f))

        list.setOnItemClickListener { _, _, pos, _ ->
            val a = list.adapter
            when {
                a === groupAdapter -> tocarGrupo(partes.listarGrupos()[pos])
                a === folderAdapter -> abrirPasta(listaPastas[pos])
                else -> {
                    val s = listaMusicas[pos]
                    if (pick) {
                        if (!picked.remove(s.id)) picked.add(s.id)
                        atualizarTudo()
                    } else {
                        tocar(pastaAberta?.musicas ?: songs, s.id, false)
                    }
                }
            }
        }
        list.setOnItemLongClickListener { _, _, pos, _ ->
            if (list.adapter === groupAdapter) {
                val g = partes.listarGrupos()[pos]
                AlertDialog.Builder(this).setTitle("Remover \"${g.nome}\"?")
                    .setPositiveButton("Remover") { _, _ ->
                        partes.removerGrupo(g.id)
                        savePartes()
                        atualizarTudo()
                    }.setNegativeButton("Cancelar", null).show()
            }
            true
        }

        // mini player
        miniImg = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; round(this, 10) }
        miniT1 = tv("", 15f, TXT, true)
        miniT2 = tv("", 12f, SUB)
        miniPlay = ico(Ico.PLAY) { togglePlay() }
        mini = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; background = bg(SURF, 16); visibility = View.GONE
            setPadding(dp(12), dp(10), dp(8), dp(10))
            setOnClickListener { full.visibility = View.VISIBLE }
            addView(miniImg, lp(dp(44), dp(44)))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(8), 0); addView(miniT1); addView(miniT2)
            }, lp(0, WRAP, 1f))
            addView(miniPlay, lp(dp(44), dp(44)))
            addView(ico(Ico.NEXT) { player.seekToNext() }, lp(dp(44), dp(44)))
            addView(ico(Ico.QUEUE) { abrirFila() }, lp(dp(44), dp(44)))
        }
        main.addView(mini, lp(MATCH, WRAP).apply { setMargins(dp(8), 0, dp(8), dp(8)) })

        // tela "Tocando agora"
        full = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(BG); visibility = View.GONE
            isClickable = true; setPadding(dp(24), dp(12), dp(24), dp(24))
        }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(ico(Ico.DOWN) { full.visibility = View.GONE }, lp(dp(44), dp(44)))
        top.addView(tv("Tocando agora", 14f, SUB, true).apply { gravity = Gravity.CENTER }, lp(0, WRAP, 1f))
        top.addView(ico(Ico.QUEUE) { abrirFila() }, lp(dp(44), dp(44)))
        full.addView(top, lp(MATCH, WRAP))

        val dm = resources.displayMetrics
        val side = minOf(dm.widthPixels - dp(48), (dm.heightPixels * 0.42).toInt())
        fullImg = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; round(this, 24) }
        full.addView(fullImg, lp(side, side).apply { topMargin = dp(24); gravity = Gravity.CENTER_HORIZONTAL })

        // arrastar da direita pra esquerda abre a fila: ver RaizFila

        fullT1 = tv("", 22f, TXT, true).apply { maxLines = 2 }
        fullT2 = tv("", 15f, SUB)
        chip = tv("", 12f, ACC, true).apply { background = bg(SURF2, 12); setPadding(dp(12), dp(4), dp(12), dp(4)); visibility = View.GONE }
        full.addView(fullT1, lp(MATCH, WRAP).apply { topMargin = dp(24) })
        full.addView(fullT2, lp(MATCH, WRAP).apply { topMargin = dp(4) })
        full.addView(chip, lp(WRAP, WRAP).apply { topMargin = dp(12) })
        full.addView(View(this), lp(0, 0, 1f))

        tCur = tv("0:00", 12f, SUB); tTot = tv("0:00", 12f, SUB)
        seek = SeekBar(this).apply {
            progressTintList = ColorStateList.valueOf(ACC)
            thumbTintList = ColorStateList.valueOf(ACC)
            progressBackgroundTintList = ColorStateList.valueOf(SURF2)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { if (fromUser) tCur.text = fmt(p.toLong()) }
                override fun onStartTrackingTouch(s: SeekBar?) { seeking = true }
                override fun onStopTrackingTouch(s: SeekBar?) { seeking = false; player.seekTo((s?.progress ?: 0).toLong()) }
            })
        }
        full.addView(seek, lp(MATCH, WRAP))
        val times = LinearLayout(this).apply { setPadding(dp(16), 0, dp(16), 0) }
        times.addView(tCur, lp(0, WRAP, 1f))
        times.addView(tTot, lp(WRAP, WRAP))
        full.addView(times, lp(MATCH, WRAP))

        shufIco = ico(Ico.SHUF, if (shuffleOn) ACC else SUB, 12) { alternarAleatorio() }
        repIco = ico(Ico.REP, SUB, 12) {
            repeatOn = !repeatOn
            player.repeatMode = if (repeatOn) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
            repIco.set(Ico.REP, if (repeatOn) ACC else SUB)
        }
        fullPlay = Ico(this, Ico.PLAY, BG).apply {
            setPadding(dp(20), dp(20), dp(20), dp(20))
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(ACC) }
            setOnClickListener { togglePlay() }
        }
        val ctr = LinearLayout(this).apply { gravity = Gravity.CENTER }
        ctr.addView(shufIco, lp(dp(48), dp(48)))
        ctr.addView(ico(Ico.PREV, TXT, 10) { player.seekToPrevious() }, lp(dp(56), dp(56)))
        ctr.addView(fullPlay, lp(dp(76), dp(76)).apply { setMargins(dp(12), 0, dp(12), 0) })
        ctr.addView(ico(Ico.NEXT, TXT, 10) { player.seekToNext() }, lp(dp(56), dp(56)))
        ctr.addView(repIco, lp(dp(48), dp(48)))
        full.addView(ctr, lp(MATCH, WRAP).apply { topMargin = dp(16) })

        filaTela = buildFilaTela()

        rootF.addView(main, FrameLayout.LayoutParams(MATCH, MATCH))
        rootF.addView(full, FrameLayout.LayoutParams(MATCH, MATCH))
        rootF.addView(filaTela, FrameLayout.LayoutParams(MATCH, MATCH))
        setContentView(rootF)
        setTab(0)
    }

    /** Tela da fila: lista com alça pra arrastar, capa, título, artista e ⋮ por música. */
    private fun buildFilaTela(): LinearLayout {
        filaAdapter = FilaAdapter()

        val helper = ItemTouchHelper(object : ItemTouchHelper.Callback() {
            override fun getMovementFlags(rv: RecyclerView, vh: RecyclerView.ViewHolder): Int =
                makeMovementFlags(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0)

            override fun onMove(rv: RecyclerView, from: RecyclerView.ViewHolder, to: RecyclerView.ViewHolder): Boolean {
                filaAdapter.mover(from.bindingAdapterPosition, to.bindingAdapterPosition)
                return true
            }

            override fun onSwiped(vh: RecyclerView.ViewHolder, direction: Int) {}

            override fun isLongPressDragEnabled(): Boolean = false

            override fun onSelectedChanged(vh: RecyclerView.ViewHolder?, actionState: Int) {
                super.onSelectedChanged(vh, actionState)
                filaAdapter.arrastando = actionState == ItemTouchHelper.ACTION_STATE_DRAG
            }

            override fun clearView(rv: RecyclerView, vh: RecyclerView.ViewHolder) {
                super.clearView(rv, vh)
                finalizarArrasto(vh.bindingAdapterPosition)
            }
        })
        filaAdapter.helper = helper

        val recycler = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = filaAdapter
            clipToPadding = false
            setPadding(0, 0, 0, dp(16))
        }
        helper.attachToRecyclerView(recycler)
        filaLista = recycler

        val tela = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(BG)
            visibility = View.GONE
            isClickable = true
            setPadding(dp(12), dp(12), dp(12), 0)
        }
        val topo = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        topo.addView(ico(Ico.BACK, TXT, 8) { fecharFila() }, lp(dp(44), dp(44)))
        topo.addView(tv("Fila", 20f, TXT, true), lp(0, WRAP, 1f).apply { leftMargin = dp(4) })
        filaContador = tv("", 13f, SUB)
        topo.addView(filaContador, lp(WRAP, WRAP))
        tela.addView(topo, lp(MATCH, WRAP))
        tela.addView(recycler, lp(MATCH, 0, 1f))
        return tela
    }

    private fun newRow(): Row {
        val img = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; round(this, 10) }
        val t1 = tv("", 15f, TXT, true)
        val t2 = tv("", 13f, SUB)
        val badge = tv("", 12f, ACC, true).apply { gravity = Gravity.CENTER; setPadding(dp(10), dp(4), dp(10), dp(4)) }
        val more = Ico(this, Ico.MORE, SUB).apply { setPadding(dp(8), dp(8), dp(8), dp(8)); visibility = View.GONE }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(8), 0); addView(t1); addView(t2)
        }
        val root = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(8), dp(16), dp(8))
            addView(img, lp(dp(52), dp(52))); addView(col, lp(0, WRAP, 1f)); addView(badge, lp(WRAP, WRAP))
            addView(more, lp(dp(40), dp(40)))
        }
        return Row(root, img, t1, t2, badge, more).also { root.tag = it }
    }

    // ---------- tela e barra ----------
    private fun setTab(i: Int) {
        tab = i
        atualizarTudo()
    }

    private fun atualizarTudo() {
        atualizarTopo()
        search.visibility = if (tab == 0 || pick) View.VISIBLE else View.GONE
        atualizarBarra()
        atualizarLista()
    }

    private fun atualizarTopo() {
        val p = pastaAberta
        val dentro = tab == 0 && p != null
        titulo.text = if (dentro && p != null) p.nome else "Partes Player"
        btnVoltar.visibility = if (dentro) View.VISIBLE else View.GONE
        btnPasta.visibility = if (dentro) View.GONE else View.VISIBLE
        btnPasta.text = if (root == null) "Escolher pasta" else "Trocar pasta"
    }

    /**
     * Barra única com tudo que a tela oferece. Na tela inicial e na aba Partes tem as abas;
     * dentro de uma pasta as abas somem e fica só o que dá pra fazer com a pasta.
     */
    private fun atualizarBarra() {
        actions.removeAllViews()
        val p = pastaAberta
        dica.visibility = if (pick) View.VISIBLE else View.GONE

        if (pick) {
            addBotao(pill("✕", SURF2, TXT) { cancelarEscolha() })
            addBotao(pill("Salvar (${picked.size})", ACC, BG) { salvarEscolha() })
            return
        }

        val dentro = tab == 0 && p != null
        if (!dentro) {
            addBotao(aba("Pastas", tab == 0) { setTab(0) })
            addBotao(aba("Partes", tab == 1) { setTab(1) })
        }
        if (tab == 0) {
            if (p != null) {
                addBotao(pill("Tocar aleatório", ACC, BG) { tocar(p.musicas, null, true) })
            } else {
                addBotao(pill("Tocar aleatório", ACC, BG) { tocar(songs, null, true) })
            }
        }
        addBotao(pill("+ Nova parte", SURF2, ACC) { iniciarEscolha() })
    }

    private fun addBotao(v: View) {
        actions.addView(v, LinearLayout.LayoutParams(WRAP, WRAP).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
    }

    private fun aba(txt: String, selecionada: Boolean, click: () -> Unit): TextView =
        tv(txt, 14f, if (selecionada) ACC else SUB, true).apply {
            gravity = Gravity.CENTER
            background = if (selecionada) bg(SURF2, 22) else null
            setPadding(dp(18), dp(10), dp(18), dp(10))
            setOnClickListener { click() }
        }

    private fun pill(txt: String, bgc: Int, fg: Int, click: () -> Unit): TextView =
        tv(txt, 14f, fg, true).apply {
            gravity = Gravity.CENTER
            background = bg(bgc, 22)
            setPadding(dp(18), dp(10), dp(18), dp(10))
            setOnClickListener { click() }
        }

    private fun atualizarLista() {
        val q = search.text.toString().trim().lowercase()
        val p = pastaAberta
        when {
            pick || (tab == 0 && (p != null || q.isNotEmpty())) -> {
                val base: List<Song> = if (p != null) p.musicas else songs
                listaMusicas = if (q.isEmpty()) base.toList() else base.filter { it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) }
                setAdapter(songAdapter)
                songAdapter.notifyDataSetChanged()
            }
            tab == 1 -> {
                setAdapter(groupAdapter)
                groupAdapter.notifyDataSetChanged()
            }
            else -> {
                listaPastas = pastas.toList()
                setAdapter(folderAdapter)
                folderAdapter.notifyDataSetChanged()
            }
        }
        empty.text = textoVazio()
    }

    private fun textoVazio(): String = when {
        semPermissao -> "Sem permissão de áudio.\nAtive nas configurações do app."
        root == null -> "Escolha a pasta onde estão suas músicas.\n\nToque em \"Escolher pasta\" no topo."
        tab == 1 && !pick -> "Nenhuma parte criada ainda.\n\nToque em \"+ Nova parte\" pra criar a primeira."
        songs.isEmpty() -> "Nenhuma música encontrada nessa pasta.\n\nToque em \"Trocar pasta\" pra escolher outra."
        else -> "Nada encontrado."
    }

    private fun setAdapter(a: BaseAdapter) {
        if (list.adapter !== a) list.adapter = a
    }

    private fun abrirPasta(p: Pasta) {
        pastaAberta = p
        search.setText("")
        atualizarTudo()
    }

    private fun voltarNivel() {
        if (pick) { cancelarEscolha(); return }
        pastaAberta = null
        search.setText("")
        atualizarTudo()
    }

    /** Entra no modo de criar parte. Dentro de uma pasta a lista mostra só as músicas dela; fora, todas. */
    private fun iniciarEscolha() {
        pick = true
        picked.clear()
        search.setText("")
        atualizarTudo()
    }

    private fun cancelarEscolha() {
        pick = false
        picked.clear()
        atualizarTudo()
    }

    private fun salvarEscolha() {
        if (picked.size < 2) { toast("Escolha pelo menos 2 músicas"); return }
        val taken = picked.firstOrNull { partes.grupoDaFaixa(it) != null }
        if (taken != null) { toast("\"${byId[taken]?.title}\" já está em outra parte"); return }
        val input = EditText(this).apply {
            setText(byId[picked[0]]?.title ?: "")
            setTextColor(TXT)
            setSingleLine()
            setPadding(dp(24), dp(16), dp(24), dp(16))
        }
        AlertDialog.Builder(this).setTitle("Nome da parte").setView(input)
            .setPositiveButton("Salvar") { _, _ ->
                partes.adicionarGrupo(input.text.toString().ifBlank { "Partes" }, picked.toList())
                savePartes()
                pick = false
                picked.clear()
                toast("Parte salva")
                atualizarTudo()
            }.setNegativeButton("Cancelar", null).show()
    }

    /** Os três pontinhos da pasta: só "Tocar aleatório", dentro da própria pasta. */
    private fun menuDaPasta(ancora: View, p: Pasta) {
        val menu = PopupMenu(this, ancora)
        menu.menu.add(0, 1, 0, "Tocar aleatório")
        menu.setOnMenuItemClickListener {
            tocar(p.musicas, null, true)
            true
        }
        menu.show()
    }

    // ---------- fila ----------
    private fun filaAtual(): List<String> =
        (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }

    /** Abre a fila entrando pelo lado direito, com animação. */
    private fun abrirFila() {
        if (filaTela.visibility != View.VISIBLE) {
            filaTela.animate().cancel()
            filaTela.translationX = raiz.width.toFloat()
            filaTela.visibility = View.VISIBLE
        }
        atualizarFilaTela()
        animarFila(true)
    }

    /** Fecha a fila saindo pelo lado direito, com animação. */
    private fun fecharFila() {
        if (filaTela.visibility != View.VISIBLE) return
        animarFila(false)
    }

    /** Leva a fila até o fim do movimento: totalmente aberta ou totalmente fechada. */
    private fun animarFila(abrir: Boolean) {
        val w = raiz.width.toFloat()
        if (w <= 0f) {
            filaTela.translationX = 0f
            if (!abrir) filaTela.visibility = View.GONE
            return
        }
        val alvo = if (abrir) 0f else w
        val restante = abs(alvo - filaTela.translationX) / w
        filaTela.animate().cancel()
        filaTela.animate()
            .translationX(alvo)
            .setDuration((280 * restante).toLong().coerceAtLeast(120L))
            .setInterpolator(DecelerateInterpolator(1.6f))
            .withEndAction {
                if (!abrir) {
                    filaTela.visibility = View.GONE
                    filaTela.translationX = 0f
                }
            }
            .start()
    }

    private fun atualizarFilaTela() {
        if (!::filaTela.isInitialized || filaTela.visibility != View.VISIBLE) return
        if (filaAdapter.arrastando) return
        val ids = filaAtual()
        filaAdapter.atualizar(ids, player.currentMediaItem?.mediaId)
        val idx = player.currentMediaItemIndex
        filaContador.text = when {
            ids.isEmpty() -> "Fila vazia"
            idx < 0 -> "${ids.size} músicas"
            else -> "${idx + 1} / ${ids.size}"
        }
    }

    private fun tocarNaFila(pos: Int) {
        if (pos < 0 || pos >= player.mediaItemCount) return
        player.seekTo(pos, 0L)
        player.play()
        atualizarFilaTela()
    }

    private fun menuFila(ancora: View, id: String) {
        val menu = PopupMenu(this, ancora)
        menu.menu.add(0, 1, 0, "Tocar depois da música atual")
        menu.setOnMenuItemClickListener {
            tocarDepois(id)
            true
        }
        menu.show()
    }

    /** Tira a música (ou a parte inteira) da posição atual e põe logo depois da que está tocando. */
    private fun tocarDepois(id: String) {
        val atualId = player.currentMediaItem?.mediaId
        if (atualId == null) { toast("Nenhuma música tocando"); return }
        if (id == atualId) { toast("Essa já é a música atual"); return }
        val g = partes.grupoDaFaixa(id)
        val bloco = (if (g != null) g.faixas.filter { byId.containsKey(it) } else listOf(id))
            .filter { it != atualId }
        if (bloco.isEmpty()) return
        val ids = filaAtual().toMutableList()
        ids.removeAll(bloco.toSet())
        val idxAtual = ids.indexOf(atualId)
        ids.addAll(idxAtual + 1, bloco)
        aplicarFila(ids, idxAtual, player.currentPosition)
        toast("Vai tocar depois da atual")
        atualizarFilaTela()
    }

    /** Depois de soltar a música arrastada, aplica a nova ordem no player. */
    private fun finalizarArrasto(pos: Int) {
        filaAdapter.arrastando = false
        val lista = filaAdapter.lista.toList()
        if (pos !in lista.indices) { atualizarFilaTela(); return }
        val nova = reconciliarBloco(lista, lista[pos], pos)
        if (nova != filaAtual()) {
            val atualId = player.currentMediaItem?.mediaId ?: ""
            aplicarFila(nova, nova.indexOf(atualId).coerceAtLeast(0), player.currentPosition)
        }
        atualizarFilaTela()
    }

    /** Se a música arrastada é parte de um grupo, a parte inteira vai junto para a posição onde foi solta. */
    private fun reconciliarBloco(lista: List<String>, arrastado: String, pos: Int): List<String> {
        val g = partes.grupoDaFaixa(arrastado) ?: return lista
        val bloco = g.faixas.filter { it in lista }
        if (bloco.size < 2) return lista
        val blocoSet = bloco.toSet()
        val semBloco = lista.filter { it !in blocoSet }
        val antes = lista.subList(0, pos.coerceIn(0, lista.size)).count { it !in blocoSet }
        return semBloco.subList(0, antes) + bloco + semBloco.subList(antes, semBloco.size)
    }

    // ---------- permissões e músicas ----------
    private fun permissaoDeAudio(): String =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

    /** Pede áudio e notificações juntos, só o que ainda falta. */
    private fun pedirPermissoes() {
        val pedir = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, permissaoDeAudio()) != PackageManager.PERMISSION_GRANTED) {
            pedir.add(permissaoDeAudio())
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pedir.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (pedir.isEmpty()) continuarComAudio()
        else ActivityCompat.requestPermissions(this, pedir.toTypedArray(), 1)
    }

    private fun continuarComAudio() {
        semPermissao = false
        if (root == null) escolherPasta() else carregarMusicas()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        val audioOk = ContextCompat.checkSelfPermission(this, permissaoDeAudio()) == PackageManager.PERMISSION_GRANTED
        if (audioOk) {
            continuarComAudio()
        } else {
            semPermissao = true
            atualizarTudo()
        }
    }

    private fun escolherPasta() {
        pickFolder.launch(null)
    }

    private fun onPastaEscolhida(uri: Uri?) {
        if (uri == null) { atualizarTudo(); return }
        val caminho = caminhoDaPasta(uri)
        if (caminho == null) {
            toast("Escolha uma pasta do celular ou do cartão SD")
            return
        }
        root = caminho
        prefs.edit().putString("root", caminho).apply()
        pastaAberta = null
        pick = false
        picked.clear()
        carregarMusicas()
    }

    /** Converte a pasta escolhida no seletor (ex.: "primary:Music" ou "1234-ABCD:Music") no caminho real. */
    @Suppress("DEPRECATION")
    private fun caminhoDaPasta(uri: Uri): String? {
        val docId = try { DocumentsContract.getTreeDocumentId(uri) } catch (e: Exception) { return null }
        if (!docId.contains(':')) return null
        val volume = docId.substringBefore(':')
        val resto = docId.substringAfter(':')
        val base = if (volume.equals("primary", ignoreCase = true)) {
            Environment.getExternalStorageDirectory().absolutePath
        } else {
            "/storage/$volume"
        }
        return if (resto.isEmpty()) base else "$base/$resto"
    }

    /** Lê só as músicas dentro da pasta escolhida e separa pelas subpastas de primeiro nível. */
    @Suppress("DEPRECATION")
    private fun carregarMusicas() {
        val raiz = root ?: return
        songs.clear()
        byId.clear()
        pastas.clear()
        val prefixo = raiz.trimEnd('/') + "/"

        contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.DATA,
                MediaStore.Audio.Media.ALBUM_ID
            ),
            "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 30000",
            null, null
        )?.use { c ->
            while (c.moveToNext()) {
                val caminho = c.getString(3) ?: continue
                if (!caminho.startsWith(prefixo)) continue
                val rel = caminho.substring(prefixo.length)
                val pasta = if (rel.contains('/')) rel.substringBefore('/') else ""
                val artist = c.getString(2)?.takeIf { it != "<unknown>" } ?: "Artista desconhecido"
                val s = Song(
                    c.getLong(0).toString(),
                    c.getString(1) ?: "Sem título",
                    artist,
                    pasta,
                    rel.substringAfterLast('/'),
                    c.getLong(4)
                )
                songs.add(s)
                byId[s.id] = s
            }
        }

        songs.sortBy { it.title.lowercase() }
        val nomeRaiz = raiz.substringAfterLast('/')
        pastas.addAll(
            songs.groupBy { it.pasta }
                .map { (chave, lista) ->
                    Pasta(
                        if (chave.isEmpty()) nomeRaiz else chave,
                        lista.sortedBy { it.arquivo.lowercase() }.toMutableList()
                    )
                }
                .sortedBy { it.nome.lowercase() }
        )
        pastaAberta = pastaAberta?.let { antiga -> pastas.firstOrNull { it.nome == antiga.nome } }
        restaurarFilaSalva()
        showCurrent(player.currentMediaItem?.mediaId)
        refreshPlayState()
        atualizarTudo()
    }

    /** Ao abrir o app depois de fechar, a fila e a música voltam na posição em que pararam, pausadas. */
    private fun restaurarFilaSalva() {
        if (player.mediaItemCount > 0) return
        val salva = Reproducao.filaSalva(this) ?: return
        val ids = salva.ids.filter { byId.containsKey(it) }
        if (ids.isEmpty()) return
        val indice = ids.indexOf(salva.ids.getOrNull(salva.indice) ?: "").coerceAtLeast(0)
        aplicarFila(ids, indice, salva.pos)
    }

    @Suppress("NewApi")
    private fun loadCover(s: Song, px: Int, iv: ImageView) {
        val key = s.id + "_" + px
        iv.tag = key
        val hit = covers.get(key)
        if (hit != null) { iv.setImageBitmap(hit); return }
        iv.setImageDrawable(ColorDrawable(PALETTE[(s.title.hashCode() and 0x7fffffff) % PALETTE.size]))
        if (Build.VERSION.SDK_INT < 29) return
        io.execute {
            val b = try { contentResolver.loadThumbnail(songUri(s.id), Size(px, px), null) } catch (e: Exception) { null }
            if (b != null) {
                covers.put(key, b)
                iv.post { if (iv.tag == key) iv.setImageBitmap(b) }
            }
        }
    }

    // ---------- reprodução ----------
    /** Troca a fila do player. Se [indice] e [pos] forem dados, retoma dali sem tocar sozinho. */
    private fun aplicarFila(ids: List<String>, indice: Int = 0, pos: Long = 0L) {
        val itens = ids.mapNotNull { itemDe(it) }
        if (itens.isEmpty()) {
            player.clearMediaItems()
            return
        }
        player.setMediaItems(itens, indice.coerceIn(0, itens.size - 1), pos)
        player.prepare()
    }

    /** Coloca a fila e começa a tocar do primeiro item. */
    private fun tocarFila(ids: List<String>) {
        if (ids.isEmpty()) return
        aplicarFila(ids, 0, 0L)
        player.play()
        showCurrent(player.currentMediaItem?.mediaId)
        atualizarFilaTela()
    }

    /**
     * Toca a lista. Ordem normal segue a lista (partes de grupo saem em ordem);
     * aleatório embaralha a lista inteira respeitando os grupos.
     * [inicio] é a música tocada na lista; a fila começa nela.
     */
    private fun tocar(lista: List<Song>, inicio: String?, aleatorio: Boolean) {
        if (lista.isEmpty()) { toast("Nenhuma música aqui"); return }
        val ids = lista.map { it.id }
        contexto = ids
        shuffleOn = aleatorio
        atualizarIconeAleatorio()
        val fila = if (aleatorio) {
            partes.montarFilaAleatoria(ids)
        } else {
            val ordenada = partes.ordenarEmBlocos(ids)
            if (inicio != null) ordenada.dropWhile { it != inicio } else ordenada
        }
        tocarFila(fila)
    }

    /** Toca a parte inteira primeiro, depois segue aleatório dentro da pasta dela. */
    private fun tocarGrupo(g: ParteGroup) {
        val head = g.faixas.filter { byId.containsKey(it) }
        if (head.isEmpty()) { toast("As músicas dessa parte não estão nessa pasta"); return }
        val pastaDoGrupo = byId[head[0]]?.pasta
        val base = songs.filter { it.pasta == pastaDoGrupo }.map { it.id }
        val headSet = head.toSet()
        contexto = base
        shuffleOn = true
        atualizarIconeAleatorio()
        tocarFila(head + partes.montarFilaAleatoria(base.filter { it !in headSet }))
    }

    /** Liga/desliga o aleatório no que ainda falta tocar. A música atual continua sem parar. */
    private fun alternarAleatorio() {
        shuffleOn = !shuffleOn
        atualizarIconeAleatorio()
        val atualId = player.currentMediaItem?.mediaId ?: return
        val ids = filaAtual()
        val idx = ids.indexOf(atualId)
        if (idx < 0) return
        val depois = ids.drop(idx + 1)
        val nova = if (shuffleOn) {
            partes.montarFilaAleatoria(depois)
        } else {
            partes.ordenarEmBlocos(depois.sortedBy { contexto.indexOf(it) })
        }
        aplicarFila(ids.take(idx + 1) + nova, idx, player.currentPosition)
        atualizarFilaTela()
    }

    private fun atualizarIconeAleatorio() {
        shufIco.set(Ico.SHUF, if (shuffleOn) ACC else SUB)
    }

    private fun togglePlay() {
        if (player.isPlaying) player.pause()
        else if (player.mediaItemCount > 0) {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0, 0L)
            player.play()
        }
    }

    private fun refreshPlayState() {
        val t = if (player.isPlaying) Ico.PAUSE else Ico.PLAY
        miniPlay.set(t)
        fullPlay.set(t)
    }

    private fun showCurrent(id: String?) {
        val s = byId[id ?: return] ?: return
        mini.visibility = View.VISIBLE
        miniT1.text = s.title
        miniT2.text = s.artist
        fullT1.text = s.title
        fullT2.text = s.artist
        loadCover(s, 156, miniImg)
        loadCover(s, 600, fullImg)
        val g = partes.grupoDaFaixa(s.id)
        if (g != null) {
            chip.text = "Parte ${g.faixas.indexOf(s.id) + 1} de ${g.faixas.size} · ${g.nome}"
            chip.visibility = View.VISIBLE
        } else {
            chip.visibility = View.GONE
        }
    }

    // ---------- ciclo de vida ----------
    private fun savePartes() {
        prefs.edit().putString("grupos", partes.salvarEm()).apply()
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        when {
            filaTela.visibility == View.VISIBLE -> fecharFila()
            full.visibility == View.VISIBLE -> full.visibility = View.GONE
            pick -> cancelarEscolha()
            pastaAberta != null && tab == 0 -> voltarNivel()
            else -> super.onBackPressed()
        }
    }

    override fun onStop() {
        super.onStop()
        Reproducao.salvar()
        savePartes()
    }

    override fun onDestroy() {
        player.removeListener(listenerPlayer)
        ui.removeCallbacksAndMessages(null)
        io.shutdownNow()
        super.onDestroy()
    }

    // ---------- gesto da fila ----------
    /**
     * Raiz da tela. Na tela "Tocando agora", arrastar da direita pra esquerda puxa a fila,
     * que acompanha o dedo. Com a fila aberta, arrastar da esquerda pra direita fecha.
     * Se soltar rápido ou depois da metade, ela termina o movimento sozinha, com animação.
     */
    private inner class RaizFila(c: Context) : FrameLayout(c) {
        private val slop = ViewConfiguration.get(c).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var puxando = false
        private var abrindo = false
        private var vel: VelocityTracker? = null

        private fun podeAbrir() = full.visibility == View.VISIBLE && filaTela.visibility != View.VISIBLE
        private fun podeFechar() = filaTela.visibility == View.VISIBLE && !filaAdapter.arrastando

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.x
                    downY = ev.y
                    puxando = false
                    vel?.recycle()
                    vel = VelocityTracker.obtain().also { it.addMovement(ev) }
                }
                MotionEvent.ACTION_MOVE -> {
                    vel?.addMovement(ev)
                    if (puxando) return true
                    val dx = ev.x - downX
                    val dy = ev.y - downY
                    if (abs(dx) > slop && abs(dx) > abs(dy) * 1.5f) {
                        if (dx < 0f && podeAbrir()) { comecar(true, ev); return true }
                        if (dx > 0f && podeFechar()) { comecar(false, ev); return true }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    vel?.recycle()
                    vel = null
                }
            }
            return false
        }

        private fun comecar(abrir: Boolean, ev: MotionEvent) {
            puxando = true
            abrindo = abrir
            filaTela.animate().cancel()
            if (abrir) {
                filaTela.translationX = width.toFloat()
                filaTela.visibility = View.VISIBLE
                atualizarFilaTela()
            }
            parent?.requestDisallowInterceptTouchEvent(true)
            acompanhar(ev)
        }

        private fun acompanhar(ev: MotionEvent) {
            val w = width.toFloat()
            val dx = ev.x - downX
            filaTela.translationX = (if (abrindo) w + dx else dx).coerceIn(0f, w)
        }

        override fun onTouchEvent(ev: MotionEvent): Boolean {
            if (!puxando) return super.onTouchEvent(ev)
            vel?.addMovement(ev)
            when (ev.actionMasked) {
                MotionEvent.ACTION_MOVE -> acompanhar(ev)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    vel?.computeCurrentVelocity(1000)
                    val vx = vel?.xVelocity ?: 0f
                    vel?.recycle()
                    vel = null
                    puxando = false
                    val limiar = dp(320).toFloat()
                    val abrir = when {
                        ev.actionMasked == MotionEvent.ACTION_CANCEL -> filaTela.translationX < width / 2f
                        vx < -limiar -> true
                        vx > limiar -> false
                        else -> filaTela.translationX < width / 2f
                    }
                    animarFila(abrir)
                }
            }
            return true
        }
    }

    // ---------- adaptador da fila ----------
    private inner class FilaAdapter : RecyclerView.Adapter<FilaVH>() {
        val lista = mutableListOf<String>()
        var atual: String? = null
        var arrastando = false
        var helper: ItemTouchHelper? = null

        fun atualizar(ids: List<String>, tocando: String?) {
            lista.clear()
            lista.addAll(ids)
            atual = tocando
            notifyDataSetChanged()
        }

        fun mover(de: Int, para: Int) {
            if (de == para || de !in lista.indices || para !in lista.indices) return
            val item = lista.removeAt(de)
            lista.add(para, item)
            notifyItemMoved(de, para)
        }

        override fun getItemCount(): Int = lista.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FilaVH {
            val ctx = parent.context
            val alca = Ico(ctx, Ico.HANDLE, SUB).apply { setPadding(dp(10), dp(10), dp(10), dp(10)) }
            val img = ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER_CROP; round(this, 10) }
            val t1 = tv("", 15f, TXT, true)
            val t2 = tv("", 13f, SUB)
            val more = Ico(ctx, Ico.MORE, SUB).apply { setPadding(dp(8), dp(8), dp(8), dp(8)) }
            val col = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, dp(8), 0)
                addView(t1)
                addView(t2)
            }
            val root = LinearLayout(ctx).apply {
                layoutParams = RecyclerView.LayoutParams(MATCH, WRAP)
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(4), dp(8), dp(8), dp(8))
                addView(alca, lp(dp(40), dp(40)))
                addView(img, lp(dp(52), dp(52)))
                addView(col, lp(0, WRAP, 1f))
                addView(more, lp(dp(40), dp(40)))
            }
            return FilaVH(root, alca, img, t1, t2, more)
        }

        override fun onBindViewHolder(h: FilaVH, pos: Int) {
            val id = lista[pos]
            val s = byId[id]
            h.t1.text = s?.title ?: "?"
            val g = partes.grupoDaFaixa(id)
            val parte = if (g != null) "  ·  P${g.faixas.indexOf(id) + 1}/${g.faixas.size}" else ""
            h.t2.text = (s?.artist ?: "") + parte
            val tocando = id == atual
            h.t1.setTextColor(if (tocando) ACC else TXT)
            h.root.setBackgroundColor(if (tocando) SURF else Color.TRANSPARENT)
            if (s != null) loadCover(s, 156, h.img)
            h.alca.setOnTouchListener { _, e ->
                if (e.actionMasked == MotionEvent.ACTION_DOWN) helper?.startDrag(h)
                false
            }
            h.more.setOnClickListener { menuFila(it, id) }
            h.root.setOnClickListener { tocarNaFila(h.bindingAdapterPosition) }
        }
    }
}
