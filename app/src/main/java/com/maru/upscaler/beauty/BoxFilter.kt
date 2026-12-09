package com.maru.upscaler.beauty

import kotlin.math.min

/** ค่าเฉลี่ยในหน้าต่างสี่เหลี่ยมรัศมี r แบบวิ่งผลรวม (เวลาไม่ขึ้นกับรัศมี) ขอบภาพใช้เฉพาะพิกเซลที่อยู่ในภาพ */
internal object BoxFilter {

    fun mean(src: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        val tmp = FloatArray(w * h)
        val out = FloatArray(w * h)

        // แนวนอน
        for (y in 0 until h) {
            val row = y * w
            var sum = 0f
            var cnt = 0
            for (i in 0..min(r, w - 1)) {
                sum += src[row + i]
                cnt++
            }
            for (x in 0 until w) {
                tmp[row + x] = sum / cnt
                val add = x + r + 1
                val rem = x - r
                if (add < w) {
                    sum += src[row + add]
                    cnt++
                }
                if (rem >= 0) {
                    sum -= src[row + rem]
                    cnt--
                }
            }
        }

        // แนวตั้ง
        for (x in 0 until w) {
            var sum = 0f
            var cnt = 0
            for (i in 0..min(r, h - 1)) {
                sum += tmp[i * w + x]
                cnt++
            }
            for (y in 0 until h) {
                out[y * w + x] = sum / cnt
                val add = y + r + 1
                val rem = y - r
                if (add < h) {
                    sum += tmp[add * w + x]
                    cnt++
                }
                if (rem >= 0) {
                    sum -= tmp[rem * w + x]
                    cnt--
                }
            }
        }
        return out
    }

    /** Guided filter (ใช้ภาพตัวเองเป็น guide): เกลี่ยพื้นผิวผิวให้เรียบแต่คงขอบชัด เช่น เส้นผม คิ้ว ขอบตา */
    fun guided(ch: FloatArray, w: Int, h: Int, r: Int, eps: Float): FloatArray {
        val n = w * h
        val meanI = mean(ch, w, h, r)
        val sq = FloatArray(n)
        for (i in 0 until n) sq[i] = ch[i] * ch[i]
        val meanII = mean(sq, w, h, r)
        val a = FloatArray(n)
        val b = FloatArray(n)
        for (i in 0 until n) {
            val v = meanII[i] - meanI[i] * meanI[i]
            val ai = v / (v + eps)
            a[i] = ai
            b[i] = meanI[i] - ai * meanI[i]
        }
        val ma = mean(a, w, h, r)
        val mb = mean(b, w, h, r)
        val q = FloatArray(n)
        for (i in 0 until n) q[i] = ma[i] * ch[i] + mb[i]
        return q
    }
}
