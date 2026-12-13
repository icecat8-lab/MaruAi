package com.maru.upscaler.beauty

import android.graphics.PointF
import kotlin.math.max
import kotlin.math.min

internal class Eye(val cx: Float, val cy: Float, val width: Float, val height: Float, val pts: List<PointF>)

/** ขนาดและตำแหน่งต่างๆ ของใบหน้าเป็นพิกเซลของภาพ w x h (คำนวณจากพิกัดสัดส่วนใน FaceGeo) */
internal class FaceMetrics(val face: FaceGeo, val w: Int, val h: Int) {

    private fun px(l: List<PointF>): List<PointF> = l.map { PointF(it.x * w, it.y * h) }

    val oval: List<PointF> = px(face.oval)
    val lipsOuter: List<PointF> = px(face.lipsOuter)
    val lipsInner: List<PointF> = px(face.lipsInner)
    val mouthPts: List<PointF> = px(face.mouth)
    val leftBrow: List<PointF> = px(face.leftBrow)
    val rightBrow: List<PointF> = px(face.rightBrow)
    val leftEyePts: List<PointF> = px(face.leftEye)
    val rightEyePts: List<PointF> = px(face.rightEye)
    val noseBridge: List<PointF> = px(face.noseBridge)
    val noseBottom: List<PointF> = px(face.noseBottom)

    var minX = Float.MAX_VALUE
    var maxX = -Float.MAX_VALUE
    var minY = Float.MAX_VALUE
    var maxY = -Float.MAX_VALUE
    val faceW: Float
    val faceH: Float
    val axisX: Float
    val valid: Boolean

    val eyes: List<Eye>
    val mouthCx: Float
    val mouthCy: Float
    val mouthW: Float
    val hasMouth: Boolean
    val cheeks: List<PointF>
    val noseCx: Float
    val noseTopY: Float
    val noseBottomY: Float
    val noseW: Float
    val hasNose: Boolean

    init {
        for (p in oval) {
            minX = min(minX, p.x)
            maxX = max(maxX, p.x)
            minY = min(minY, p.y)
            maxY = max(maxY, p.y)
        }
        valid = oval.size >= 8
        faceW = if (valid) maxX - minX else 0f
        faceH = if (valid) maxY - minY else 0f
        axisX = (minX + maxX) / 2f

        val eyeList = ArrayList<Eye>()
        for (pts in listOf(leftEyePts, rightEyePts)) {
            if (pts.size < 3) continue
            var x0 = Float.MAX_VALUE
            var x1 = -Float.MAX_VALUE
            var y0 = Float.MAX_VALUE
            var y1 = -Float.MAX_VALUE
            for (p in pts) {
                x0 = min(x0, p.x)
                x1 = max(x1, p.x)
                y0 = min(y0, p.y)
                y1 = max(y1, p.y)
            }
            eyeList.add(Eye((x0 + x1) / 2f, (y0 + y1) / 2f, x1 - x0, y1 - y0, pts))
        }
        eyes = eyeList.sortedBy { it.cx }

        val lip = if (lipsOuter.size >= 3) lipsOuter else mouthPts
        if (lip.size >= 3) {
            var x0 = Float.MAX_VALUE
            var x1 = -Float.MAX_VALUE
            var y0 = Float.MAX_VALUE
            var y1 = -Float.MAX_VALUE
            for (p in lip) {
                x0 = min(x0, p.x)
                x1 = max(x1, p.x)
                y0 = min(y0, p.y)
                y1 = max(y1, p.y)
            }
            mouthCx = (x0 + x1) / 2f
            mouthCy = (y0 + y1) / 2f
            mouthW = x1 - x0
            hasMouth = true
        } else {
            mouthCx = axisX
            mouthCy = minY + faceH * 0.78f
            mouthW = faceW * 0.3f
            hasMouth = false
        }

        val cheekList = ArrayList<PointF>()
        val cl = face.cheekL
        val cr = face.cheekR
        if (cl != null && cr != null) {
            cheekList.add(PointF(cl.x * w, cl.y * h))
            cheekList.add(PointF(cr.x * w, cr.y * h))
        } else if (eyes.size == 2) {
            for (e in eyes) cheekList.add(PointF(e.cx, (e.cy + mouthCy) / 2f))
        }
        cheeks = cheekList.sortedBy { it.x }

        if (noseBottom.isNotEmpty()) {
            var x0 = Float.MAX_VALUE
            var x1 = -Float.MAX_VALUE
            var yy = 0f
            for (p in noseBottom) {
                x0 = min(x0, p.x)
                x1 = max(x1, p.x)
                yy += p.y
            }
            noseCx = (x0 + x1) / 2f
            noseBottomY = yy / noseBottom.size
            noseW = max(x1 - x0, faceW * 0.16f)
            val eyeY = if (eyes.isNotEmpty()) eyes.map { it.cy }.average().toFloat() else minY + faceH * 0.4f
            noseTopY = eyeY + faceH * 0.04f
            hasNose = true
        } else {
            noseCx = axisX
            noseBottomY = minY + faceH * 0.62f
            noseTopY = minY + faceH * 0.42f
            noseW = faceW * 0.2f
            hasNose = false
        }
    }
}
