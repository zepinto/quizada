package com.zepinto.quizada

import android.media.AudioAttributes
import android.media.MediaPlayer
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** What the song of a music question is doing on this phone. */
enum class SongState { NONE, LOADING, PLAYING, FAILED }

/**
 * Where the 30 second previews come from: Deezer's public API. The host asks for the address of the preview when
 * the question comes up and sends it to the other phones; it only works for some minutes, so it is never stored.
 */
object Deezer {
    /** What Deezer has about a track: the preview of the song and a photo of who performs it. */
    class Track(val preview: String?, val photo: String?)

    fun track(id: Long): Track? = runCatching {
        val c = URL("https://api.deezer.com/track/$id").openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 4000
            c.readTimeout = 4000
            if (c.responseCode != 200) return@runCatching null
            val o = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val photo = o.optJSONObject("artist")?.optString("picture_big")
            Track(
                o.optString("preview").takeIf { it.startsWith("http") },
                // an artist without a photo gets Deezer's grey placeholder, which says nothing
                photo?.takeIf { it.startsWith("http") && !it.contains("/artist//") },
            )
        } finally {
            c.disconnect()
        }
    }.getOrNull()

    /** The picture at [address], small enough to keep in memory. */
    fun picture(address: String): android.graphics.Bitmap? = runCatching {
        val c = URL(address).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 5000
            c.readTimeout = 5000
            if (c.responseCode != 200) null else c.inputStream.use { android.graphics.BitmapFactory.decodeStream(it) }
        } finally {
            c.disconnect()
        }
    }.getOrNull()
}

/** Streams one preview at a time. All calls and all [onState] callbacks are on the main thread. */
class SongPlayer(private val onState: (SongState) -> Unit) {
    private var player: MediaPlayer? = null
    private var url: String? = null

    fun play(address: String) {
        if (address == url && player != null) return
        stop()
        url = address
        onState(SongState.LOADING)
        runCatching {
            player = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                setOnPreparedListener { if (player === it) { it.start(); onState(SongState.PLAYING) } }
                setOnErrorListener { mp, _, _ -> if (player === mp) { release(); onState(SongState.FAILED) }; true }
                setDataSource(address)
                prepareAsync()
            }
        }.onFailure {
            release()
            onState(SongState.FAILED)
        }
    }

    fun pause() {
        runCatching { player?.takeIf { it.isPlaying }?.pause() }
    }

    fun resume() {
        runCatching { player?.start() }
    }

    fun stop() {
        if (player != null || url != null) {
            release()
            onState(SongState.NONE)
        }
    }

    private fun release() {
        player?.let { runCatching { it.release() } }
        player = null
        url = null
    }
}
