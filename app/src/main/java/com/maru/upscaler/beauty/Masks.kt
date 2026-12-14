package com.maru.upscaler.beauty

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** หน้ากากนุ่ม (0..1) ครอบเฉพาะกรอบสี่เหลี่ยมในภาพ ตำแหน่งเริ่มที่ (x0, y0) */
internal class ShapeMask(val x0: Int, val y0: Int, val rw: Int, val rh: Int, val a: FloatArray) {
    fun at(x: Int, y: Int): Float {
        val ix = x - x0
        val iy = y - y0
        return if (ix < 0 || iy < 0 || ix >= rw || iy >= rh) 0f else a[iy * rw + ix]
    }
}

internal object Masks {

    /**
     * วาดรูปทรงลงบนผืนผ้าใบดำขนาดเท่ากรอบ แล้วอ่านกลับเป็นหน้ากากนุ่ม
     * ในฟังก์ชัน draw พิกัดคือพิกเซลของภาพเต็ม; lighten = true คือรูปที่ซ้อนกันเอาค่าสว่างสุด (รวมกันไม่ทับกัน)
     */
    fun build(
        w: Int, h: Int,
        left: Float, top: Float, right: Float, bottom: Float,
        feather: Int,
        lighten: Boolean,
        soften: Boolean = true,
        draw: (Canvas, Paint) -> Unit
    ): ShapeMask? {
        val x0 = max(0, floor(left).toInt())
        val y0 = max(0, floor(top).toInt())
        val x1 = min(w - 1, ceil(right).toInt())
        val y1 = min(h - 1, ceil(bottom).toInt())
        val rw = x1 - x0 + 1
        val rh = y1 - y0 + 1
        if (rw < 2 || rh < 2) return null

        val bmp = Bitmap.createBitmap(rw, rh, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.BLACK)
        canvas.translate(-x0.toFloat(), -y0.toFloat())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        if (lighten) paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.LIGHTEN)
        draw(canvas, paint)

        val px = IntArray(rw * rh)
        bmp.getPixels(px, 0, rw, 0, 0, rw, rh)
        bmp.recycle()
        var a = FloatArray(rw * rh)
        for (i in a.indices) a[i] = (px[i] and 0xFF) / 255f
        if (feather > 0) a = BoxFilter.mean(BoxFilter.mean(a, rw, rh, feather), rw, rh, feather)
        // soften: ทำขอบวงรีเป็นเส้นโค้งนุ่ม (smoothstep) ไม่ให้แรเงาเป็นแท่งแหลมตรงกลาง
        if (soften) for (i in a.indices) a[i] = a[i] * a[i] * (3f - 2f * a[i])
        return ShapeMask(x0, y0, rw, rh, a)
    }

    /** วาดวงรีนุ่ม (ขาวตรงกลาง ค่อยๆ จางเป็นดำที่ขอบ) หมุน deg องศา */
    fun softEllipse(c: Canvas, paint: Paint, cx: Float, cy: Float, rx: Float, ry: Float, deg: Float) {
        c.save()
        c.translate(cx, cy)
        c.rotate(deg)
        c.scale(rx, ry)
        paint.shader = RadialGradient(0f, 0f, 1f, Color.WHITE, Color.BLACK, Shader.TileMode.CLAMP)
        c.drawCircle(0f, 0f, 1f, paint)
        paint.shader = null
        c.restore()
    }
}
