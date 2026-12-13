package com.maru.upscaler.beauty

import android.graphics.Bitmap
import android.graphics.PointF
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceContour
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** รูปทรงใบหน้าหนึ่งใบหน้า พิกัดเป็นสัดส่วน 0..1 ของความกว้าง/ความสูงภาพ */
class FaceGeo(
    val oval: List<PointF>,
    val leftEye: List<PointF>,
    val rightEye: List<PointF>,
    val leftBrow: List<PointF>,
    val rightBrow: List<PointF>,
    val mouth: List<PointF>,
    val lipsOuter: List<PointF> = emptyList(),
    val lipsInner: List<PointF> = emptyList(),
    val cheekL: PointF? = null,
    val cheekR: PointF? = null,
    val noseBridge: List<PointF> = emptyList(),
    val noseBottom: List<PointF> = emptyList()
)

/** หาใบหน้าด้วย ML Kit (ฝังโมเดลมากับแอป ทำงานในเครื่อง ไม่ใช้อินเทอร์เน็ต) */
object FaceFinder {
    private const val MAX_FACES = 5

    suspend fun detect(bitmap: Bitmap): List<FaceGeo> {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
            .setMinFaceSize(0.08f)
            .build()
        val detector = FaceDetection.getClient(options)
        try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val faces = suspendCoroutine<List<Face>> { cont ->
                detector.process(image)
                    .addOnSuccessListener { result -> cont.resume(result) }
                    .addOnFailureListener { e -> cont.resumeWithException(e) }
            }
            return convert(faces, bitmap.width, bitmap.height)
        } finally {
            detector.close()
        }
    }

    private fun convert(faces: List<Face>, w: Int, h: Int): List<FaceGeo> {
        val sorted = faces.sortedByDescending { it.boundingBox.width() * it.boundingBox.height() }
        val out = ArrayList<FaceGeo>()
        for (f in sorted.take(MAX_FACES)) {
            val oval = contour(f, FaceContour.FACE)
            val geo = if (oval.size >= 8) {
                FaceGeo(
                    oval = norm(oval, w, h),
                    leftEye = norm(contour(f, FaceContour.LEFT_EYE), w, h),
                    rightEye = norm(contour(f, FaceContour.RIGHT_EYE), w, h),
                    leftBrow = norm(
                        contour(f, FaceContour.LEFT_EYEBROW_TOP) + contour(f, FaceContour.LEFT_EYEBROW_BOTTOM), w, h
                    ),
                    rightBrow = norm(
                        contour(f, FaceContour.RIGHT_EYEBROW_TOP) + contour(f, FaceContour.RIGHT_EYEBROW_BOTTOM), w, h
                    ),
                    mouth = norm(
                        contour(f, FaceContour.UPPER_LIP_TOP) + contour(f, FaceContour.UPPER_LIP_BOTTOM) +
                            contour(f, FaceContour.LOWER_LIP_TOP) + contour(f, FaceContour.LOWER_LIP_BOTTOM), w, h
                    ),
                    lipsOuter = norm(contour(f, FaceContour.UPPER_LIP_TOP) + contour(f, FaceContour.LOWER_LIP_BOTTOM), w, h),
                    lipsInner = norm(contour(f, FaceContour.UPPER_LIP_BOTTOM) + contour(f, FaceContour.LOWER_LIP_TOP), w, h),
                    cheekL = cheekPoint(f, FaceContour.LEFT_CHEEK, FaceLandmark.LEFT_CHEEK, w, h),
                    cheekR = cheekPoint(f, FaceContour.RIGHT_CHEEK, FaceLandmark.RIGHT_CHEEK, w, h),
                    noseBridge = norm(contour(f, FaceContour.NOSE_BRIDGE), w, h),
                    noseBottom = norm(contour(f, FaceContour.NOSE_BOTTOM), w, h)
                )
            } else {
                // ML Kit ให้ contour เฉพาะใบหน้าที่เด่นที่สุด ใบหน้าอื่นใช้รูปทรงโดยประมาณจากกรอบและจุดตา/ปาก
                approximate(f, w, h)
            }
            out.add(geo)
        }
        return out
    }

    private fun contour(face: Face, type: Int): List<PointF> =
        face.getContour(type)?.points ?: emptyList()

    private fun cheekPoint(face: Face, contourType: Int, landmarkType: Int, w: Int, h: Int): PointF? {
        val c = face.getContour(contourType)?.points?.firstOrNull()
        val p = c ?: face.getLandmark(landmarkType)?.position ?: return null
        return PointF(p.x / w, p.y / h)
    }

    private fun norm(points: List<PointF>, w: Int, h: Int): List<PointF> =
        points.map { PointF(it.x / w, it.y / h) }

    private fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float, w: Int, h: Int, n: Int): List<PointF> {
        val list = ArrayList<PointF>()
        for (i in 0 until n) {
            val a = (2.0 * PI * i / n).toFloat()
            list.add(PointF((cx + rx * cos(a)) / w, (cy + ry * sin(a)) / h))
        }
        return list
    }

    private fun approximate(f: Face, w: Int, h: Int): FaceGeo {
        val box = f.boundingBox
        val bw = box.width().toFloat()
        val bh = box.height().toFloat()
        val oval = ellipse(box.exactCenterX(), box.exactCenterY(), bw * 0.5f, bh * 0.5f, w, h, 24)

        fun eye(type: Int): List<PointF> {
            val p = f.getLandmark(type)?.position ?: return emptyList()
            return ellipse(p.x, p.y, bw * 0.10f, bw * 0.06f, w, h, 10)
        }

        val mouth = ArrayList<PointF>()
        val ml = f.getLandmark(FaceLandmark.MOUTH_LEFT)?.position
        val mr = f.getLandmark(FaceLandmark.MOUTH_RIGHT)?.position
        val mb = f.getLandmark(FaceLandmark.MOUTH_BOTTOM)?.position
        if (ml != null && mr != null && mb != null) {
            val topY = (ml.y + mr.y) / 2f - bh * 0.04f
            mouth.add(PointF(ml.x / w, ml.y / h))
            mouth.add(PointF(mr.x / w, mr.y / h))
            mouth.add(PointF(mb.x / w, mb.y / h))
            mouth.add(PointF(((ml.x + mr.x) / 2f) / w, topY / h))
        }
        val noseBase = f.getLandmark(FaceLandmark.NOSE_BASE)?.position
        return FaceGeo(
            oval = oval,
            leftEye = eye(FaceLandmark.LEFT_EYE),
            rightEye = eye(FaceLandmark.RIGHT_EYE),
            leftBrow = emptyList(),
            rightBrow = emptyList(),
            mouth = mouth,
            lipsOuter = mouth,
            cheekL = cheekPoint(f, FaceContour.LEFT_CHEEK, FaceLandmark.LEFT_CHEEK, w, h),
            cheekR = cheekPoint(f, FaceContour.RIGHT_CHEEK, FaceLandmark.RIGHT_CHEEK, w, h),
            noseBottom = if (noseBase != null) {
                listOf(
                    PointF((noseBase.x - bw * 0.07f) / w, noseBase.y / h),
                    PointF((noseBase.x + bw * 0.07f) / w, noseBase.y / h)
                )
            } else emptyList()
        )
    }
}
