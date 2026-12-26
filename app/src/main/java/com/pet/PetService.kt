package com.pet

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import pl.droidsonroids.gif.GifImageView

class PetService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var petView: GifImageView
    private lateinit var params: WindowManager.LayoutParams

    private val replies = listOf(
        "干嘛呀～", "今天也要开心哦", "摸摸我～", "我在这儿呢！", "你终于理我啦", "嘿嘿，你好呀"
    )

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        addPetView()
    }

    private fun startForegroundNotification() {
        val channelId = "pet_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "桌宠运行中", NotificationManager.IMPORTANCE_LOW)
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
            val notification = Notification.Builder(this, channelId)
                .setContentTitle("桌宠正在运行")
                .setSmallIcon(android.R.drawable.ic_menu_info_details)
                .build()
            startForeground(1, notification)
        }
    }

    private fun addPetView() {
        petView = GifImageView(this)

        val uriStr = getSharedPreferences("pet", MODE_PRIVATE).getString("gif_uri", null)
        if (uriStr != null) {
            try {
                petView.setImageURI(Uri.parse(uriStr))
            } catch (e: Exception) {
                petView.setImageResource(android.R.drawable.ic_menu_compass)
            }
        } else {
            petView.setImageResource(android.R.drawable.ic_menu_compass)
        }

        val size = (160 * resources.displayMetrics.density).toInt()
        params = WindowManager.LayoutParams(
            size, size,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 100
            y = 400
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isDragging = false

        petView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - initialTouchX
                    val dy = event.rawY - initialTouchY
                    if (kotlin.math.abs(dx) > 10 || kotlin.math.abs(dy) > 10) isDragging = true
                    params.x = initialX + dx.toInt()
                    params.y = initialY + dy.toInt()
                    windowManager.updateViewLayout(petView, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        showChatDialog()
                    }
                    true
                }
                else -> false
            }
        }

        windowManager.addView(petView, params)
    }

    private fun showChatDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(50, 40, 50, 10)
        }
        val input = EditText(this).apply { hint = "跟它说点什么..." }
        layout.addView(input)

        AlertDialog.Builder(this)
            .setTitle("和桌宠聊天")
            .setView(layout)
            .setPositiveButton("发送") { _, _ ->
                val text = input.text.toString()
                if (text.isNotBlank()) {
                    val reply = replies.random()
                    Toast.makeText(this, "桌宠：$reply", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::petView.isInitialized) {
            windowManager.removeView(petView)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
