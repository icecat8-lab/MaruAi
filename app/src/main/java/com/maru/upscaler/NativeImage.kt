package com.maru.upscaler

import android.graphics.Bitmap
import android.util.Log

/** ฟังก์ชันภาพความเร็วสูงที่เขียนด้วย Rust (native/maru_image) ถ้าโหลดไม่ได้ ผู้เรียกใช้ทางเลือกเดิมแทน */
object NativeImage {
    private const val TAG = "NativeImage"

    val available: Boolean = try {
        System.loadLibrary("maru_image")
        true
    } catch (e: UnsatisfiedLinkError) {
        Log.w(TAG, "libmaru_image ไม่พร้อมใช้งาน ใช้โค้ด Kotlin แทน")
        false
    }

    private external fun resizeNative(src: Bitmap, dst: Bitmap): Int

    /** ย่อ/ขยายด้วยตัวกรอง Lanczos3 คืนค่า null ถ้าทำไม่ได้ */
    fun resize(src: Bitmap, width: Int, height: Int): Bitmap? {
        if (!available || width < 1 || height < 1 || src.config != Bitmap.Config.ARGB_8888) return null
        return try {
            val dst = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            if (resizeNative(src, dst) == 0) {
                dst
            } else {
                dst.recycle()
                null
            }
        } catch (e: Throwable) {
            Log.w(TAG, "resize ล้มเหลว", e)
            null
        }
    }
}
