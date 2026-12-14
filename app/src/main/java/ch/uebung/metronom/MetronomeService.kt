package ch.uebung.metronom

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Binder
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Plays the metronome click as a foreground service, so it keeps running
 * with the screen locked. The click is written sample-accurately into an
 * AudioTrack stream: click samples, then silence up to the next beat.
 */
class MetronomeService : Service() {

    data class BeatState(val beatInBar: Int, val totalBeats: Long, val phase: Float)

    inner class LocalBinder : Binder() {
        val service: MetronomeService get() = this@MetronomeService
    }

    companion object {
        const val ACTION_START = "ch.uebung.metronom.START"
        const val ACTION_STOP = "ch.uebung.metronom.STOP"
        private const val CHANNEL_ID = "metronom"
        private const val NOTIF_ID = 1
        private const val SAMPLE_RATE = 48000
    }

    private val binder = LocalBinder()

    @Volatile
    var bpm: Int = 90
        set(value) {
            field = value
            if (isRunning) updateNotification()
        }

    @Volatile
    var beatsPerBar: Int = 4

    @Volatile
    var isRunning: Boolean = false
        private set

    private var volume = 0.8f
    var onStateChanged: (() -> Unit)? = null

    @Volatile
    private var track: AudioTrack? = null
    private var thread: Thread? = null

    // Each mark: [frame where the beat starts, beat in bar, running beat count]
    private val beatMarks = ConcurrentLinkedQueue<LongArray>()
    private var currentBeat = -1
    private var currentTotal = 0L
    private var currentFrame = 0L

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                goForeground()
                startPlayback()
            }
            ACTION_STOP -> stopAll()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopPlayback()
        super.onDestroy()
    }

    fun setVolume(v: Float) {
        volume = v.coerceIn(0f, 1f)
        track?.setVolume(volume * volume)
    }

    fun stopAll() {
        stopPlayback()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
        onStateChanged?.invoke()
    }

    /** Called by the UI each frame: which beat is sounding now, and how far into it. */
    fun poll(): BeatState {
        val t = track ?: return BeatState(-1, 0, 0f)
        val played = try {
            t.playbackHeadPosition.toLong() and 0xffffffffL
        } catch (e: IllegalStateException) {
            return BeatState(-1, 0, 0f)
        }
        while (true) {
            val m = beatMarks.peek() ?: break
            if (m[0] <= played) {
                beatMarks.poll()
                currentFrame = m[0]
                currentBeat = m[1].toInt()
                currentTotal = m[2]
            } else break
        }
        val framesPerBeat = SAMPLE_RATE * 60.0 / bpm
        val phase = ((played - currentFrame) / framesPerBeat).toFloat().coerceIn(0f, 1f)
        return BeatState(currentBeat, currentTotal, phase)
    }

    private fun startPlayback() {
        if (isRunning) return
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT
        )
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        t.setVolume(volume * volume)
        beatMarks.clear()
        currentBeat = -1
        currentTotal = 0
        currentFrame = 0
        track = t
        isRunning = true
        t.play()
        thread = Thread({ audioLoop(t) }, "metronom-audio").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
        onStateChanged?.invoke()
    }

    private fun stopPlayback() {
        if (!isRunning && track == null) return
        isRunning = false
        val t = track
        track = null
        try {
            t?.pause()
            t?.flush()
        } catch (_: IllegalStateException) {
        }
        thread?.join(500)
        thread = null
        try {
            t?.stop()
        } catch (_: IllegalStateException) {
        }
        t?.release()
        beatMarks.clear()
    }

    private fun audioLoop(t: AudioTrack) {
        val accent = makeClick(accent = true)
        val normal = makeClick(accent = false)
        val silence = FloatArray(256)
        var written = 0L
        var beat = 0
        var total = 0L

        while (isRunning) {
            val bars = beatsPerBar
            if (beat >= bars) beat = 0
            val click = if (beat == 0 && bars > 1) accent else normal
            beatMarks.add(longArrayOf(written, beat.toLong(), total))

            var pos = 0
            var framesPerBeat = (SAMPLE_RATE * 60.0 / bpm).toInt()
            val n = minOf(click.size, framesPerBeat)
            if (t.write(click, 0, n, AudioTrack.WRITE_BLOCKING) < 0) break
            pos += n
            written += n

            while (isRunning) {
                framesPerBeat = (SAMPLE_RATE * 60.0 / bpm).toInt()
                val rest = framesPerBeat - pos
                if (rest <= 0) break
                val c = minOf(rest, silence.size)
                if (t.write(silence, 0, c, AudioTrack.WRITE_BLOCKING) < 0) return
                pos += c
                written += c
            }
            beat = (beat + 1) % maxOf(1, beatsPerBar)
            total++
        }
    }

    /** Short wooden click: a decaying tone plus a burst of noise. */
    private fun makeClick(accent: Boolean): FloatArray {
        val len = (SAMPLE_RATE * 0.035).toInt()
        val freq = if (accent) 1800.0 else 1200.0
        val amp = if (accent) 1.0 else 0.7
        val rnd = Random(7)
        return FloatArray(len) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val tone = 0.6 * sin(2 * PI * freq * t) * exp(-t * 180)
            val noise = 0.4 * (rnd.nextDouble() * 2 - 1) * exp(-t * 450)
            (amp * (tone + noise)).coerceIn(-1.0, 1.0).toFloat()
        }
    }

    private fun goForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Metronom", NotificationManager.IMPORTANCE_LOW)
        )
        ServiceCompat.startForeground(
            this, NOTIF_ID, buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        )
    }

    private fun updateNotification() {
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification())
    }

    private fun buildNotification() =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_note)
            .setContentTitle("Metronom läuft")
            .setContentText("$bpm BPM")
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    this, 0,
                    Intent(this, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_IMMUTABLE
                )
            )
            .addAction(
                0, "Stopp",
                PendingIntent.getService(
                    this, 1,
                    Intent(this, MetronomeService::class.java).setAction(ACTION_STOP),
                    PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()
}
