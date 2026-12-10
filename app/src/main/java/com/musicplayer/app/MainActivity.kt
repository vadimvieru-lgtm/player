package com.musicplayer.app

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken

class MainActivity : ComponentActivity() {
    private data class Item(val title: String, val artist: String, val url: String)

    private val radios = listOf(
        Item("Radio Paradise — Main Mix", "Radio", "https://stream.radioparadise.com/aac-320"),
        Item("Radio Paradise — Mellow Mix", "Radio", "https://stream.radioparadise.com/mellow-320"),
        Item("SomaFM — Groove Salad", "Radio", "https://ice1.somafm.com/groovesalad-256-mp3"),
        Item("SomaFM — DEF CON Radio", "Radio", "https://ice1.somafm.com/defcon-256-mp3"),
        Item("SomaFM — Vaporwaves", "Radio", "https://ice1.somafm.com/vaporwaves-128-mp3"),
        Item("SomaFM — Space Station Soma", "Radio", "https://ice1.somafm.com/spacestation-128-mp3"),
        Item("Nightride FM — Synthwave", "Radio", "https://stream.nightride.fm/nightride.mp3"),
        Item("Nightride FM — Chillsynth", "Radio", "https://stream.nightride.fm/chillsynth.mp3"),
        Item("Radio Record — Phonk", "Radio", "https://radiorecord.hostingradio.ru/phonk96.aacp"),
        Item("Radio Record — Chill-Out", "Radio", "https://radiorecord.hostingradio.ru/chil96.aacp"),
        Item("Radio Record — Synthwave", "Radio", "https://radiorecord.hostingradio.ru/synth96.aacp"),
        Item("Jazz24", "Radio", "https://live.amperwave.net/direct/ppm-jazz24aac-ibc1"),
    )

    private var current: List<Item> = radios
    private var controller: MediaController? = null
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var list: ListView
    private lateinit var eye: EyeView
    private lateinit var nowPlaying: TextView
    private lateinit var seek: SeekBar
    private lateinit var playBtn: Button
    private var dragging = false

    private val pickFiles = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@registerForActivityResult
        uris.forEach {
            try { contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
        }
        val old = savedUris()
        val all = (old + uris.map { it.toString() }).distinct()
        getSharedPreferences("lib", MODE_PRIVATE).edit().putString("uris", all.joinToString("\n")).apply()
        showLocal()
    }
    private val pickFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree == null) return@registerForActivityResult
        try { contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
        Toast.makeText(this, "Se scanează folderul...", Toast.LENGTH_SHORT).show()
        Thread {
            val found = ArrayList<Pair<String, String>>()
            scan(tree, DocumentsContract.getTreeDocumentId(tree), found)
            found.sortBy { it.first.lowercase() }
            val all = (savedUris() + found.map { it.second }).distinct()
            getSharedPreferences("lib", MODE_PRIVATE).edit().putString("uris", all.joinToString("\n")).apply()
            runOnUiThread {
                Toast.makeText(this, "${found.size} piese adăugate", Toast.LENGTH_SHORT).show()
                showLocal()
            }
        }.start()
    }

    private fun scan(tree: Uri, docId: String, out: MutableList<Pair<String, String>>) {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
        val cols = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE)
        try {
            contentResolver.query(children, cols, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0); val name = c.getString(1) ?: ""; val mime = c.getString(2) ?: ""
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) scan(tree, id, out)
                    else if (mime.startsWith("audio/") || mime.startsWith("video/") ||
                        name.substringAfterLast('.', "").lowercase() in setOf("mp3", "mp4", "m4a", "aac", "ogg", "opus", "flac", "wav"))
                        out.add(name to DocumentsContract.buildDocumentUriUsingTree(tree, id).toString())
                }
            }
        } catch (_: Exception) {}
    }

    private val askNotif = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    private fun savedUris() = getSharedPreferences("lib", MODE_PRIVATE)
        .getString("uris", "")!!.split("\n").filter { it.isNotBlank() }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun nameOf(uri: Uri): String = if (uri.scheme?.startsWith("http") == true)
        Uri.decode(uri.lastPathSegment ?: "Link").substringBeforeLast('.') else try {
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (c.moveToFirst() && i >= 0) c.getString(i).substringBeforeLast('.') else null
        } ?: "Track"
    } catch (_: Exception) { "Track" }

    private fun askLink() {
        val input = EditText(this).apply { hint = "https://.../melodie.mp3"; setSingleLine() }
        android.app.AlertDialog.Builder(this)
            .setTitle("Link mp3 / mp4")
            .setView(input)
            .setPositiveButton("Adaugă") { _, _ ->
                val u = input.text.toString().trim()
                if (u.startsWith("http")) {
                    val all = (savedUris() + u).distinct()
                    getSharedPreferences("lib", MODE_PRIVATE).edit().putString("uris", all.joinToString("\n")).apply()
                    showLocal()
                } else Toast.makeText(this, "Link invalid", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Anulează", null).show()
    }

    private fun showRadio() { current = radios; render() }
    private fun showLocal() {
        current = savedUris().map {
            val n = nameOf(Uri.parse(it))
            if (" - " in n) Item(n.substringAfter(" - "), n.substringBefore(" - "), it) else Item(n, "Local", it)
        }
        render()
    }
    private fun render() {
        list.adapter = object : BaseAdapter() {
            override fun getCount() = current.size
            override fun getItem(p: Int) = current[p]
            override fun getItemId(p: Int) = p.toLong()
            override fun getView(p: Int, v: View?, parent: android.view.ViewGroup): View {
                val view = v ?: layoutInflaterCompat().inflate(android.R.layout.simple_list_item_2, parent, false)
                view.findViewById<TextView>(android.R.id.text1).text = current[p].title
                view.findViewById<TextView>(android.R.id.text2).text = current[p].artist
                return view
            }
        }
    }
    private fun layoutInflaterCompat() = android.view.LayoutInflater.from(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(40), dp(16), dp(16))
            setBackgroundColor(0xFF1B1B2F.toInt())
        }
        val tabs = LinearLayout(this)
        val bRadio = Button(this).apply { text = "Radio"; setOnClickListener { showRadio() } }
        val bLocal = Button(this).apply { text = "Fișiere"; setOnClickListener { showLocal() } }
        val bAdd = Button(this).apply { text = "+ Fișier"; setOnClickListener { pickFiles.launch(arrayOf("audio/*")) } }
        val bLink = Button(this).apply { text = "+ Link"; setOnClickListener { askLink() } }
        val bFolder = Button(this).apply { text = "+ Folder"; setOnClickListener { pickFolder.launch(null) } }
        listOf(bRadio, bLocal, bAdd, bFolder, bLink).forEach {
            it.textSize = 11f; it.minWidth = 0; it.minimumWidth = 0; it.setPadding(0, 0, 0, 0)
            tabs.addView(it, LinearLayout.LayoutParams(0, -2, 1f))
        }
        root.addView(tabs)
        eye = EyeView(this)
        root.addView(eye, LinearLayout.LayoutParams(-1, dp(190)).apply { topMargin = dp(8); bottomMargin = dp(8) })

        list = ListView(this)
        list.setOnItemClickListener { _, _, pos, _ -> play(pos) }
        root.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))

        nowPlaying = TextView(this).apply {
            text = "Nimic nu rulează"; textSize = 16f; setTextColor(0xFF00E5A0.toInt()); gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(8))
        }
        root.addView(nowPlaying)

        seek = SeekBar(this).apply {
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {}
                override fun onStartTrackingTouch(s: SeekBar?) { dragging = true }
                override fun onStopTrackingTouch(s: SeekBar?) { controller?.seekTo(progress.toLong()); dragging = false }
            })
        }
        root.addView(seek)

        val ctl = LinearLayout(this).apply { gravity = Gravity.CENTER }
        val prev = Button(this).apply { text = "⏮"; setOnClickListener { controller?.seekToPrevious() } }
        playBtn = Button(this).apply { text = "▶"; setOnClickListener {
            controller?.let { if (it.isPlaying) it.pause() else it.play() } } }
        val next = Button(this).apply { text = "⏭"; setOnClickListener { controller?.seekToNext() } }
        listOf(prev, playBtn, next).forEach { ctl.addView(it, LinearLayout.LayoutParams(0, -2, 1f)) }
        root.addView(ctl)
        setContentView(root)

        showRadio()

        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        future.addListener({
            controller = future.get().also { c ->
                c.addListener(object : Player.Listener {
                    override fun onEvents(player: Player, events: Player.Events) { refresh() }
                })
                refresh()
            }
        }, ContextCompat.getMainExecutor(this))
        tick()
    }

    private fun play(pos: Int) {
        val c = controller ?: return
        val items = current.map {
            MediaItem.Builder().setUri(it.url)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(it.title).setArtist(it.artist).build())
                .build()
        }
        c.setMediaItems(items, pos, 0L)
        c.prepare()
        c.play()
    }

    private fun refresh() {
        val c = controller ?: return
        playBtn.text = if (c.isPlaying) "⏸" else "▶"
        eye.playing = c.isPlaying
        val md = c.mediaMetadata
        if (c.mediaItemCount > 0) nowPlaying.text = "${md.title ?: ""} — ${md.artist ?: ""}"
    }

    private fun tick() {
        val c = controller
        if (c != null && !dragging) {
            val d = c.duration
            if (d > 0) { seek.isEnabled = true; seek.max = d.toInt(); seek.progress = c.currentPosition.toInt() }
            else { seek.isEnabled = false; seek.max = 1; seek.progress = 0 }
        }
        handler.postDelayed({ tick() }, 500)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        controller?.release()
        super.onDestroy()
    }
}
