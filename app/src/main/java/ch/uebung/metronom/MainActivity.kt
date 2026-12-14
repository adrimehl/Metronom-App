package ch.uebung.metronom

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.SystemClock
import android.view.Choreographer
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private val tempos = listOf(
        "Largo" to 50, "Adagio" to 70, "Andante" to 90,
        "Moderato" to 110, "Allegro" to 132, "Presto" to 176
    )
    private val meters = listOf(
        1 to "Kein Akzent", 2 to "2/4", 3 to "3/4", 4 to "4/4", 6 to "6/8"
    )

    private val accent by lazy { ContextCompat.getColor(this, R.color.accent) }
    private val panel by lazy { ContextCompat.getColor(this, R.color.panel) }
    private val ink by lazy { ContextCompat.getColor(this, R.color.ink) }
    private val bg by lazy { ContextCompat.getColor(this, R.color.bg) }
    private val dotOff by lazy { ContextCompat.getColor(this, R.color.dot_off) }

    private lateinit var prefs: SharedPreferences
    private var bpm = 90
    private var beats = 4
    private var volume = 80

    private var service: MetronomeService? = null

    private lateinit var bpmText: TextView
    private lateinit var tempoName: TextView
    private lateinit var pendulum: PendulumView
    private lateinit var dotsRow: LinearLayout
    private lateinit var seekBpm: SeekBar
    private lateinit var seekVol: SeekBar
    private lateinit var btnPlay: MaterialButton
    private lateinit var btnTap: MaterialButton
    private lateinit var meterRow: LinearLayout
    private lateinit var presetRow: LinearLayout

    private val taps = ArrayList<Long>()
    private var litDot = -2
    private var frameActive = false

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!frameActive) return
            tick()
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val s = (binder as MetronomeService.LocalBinder).service
            service = s
            s.bpm = bpm
            s.beatsPerBar = beats
            s.setVolume(volume / 100f)
            s.onStateChanged = { runOnUiThread { updatePlayButton() } }
            updatePlayButton()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = getSharedPreferences("metronom", Context.MODE_PRIVATE)
        bpm = prefs.getInt("bpm", 90)
        beats = prefs.getInt("beats", 4)
        volume = prefs.getInt("volume", 80)

        bpmText = findViewById(R.id.bpmText)
        tempoName = findViewById(R.id.tempoName)
        pendulum = findViewById(R.id.pendulum)
        dotsRow = findViewById(R.id.dotsRow)
        seekBpm = findViewById(R.id.seekBpm)
        seekVol = findViewById(R.id.seekVol)
        btnPlay = findViewById(R.id.btnPlay)
        btnTap = findViewById(R.id.btnTap)
        meterRow = findViewById(R.id.meterRow)
        presetRow = findViewById(R.id.presetRow)

        btnPlay.setOnClickListener {
            val s = service
            if (s?.isRunning == true) s.stopAll() else startMetronome()
        }

        mapOf(R.id.btnM5 to -5, R.id.btnM1 to -1, R.id.btnP1 to 1, R.id.btnP5 to 5)
            .forEach { (id, d) -> findViewById<View>(id).setOnClickListener { setBpm(bpm + d) } }

        seekBpm.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                if (fromUser) setBpm(p)
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        seekVol.progress = volume
        seekVol.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                volume = p
                service?.setVolume(p / 100f)
                save()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        btnTap.setOnClickListener { tap() }

        meters.forEach { (b, label) ->
            meterRow.addView(chip(label) {
                beats = b
                service?.beatsPerBar = b
                save()
                render()
            }.apply { tag = b })
        }
        tempos.forEach { (name, v) ->
            presetRow.addView(chip("$name $v") { setBpm(v) }.apply { tag = v })
        }

        render()
    }

    override fun onStart() {
        super.onStart()
        bindService(Intent(this, MetronomeService::class.java), connection, Context.BIND_AUTO_CREATE)
        frameActive = true
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    override fun onStop() {
        frameActive = false
        service?.onStateChanged = null
        unbindService(connection)
        service = null
        super.onStop()
    }

    private fun startMetronome() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        ContextCompat.startForegroundService(
            this,
            Intent(this, MetronomeService::class.java).setAction(MetronomeService.ACTION_START)
        )
    }

    private fun setBpm(value: Int) {
        bpm = value.coerceIn(30, 240)
        service?.bpm = bpm
        save()
        render()
    }

    private fun tap() {
        val now = SystemClock.elapsedRealtime()
        taps.removeAll { now - it > 2500 }
        taps.add(now)
        if (taps.size > 1) {
            val interval = (taps.last() - taps.first()).toDouble() / (taps.size - 1)
            setBpm((60000.0 / interval).roundToInt())
            btnTap.text = "Tap-Tempo: $bpm BPM"
        } else {
            btnTap.text = "Weiter tippen …"
        }
    }

    private fun save() {
        prefs.edit().putInt("bpm", bpm).putInt("beats", beats).putInt("volume", volume).apply()
    }

    private fun nameFor(b: Int): String {
        var n = tempos[0].first
        for ((name, v) in tempos) if (b >= v - 8) n = name
        return n
    }

    private fun render() {
        bpmText.text = bpm.toString()
        tempoName.text = nameFor(bpm)
        if (seekBpm.progress != bpm) seekBpm.progress = bpm
        pendulum.weightPos = (bpm - 30) / 210f

        for (i in 0 until meterRow.childCount) {
            val c = meterRow.getChildAt(i) as MaterialButton
            styleChip(c, c.tag == beats)
        }
        for (i in 0 until presetRow.childCount) {
            val c = presetRow.getChildAt(i) as MaterialButton
            styleChip(c, c.tag == bpm)
        }

        if (dotsRow.childCount != beats) {
            dotsRow.removeAllViews()
            repeat(beats) {
                dotsRow.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply {
                        marginStart = dp(5); marginEnd = dp(5)
                    }
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(dotOff)
                    }
                })
            }
            litDot = -2
        }
    }

    private fun tick() {
        val s = service
        if (s == null || !s.isRunning) {
            pendulum.angle = 0f
            lightDot(-1)
            return
        }
        val st = s.poll()
        lightDot(st.beatInBar)
        if (st.beatInBar < 0) {
            pendulum.angle = 0f
        } else {
            val dir = if (st.totalBeats % 2 == 0L) 1f else -1f
            pendulum.angle = (dir * 28.0 * cos(PI * st.phase)).toFloat()
        }
    }

    private fun lightDot(index: Int) {
        if (index == litDot) return
        litDot = index
        for (i in 0 until dotsRow.childCount) {
            val color = when {
                i != index -> dotOff
                i == 0 && beats > 1 -> accent
                else -> ink
            }
            (dotsRow.getChildAt(i).background as GradientDrawable).setColor(color)
        }
    }

    private fun updatePlayButton() {
        val running = service?.isRunning == true
        btnPlay.text = if (running) "Stopp" else "Start"
        btnPlay.backgroundTintList = ColorStateList.valueOf(if (running) ink else accent)
        btnPlay.setTextColor(if (running) bg else ink)
        if (running) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun chip(label: String, onClick: () -> Unit) = MaterialButton(this).apply {
        text = label
        isAllCaps = false
        insetTop = 0
        insetBottom = 0
        cornerRadius = dp(14)
        textSize = 15f
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)
        ).apply { marginEnd = dp(8) }
        setOnClickListener { onClick() }
    }

    private fun styleChip(b: MaterialButton, selected: Boolean) {
        b.backgroundTintList = ColorStateList.valueOf(if (selected) ink else panel)
        b.setTextColor(if (selected) bg else ink)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).roundToInt()
}
