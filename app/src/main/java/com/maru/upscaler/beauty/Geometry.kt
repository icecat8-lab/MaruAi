package com.maru.upscaler.beauty

import android.graphics.Path
import android.graphics.PointF

private fun cross(o: PointF, a: PointF, b: PointF): Float =
    (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)

/** เปลือกนูนของกลุ่มจุด ใช้แทนลำดับจุดของ contour ซึ่งไม่ควรเดาว่าเรียงทิศไหน */
internal fun convexHull(points: List<PointF>): List<PointF> {
    if (points.size < 3) return points
    val sorted = points.sortedWith(compareBy<PointF>({ it.x }, { it.y }))
    val lower = ArrayList<PointF>()
    for (p in sorted) {
        while (lower.size >= 2 && cross(lower[lower.size - 2], lower[lower.size - 1], p) <= 0f) {
            lower.removeAt(lower.size - 1)
        }
        lower.add(p)
    }
    val upper = ArrayList<PointF>()
    for (p in sorted.reversed()) {
        while (upper.size >= 2 && cross(upper[upper.size - 2], upper[upper.size - 1], p) <= 0f) {
            upper.removeAt(upper.size - 1)
        }
        upper.add(p)
    }
    lower.removeAt(lower.size - 1)
    upper.removeAt(upper.size - 1)
    return lower + upper
}

/** สร้างเส้นขอบปิดจากเปลือกนูนของจุด (พิกัด 0..1) ขยายออกจากจุดกลางด้วย grow แล้วแปลงเป็นพิกเซล */
internal fun hullPath(points: List<PointF>, w: Int, h: Int, grow: Float): Path {
    val hull = convexHull(points)
    val path = Path()
    if (hull.size < 3) return path
    var cx = 0f
    var cy = 0f
    for (p in hull) {
        cx += p.x
        cy += p.y
    }
    cx /= hull.size
    cy /= hull.size
    for ((i, p) in hull.withIndex()) {
        val x = (cx + (p.x - cx) * grow) * w
        val y = (cy + (p.y - cy) * grow) * h
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

/** เหมือน hullPath แต่จุดเป็นพิกเซลอยู่แล้ว */
internal fun hullPathPx(points: List<PointF>, grow: Float): Path {
    val hull = convexHull(points)
    val path = Path()
    if (hull.size < 3) return path
    var cx = 0f
    var cy = 0f
    for (p in hull) {
        cx += p.x
        cy += p.y
    }
    cx /= hull.size
    cy /= hull.size
    for ((i, p) in hull.withIndex()) {
        val x = cx + (p.x - cx) * grow
        val y = cy + (p.y - cy) * grow
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}
