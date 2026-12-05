package com.maru.upscaler

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import java.util.Locale

/**
 * บริการเบื้องหน้า (foreground service) แบบไม่ทำงานอะไรเอง: มีไว้ให้ระบบรู้ว่าแอปกำลังประมวลผลอยู่
 * เพื่อไม่ฆ่าแอปเมื่อผู้ใช้สลับไปแอปอื่นระหว่างอัปสเกลหรือปรับแต่งเครื่อง
 * MainActivity เริ่มบริการนี้ตอนเริ่มงานและหยุดเมื่องานเสร็จ
 *
 * ถ้าเริ่มบริการเบื้องหน้าไม่ได้ (บางรุ่นของ Android) จะหยุดตัวเองเงียบๆ และแอปทำงานตามปกติ เพียงแต่ไม่มีการป้องกันนี้
 */
class ProcessingService : Service() {

    companion object {
        private const val TAG = "MaruService"
        private const val CHANNEL_ID = "maru_processing"
        private const val NOTIFICATION_ID = 1
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        // ต้องเรียก startForeground ใน onCreate เพื่อไม่ให้พลาดกรอบเวลา 5 วินาทีของระบบ
        // แม้ผู้เรียกจะสั่งหยุดบริการเร็วมาก
        try {
            val thai = getSharedPreferences("maru_prefs", MODE_PRIVATE)
                .getString("app_lang", null)
                ?.let { it == "th" }
                ?: (Locale.getDefault().language == "th")

            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    if (thai) "กำลังประมวลผลภาพ" else "Image processing",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
            val notification: Notification = Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_maru)
                .setContentTitle("Maru Upscaler")
                .setContentText(if (thai) "กำลังประมวลผลภาพ..." else "Processing your image...")
                .setOngoing(true)
                .build()

            if (Build.VERSION.SDK_INT >= 35) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_PROCESSING
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.w(TAG, "เริ่ม foreground service ไม่ได้ ทำงานต่อโดยไม่มีบริการนี้", e)
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY
}
