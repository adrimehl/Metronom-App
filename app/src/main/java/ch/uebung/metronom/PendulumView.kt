package ch.uebung.metronom

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View

/** A classic pyramid metronome with a swinging arm and a sliding weight. */
class PendulumView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    var angle = 0f
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    /** 0 = slow (weight high), 1 = fast (weight low) — like a real metronome. */
    var weightPos = 0.3f
        set(value) {
            field = value
            invalidate()
        }

    private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#111114") }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#3A3A42"); style = Paint.Style.STROKE; strokeWidth = 2f
    }
    private val arm = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#DDDDDD"); strokeWidth = 4f; strokeCap = Paint.Cap.ROUND
    }
    private val weight = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E5352B") }
    private val pivot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#DDDDDD") }
    private val shape = Path().apply {
        moveTo(70f, 196f); lineTo(120f, 20f); lineTo(180f, 20f); lineTo(230f, 196f); close()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val s = minOf(width / 300f, height / 200f)
        canvas.save()
        canvas.translate((width - 300 * s) / 2f, (height - 200 * s) / 2f)
        canvas.scale(s, s)
        canvas.drawPath(shape, body)
        canvas.drawPath(shape, edge)
        canvas.save()
        canvas.rotate(-angle, 150f, 186f)
        canvas.drawLine(150f, 186f, 150f, 26f, arm)
        val y = 40f + weightPos * 110f
        canvas.drawRoundRect(136f, y, 164f, y + 22f, 4f, 4f, weight)
        canvas.restore()
        canvas.drawCircle(150f, 186f, 7f, pivot)
        canvas.restore()
    }
}
