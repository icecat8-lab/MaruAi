package com.maru.upscaler.ui

import androidx.compose.foundation.Canvas
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.runtime.Composable
import kotlin.math.cos
import kotlin.math.sin

/**
 * ไอคอนโหมดรีทัชของ Maru AI วาดเองทั้งหมดด้วยโค้ด (เส้นมน + ประกายรูปเพชรสีฟ้าที่มาจากโลโก้ M)
 * ทุกไอคอนอยู่บนกริด 24x24 แล้วขยายตามขนาด ใช้สี tint ตามธีม จึงคมทุกขนาดและเข้ากับโหมดมืด/สว่าง
 */
@Composable
fun RetouchIcon(kind: Int, tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val u = size.minDimension / 24f
        val st = Stroke(width = 1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val accent = Color(0xFF00E5FF)

        fun path(build: Path.() -> Unit): Path = Path().apply(build)
        fun Path.m(x: Float, y: Float) = moveTo(x * u, y * u)
        fun Path.l(x: Float, y: Float) = lineTo(x * u, y * u)
        fun Path.c(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) =
            cubicTo(x1 * u, y1 * u, x2 * u, y2 * u, x3 * u, y3 * u)
        fun Path.q(x1: Float, y1: Float, x2: Float, y2: Float) = quadraticBezierTo(x1 * u, y1 * u, x2 * u, y2 * u)
        fun stroke(p: Path) = drawPath(p, tint, style = st)
        fun circle(cx: Float, cy: Float, r: Float) =
            drawCircle(tint, radius = r * u, center = Offset(cx * u, cy * u), style = st)
        fun dot(cx: Float, cy: Float, r: Float) = drawCircle(tint, radius = r * u, center = Offset(cx * u, cy * u))
        fun spark(cx: Float, cy: Float, r: Float) {
            val d = path {
                m(cx, cy - r); l(cx + r * 0.7f, cy); l(cx, cy + r); l(cx - r * 0.7f, cy); close()
            }
            drawPath(d, accent)
        }

        when (kind) {
            // 0 ปรับแต่ง: โครงหน้ารูปตัววีกับลูกศรบีบเข้าที่กราม
            0 -> {
                stroke(path {
                    m(6f, 7f); l(6f, 12f); c(6f, 16f, 9f, 19.5f, 12f, 21f)
                    c(15f, 19.5f, 18f, 16f, 18f, 12f); l(18f, 7f); c(18f, 3.5f, 6f, 3.5f, 6f, 7f); close()
                })
                stroke(path { m(2.2f, 12f); l(4.4f, 14.2f) })
                stroke(path { m(21.8f, 12f); l(19.6f, 14.2f) })
                spark(20f, 4f, 2.2f)
            }
            // 1 สัดส่วน: ร่างคนกับลูกศรสองหัวแนวตั้ง
            1 -> {
                circle(11f, 5.2f, 2.3f)
                stroke(path { m(7.5f, 10.5f); l(14.5f, 10.5f) })
                stroke(path { m(7.5f, 10.5f); c(8f, 13.5f, 9.6f, 14f, 9.6f, 16.2f); l(9.2f, 21.5f) })
                stroke(path { m(14.5f, 10.5f); c(14f, 13.5f, 12.4f, 14f, 12.4f, 16.2f); l(12.8f, 21.5f) })
                stroke(path { m(20.2f, 4.5f); l(20.2f, 20.5f) })
                stroke(path { m(18.7f, 6f); l(20.2f, 4.5f); l(21.7f, 6f) })
                stroke(path { m(18.7f, 19f); l(20.2f, 20.5f); l(21.7f, 19f) })
            }
            // 2 AI เสริมความงาม: หน้ายิ้มกับประกายใหญ่
            2 -> {
                circle(11f, 13.5f, 7f)
                dot(8.6f, 12.4f, 0.95f)
                dot(13.4f, 12.4f, 0.95f)
                stroke(path { m(8.6f, 16f); q(11f, 18.2f, 13.4f, 16f) })
                spark(19f, 5.5f, 3.4f)
                spark(4.8f, 5f, 1.6f)
            }
            // 3 ทำผม: ศีรษะกับเส้นผมยาวไหลลง
            3 -> {
                circle(12f, 13f, 4.2f)
                stroke(path {
                    m(4.5f, 20.5f); c(3.5f, 12f, 5f, 5f, 12f, 4.5f); c(19f, 5f, 20.5f, 12f, 19.5f, 20.5f)
                })
                stroke(path { m(12f, 4.5f); c(10f, 8f, 8f, 9.5f, 7.6f, 12f) })
                stroke(path { m(12f, 4.5f); c(14f, 8f, 16f, 9.5f, 16.4f, 12f) })
                spark(20f, 3.8f, 1.9f)
            }
            // 4 เมคอัพ: ลิปสติกตั้งตรง
            4 -> {
                stroke(path {
                    m(8f, 21f); l(8f, 14.5f); l(16f, 14.5f); l(16f, 21f); close()
                })
                stroke(path { m(8f, 17.8f); l(16f, 17.8f) })
                stroke(path { m(9.4f, 14.5f); l(9.4f, 9f); l(14.6f, 5.8f); l(14.6f, 14.5f) })
                spark(19.5f, 6f, 2.1f)
            }
            // 5 ใบหน้าอิ่มเอิบ: หน้ากลมมีแก้มป่องกับเครื่องหมายบวก
            5 -> {
                circle(11.5f, 13f, 7.5f)
                circle(7.8f, 15f, 1.7f)
                circle(15.2f, 15f, 1.7f)
                dot(9.2f, 11.2f, 0.85f)
                dot(13.8f, 11.2f, 0.85f)
                stroke(path { m(10f, 16.8f); q(11.5f, 18f, 13f, 16.8f) })
                stroke(path { m(19.6f, 2.8f); l(19.6f, 6.8f) })
                stroke(path { m(17.6f, 4.8f); l(21.6f, 4.8f) })
            }
            // 6 ดวงตา: ตารูปอัลมอนด์ มีขนตาและประกาย
            6 -> {
                stroke(path {
                    m(2.5f, 13f); c(6f, 7.5f, 18f, 7.5f, 21.5f, 13f); c(18f, 18.5f, 6f, 18.5f, 2.5f, 13f); close()
                })
                circle(12f, 13f, 3.2f)
                dot(12f, 13f, 1.2f)
                stroke(path { m(7.8f, 8.4f); l(6.9f, 6.4f) })
                stroke(path { m(12f, 7.7f); l(12f, 5.5f) })
                stroke(path { m(16.2f, 8.4f); l(17.1f, 6.4f) })
                spark(20.6f, 4.8f, 1.7f)
            }
            // 7 คอนทัวร์: โครงหน้ากับเส้นแรเงาสองข้าง
            7 -> {
                stroke(path {
                    m(7.5f, 6f); c(7.5f, 2.5f, 16.5f, 2.5f, 16.5f, 6f); l(16.5f, 11f)
                    c(16.5f, 16.5f, 14f, 20.5f, 12f, 21.5f); c(10f, 20.5f, 7.5f, 16.5f, 7.5f, 11f); close()
                })
                stroke(path { m(12f, 8.5f); l(12f, 14f) })
                stroke(path { m(2.5f, 9f); l(4.8f, 12f) })
                stroke(path { m(2.5f, 14f); l(4.8f, 17f) })
                stroke(path { m(21.5f, 9f); l(19.2f, 12f) })
                stroke(path { m(21.5f, 14f); l(19.2f, 17f) })
            }
            // 8 โทนสีผิว: วงกลมเติมสีไล่ชมพู-ทองครึ่งหนึ่ง
            8 -> {
                drawArc(
                    brush = Brush.linearGradient(
                        listOf(Color(0xFFFF8FA3), Color(0xFFFFC46B)),
                        start = Offset(4f * u, 20f * u), end = Offset(12f * u, 4f * u)
                    ),
                    startAngle = 90f, sweepAngle = 180f, useCenter = true,
                    topLeft = Offset(4f * u, 4f * u), size = Size(16f * u, 16f * u)
                )
                circle(12f, 12f, 8f)
                spark(20.2f, 4.2f, 1.9f)
            }
            // 9 รายละเอียดผิว: วงกลมมีจุดรูขุมขน
            9 -> {
                circle(12f, 12f, 8.5f)
                dot(9f, 9.6f, 0.9f); dot(13.8f, 8.8f, 0.9f); dot(16f, 12.6f, 0.9f)
                dot(11.4f, 13f, 0.9f); dot(8.4f, 14.6f, 0.9f); dot(13.4f, 16.4f, 0.9f)
                spark(20.4f, 4.2f, 1.7f)
            }
            // 10 เสริมไฟ: ดวงไฟกับลำแสงพุ่งไปทางขวา
            10 -> {
                circle(9f, 12f, 3.6f)
                for (i in -2..2) {
                    val a = Math.toRadians((i * 32).toDouble())
                    val x0 = 9f + 6.6f * cos(a).toFloat()
                    val y0 = 12f + 6.6f * sin(a).toFloat()
                    val x1 = 9f + 10.2f * cos(a).toFloat()
                    val y1 = 12f + 10.2f * sin(a).toFloat()
                    stroke(path { m(x0, y0); l(x1, y1) })
                }
                stroke(path { m(3f, 5f); l(4.4f, 6.4f) })
                stroke(path { m(3f, 19f); l(4.4f, 17.6f) })
            }
            // 11 รีทัชอัตโนมัติ: ลูกศรวนรอบเพชรกลาง
            11 -> {
                drawArc(
                    tint, startAngle = -60f, sweepAngle = 110f, useCenter = false,
                    topLeft = Offset(4f * u, 4f * u), size = Size(16f * u, 16f * u), style = st
                )
                drawArc(
                    tint, startAngle = 120f, sweepAngle = 110f, useCenter = false,
                    topLeft = Offset(4f * u, 4f * u), size = Size(16f * u, 16f * u), style = st
                )
                // หัวลูกศรปลายโค้งทั้งสอง
                for (end in listOf(50.0, 230.0)) {
                    val a = Math.toRadians(end)
                    val ex = 12f + 8f * cos(a).toFloat()
                    val ey = 12f + 8f * sin(a).toFloat()
                    val wing = Math.toRadians(end + 90.0 + 150.0)
                    val wing2 = Math.toRadians(end + 90.0 - 150.0)
                    stroke(path {
                        m(ex + 3.2f * cos(wing).toFloat(), ey + 3.2f * sin(wing).toFloat())
                        l(ex, ey)
                        l(ex + 3.2f * cos(wing2).toFloat(), ey + 3.2f * sin(wing2).toFloat())
                    })
                }
                spark(12f, 12f, 3.4f)
            }
            // 12 รีทัช: พู่กันเฉียงกับจุดที่ลบ
            12 -> {
                drawLine(
                    tint, Offset(5f * u, 19f * u), Offset(14f * u, 10f * u),
                    strokeWidth = 2.4f * u, cap = StrokeCap.Round
                )
                drawLine(
                    accent, Offset(14f * u, 10f * u), Offset(19.5f * u, 4.5f * u),
                    strokeWidth = 3.4f * u, cap = StrokeCap.Round
                )
                dot(6f, 7f, 0.95f)
                dot(10f, 4.6f, 0.75f)
                dot(4.2f, 11f, 0.7f)
            }
            // 13 ฟิลเตอร์: วงกลมสามวงซ้อนกันเหมือนผสมสี
            13 -> {
                circle(9.2f, 9.6f, 5.4f)
                circle(14.8f, 9.6f, 5.4f)
                circle(12f, 14.6f, 5.4f)
                spark(20.4f, 4f, 1.8f)
            }
            // 14 ปรับสี: แถบเลื่อนสามเส้นกับปุ่ม
            14 -> {
                stroke(path { m(3f, 6f); l(21f, 6f) })
                stroke(path { m(3f, 12f); l(21f, 12f) })
                stroke(path { m(3f, 18f); l(21f, 18f) })
                drawCircle(accent, radius = 2.4f * u, center = Offset(8f * u, 6f * u))
                drawCircle(accent, radius = 2.4f * u, center = Offset(15f * u, 12f * u))
                drawCircle(accent, radius = 2.4f * u, center = Offset(10f * u, 18f * u))
            }
            // 15 อัปสเกลภาพ: กรอบเล็กขยายไปกรอบใหญ่ด้วยลูกศรเฉียง
            15 -> {
                stroke(path { m(4f, 13f); l(12f, 13f); l(12f, 21f); l(4f, 21f); close() })
                stroke(path { m(14f, 4f); l(20f, 4f); l(20f, 10f) })
                stroke(path { m(10f, 15f); l(19.5f, 5.5f) })
                spark(6f, 5.5f, 2f)
            }
            else -> Unit
        }
    }
}
