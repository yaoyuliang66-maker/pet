package com.pet

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import org.json.JSONArray
import org.json.JSONObject
import pl.droidsonroids.gif.GifImageView
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.random.Random

class PetService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var petView: GifImageView
    private lateinit var params: WindowManager.LayoutParams

    private var idleUri: String? = null
    private var walkUri: String? = null
    private var happyUri: String? = null
    private var shyUri: String? = null
    private var surpriseUri: String? = null
    private var eatUri: String? = null
    private var sleepUri: String? = null
    private var workUri: String? = null
    private var angryUri: String? = null
    private var chatUri: String? = null
    private var lookUri: String? = null
    private var petName: String = "大肥鱼"
    private var petSizeDp: Int = 110
    private var moveSpeed: Int = 10

    private val handler = Handler(Looper.getMainLooper())
    private var isDragging = false
    private var isActing = false
    private var currentGifUri: String? = null

    private var moveDx = 1f
    private var moveDy = 1f
    private var moveTicksLeft = 0
    private var moveInterval = 40L
    private var pixelsPerTick = 1

    private var lastClickTime = 0L
    private var clickCount = 0
    private val doubleClickDelay = 300L

    private var bubbleView: LinearLayout? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var chatRootView: LinearLayout? = null

    private var longPressTriggered = false
    private var longPressRunnable: Runnable? = null
    private val longPressDelay = 850L

    private val chatHistory = StringBuilder()

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    private val dailyLines = listOf(
        "累了就歇会儿吧～",
        "你今天已经很棒啦！",
        "别看手机太久，眼睛会累的",
        "要不要喝口水呀？",
        "摸鱼被发现了吗？嘿嘿",
        "我在这儿陪你呢～",
        "记得伸个懒腰哦",
        "今天也要开开心心的",
        "工作再忙也要记得吃饭",
        "偷偷告诉你，我很可爱"
    )

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        loadUris()
        loadHistory()
        addPetView()
        startAutoMoveLoop()
        startRandomBubble()
        startIdleCycle()
    }

    private fun startForegroundNotification() {
        val channelId = "pet_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "桌宠运行中", NotificationManager.IMPORTANCE_LOW)
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
                .setContentTitle("桌宠正在运行")
                .setSmallIcon(android.R.drawable.ic_menu_info_details)
                .build()
        } else {
            Notification.Builder(this)
                .setContentTitle("桌宠正在运行")
                .setSmallIcon(android.R.drawable.ic_menu_info_details)
                .build()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(1, notification)
        }
    }

    private fun loadUris() {
        val sp = getSharedPreferences("pet", MODE_PRIVATE)
        idleUri = sp.getString("idle_uri", null)
        walkUri = sp.getString("walk_uri", null)
        happyUri = sp.getString("happy_uri", null)
        shyUri = sp.getString("shy_uri", null)
        surpriseUri = sp.getString("surprise_uri", null)
        eatUri = sp.getString("eat_uri", null)
        sleepUri = sp.getString("sleep_uri", null)
        workUri = sp.getString("work_uri", null)
        angryUri = sp.getString("angry_uri", null)
        chatUri = sp.getString("chat_uri", null)
        lookUri = sp.getString("look_uri", null)
        petName = sp.getString("pet_name", "大肥鱼") ?: "大肥鱼"
        petSizeDp = sp.getInt("pet_size", 110)
        moveSpeed = sp.getInt("move_speed", 10)
    }

    private fun loadHistory() {
        val saved = getSharedPreferences("pet", MODE_PRIVATE).getString("chat_history", "")
        if (!saved.isNullOrEmpty()) chatHistory.append(saved)
    }

    private fun saveHistory() {
        getSharedPreferences("pet", MODE_PRIVATE).edit()
            .putString("chat_history", chatHistory.toString())
            .apply()
    }

    private fun savePosition() {
        getSharedPreferences("pet", MODE_PRIVATE).edit()
            .putInt("pet_x", params.x)
            .putInt("pet_y", params.y)
            .apply()
    }

    private fun restorePosition(): Pair<Int, Int> {
        val sp = getSharedPreferences("pet", MODE_PRIVATE)
        val x = sp.getInt("pet_x", 100)
        val y = sp.getInt("pet_y", 500)
        return Pair(x, y)
    }

    private fun setImage(uri: String?, animate: Boolean = false) {
        val target = uri ?: idleUri ?: return
        if (target == currentGifUri) return

        try {
            if (animate) {
                petView.animate().alpha(0f).scaleX(0.9f).scaleY(0.9f).setDuration(100).withEndAction {
                    petView.setImageURI(Uri.parse(target))
                    currentGifUri = target
                    petView.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(120).start()
                }.start()
            } else {
                petView.setImageURI(Uri.parse(target))
                currentGifUri = target
            }
        } catch (e: Exception) {}
    }

    private fun cancelLongPress() {
        longPressRunnable?.let { handler.removeCallbacks(it) }
        longPressRunnable = null
    }

    private fun updateBubblePosition() {
        val bp = bubbleParams ?: return
        val bw = bubbleView ?: return
        val screenWidth = resources.displayMetrics.widthPixels
        val xPos = (params.x + params.width / 2 - 80).coerceIn(0, (screenWidth - 200).coerceAtLeast(0))
        val yPos = (params.y - 130).coerceAtLeast(0)
        bp.x = xPos
        bp.y = yPos
        try {
            windowManager.updateViewLayout(bw, bp)
        } catch (e: Exception) {}
    }

    private fun addPetView() {
        petView = GifImageView(this)
        setImage(idleUri)

        val size = (petSizeDp * resources.displayMetrics.density).toInt()
        val (savedX, savedY) = restorePosition()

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
            x = savedX
            y = savedY
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        petView.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    longPressTriggered = false
                    cancelLongPress()

                    longPressRunnable = Runnable {
                        if (!isDragging && !longPressTriggered) {
                            longPressTriggered = true
                            onLongPressLookScreen()
                        }
                    }
                    handler.postDelayed(longPressRunnable!!, longPressDelay)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - initialTouchX
                    val dy = event.rawY - initialTouchY
                    if (abs(dx) > 10 || abs(dy) > 10) {
                        isDragging = true
                        cancelLongPress()
                        params.x = initialX + dx.toInt()
                        params.y = initialY + dy.toInt()
                        windowManager.updateViewLayout(petView, params)
                        updateBubblePosition()
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    cancelLongPress()
                    if (isDragging) {
                        savePosition()
                    } else if (!longPressTriggered) {
                        handleClick()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    cancelLongPress()
                    if (isDragging) savePosition()
                    longPressTriggered = true
                    true
                }
                else -> false
            }
        }

        try {
            windowManager.addView(petView, params)
            showBubble("${petName}出来啦～")
        } catch (e: Exception) {
            Toast.makeText(this, "启动失败: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun handleClick() {
        val now = System.currentTimeMillis()
        if (now - lastClickTime < doubleClickDelay) {
            clickCount++
        } else {
            clickCount = 1
        }
        lastClickTime = now

        handler.postDelayed({
            if (clickCount >= 2) {
                clickCount = 0
                openChatPanel()
            } else if (clickCount == 1) {
                clickCount = 0
                singleClickAction()
            }
        }, doubleClickDelay)
    }

    private fun singleClickAction() {
        val candidates = if (isActing) {
            listOfNotNull(surpriseUri, happyUri, shyUri)
        } else {
            listOfNotNull(happyUri, shyUri, surpriseUri)
        }
        if (candidates.isNotEmpty()) {
            playTempAction(candidates.random(), 2200)
        }
        showBubble(dailyLines.random())
    }

    private fun playTempAction(uri: String, duration: Long) {
        isActing = true
        setImage(uri, animate = true)
        handler.postDelayed({
            isActing = false
            setImage(if (walkUri != null) walkUri else idleUri, animate = true)
        }, duration)
    }

    private fun resumeMove() {
        isActing = false
    }

    private fun startAutoMoveLoop() {
        val angle = Random.nextDouble(0.0, Math.PI * 2)
        moveDx = kotlin.math.cos(angle).toFloat()
        moveDy = kotlin.math.sin(angle).toFloat()
        moveTicksLeft = Random.nextInt(20, 80)

        handler.post(object : Runnable {
            override fun run() {
                if (!isDragging && !isActing && ::petView.isInitialized) {
                    val screenWidth = resources.displayMetrics.widthPixels
                    val screenHeight = resources.displayMetrics.heightPixels
                    val petWidth = params.width
                    val petHeight = params.height

                    pixelsPerTick = when {
                        moveSpeed <= 6 -> 1
                        moveSpeed <= 10 -> 2
                        moveSpeed <= 14 -> 3
                        else -> 4
                    }

                    if (moveTicksLeft <= 0) {
                        val newAngle = Random.nextDouble(0.0, Math.PI * 2)
                        moveDx = kotlin.math.cos(newAngle).toFloat()
                        moveDy = kotlin.math.sin(newAngle).toFloat()
                        moveTicksLeft = Random.nextInt(20, 80)
                    }

                    params.x += (moveDx * pixelsPerTick).toInt().let {
                        if (it == 0) (if (moveDx >= 0) 1 else -1) else it
                    }
                    params.y += (moveDy * pixelsPerTick).toInt().let {
                        if (it == 0) (if (moveDy >= 0) 1 else -1) else it
                    }

                    if (params.x <= 0) {
                        params.x = 0
                        moveDx = abs(moveDx)
                    }
                    if (params.x >= screenWidth - petWidth) {
                        params.x = screenWidth - petWidth
                        moveDx = -abs(moveDx)
                    }
                    if (params.y <= 0) {
                        params.y = 0
                        moveDy = abs(moveDy)
                    }
                    if (params.y >= screenHeight - petHeight) {
                        params.y = screenHeight - petHeight
                        moveDy = -abs(moveDy)
                    }

                    windowManager.updateViewLayout(petView, params)
                    updateBubblePosition()

                    if (walkUri != null) {
                        setImage(walkUri, animate = false)
                    } else if (idleUri != null) {
                        setImage(idleUri, animate = false)
                    }
                    moveTicksLeft--
                }
                handler.postDelayed(this, moveInterval)
            }
        })
    }

    private fun startRandomBubble() {
        handler.postDelayed(object : Runnable {
            override fun run() {
                if (!isDragging) showBubble(dailyLines.random())
                handler.postDelayed(this, (20000..40000).random().toLong())
            }
        }, 15000)
    }

    private fun startIdleCycle() {
        handler.postDelayed(object : Runnable {
            override fun run() {
                if (!isDragging && !isActing) {
                    val dailyActions = listOfNotNull(eatUri, sleepUri, workUri)
                    if (dailyActions.isNotEmpty()) {
                        playTempAction(dailyActions.random(), 4000)
                    }
                    handler.postDelayed({
                        if (!isActing && !isDragging) {
                            setImage(idleUri, animate = true)
                        }
                    }, 4500)
                }
                handler.postDelayed(this, (12000..18000).random().toLong())
            }
        }, 10000)
    }

    private fun showBubble(text: String) {
        if (!::petView.isInitialized) return
        handler.post {
            try {
                bubbleView?.let { windowManager.removeView(it) }
            } catch (e: Exception) {}

            val wrapper = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
            }

            val tv = TextView(this)
            tv.setText(text)
            tv.textSize = 13f
            tv.setTextColor(Color.parseColor("#333333"))
            tv.setPadding(32, 18, 32, 18)
            tv.background = GradientDrawable().apply {
                cornerRadius = 28f
                setColor(Color.WHITE)
                setStroke(2, Color.parseColor("#E5E5E5"))
            }
            wrapper.addView(tv)

            val tip = TextView(this)
            tip.setText("▼")
            tip.textSize = 12f
            tip.setTextColor(Color.WHITE)
            tip.setPadding(0, 0, 0, 0)
            wrapper.addView(tip)

            val screenWidth = resources.displayMetrics.widthPixels
            val xPos = (params.x + params.width / 2 - 80).coerceIn(0, (screenWidth - 200).coerceAtLeast(0))
            val yPos = (params.y - 130).coerceAtLeast(0)

            val bp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else
                    WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = xPos
                y = yPos
            }

            bubbleView = wrapper
            bubbleParams = bp
            windowManager.addView(wrapper, bp)

            handler.postDelayed({
                try {
                    windowManager.removeView(wrapper)
                } catch (e: Exception) {}
                if (bubbleView === wrapper) {
                    bubbleView = null
                    bubbleParams = null
                }
            }, 3800)
        }
    }

    private fun ensureScreenCaptureReady(): Boolean {
        if (mediaProjection != null && imageReader != null) return true

        val data = ScreenCaptureHolder.data
        val code = ScreenCaptureHolder.resultCode
        if (data == null || code == 0) return false

        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = mgr.getMediaProjection(code, data) ?: return false

        val metrics = resources.displayMetrics
        val w = metrics.widthPixels
        val h = metrics.heightPixels
        val density = metrics.densityDpi

        val reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        val callback = object : MediaProjection.Callback() {
            override fun onStop() {
                super.onStop()
                releaseProjection()
            }
        }
        projection.registerCallback(callback, handler)

        val display = projection.createVirtualDisplay(
            "pet_screen",
            w, h, density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null, handler
        )

        mediaProjection = projection
        imageReader = reader
        virtualDisplay = display
        return true
    }

    private fun releaseProjection() {
        try { virtualDisplay?.release() } catch (e: Exception) {}
        virtualDisplay = null
        try { imageReader?.close() } catch (e: Exception) {}
        imageReader = null
        try { mediaProjection?.stop() } catch (e: Exception) {}
        mediaProjection = null
    }

    private fun onLongPressLookScreen() {
        if (!ensureScreenCaptureReady()) {
            showBubble("屏幕授权已失效，请回主界面重新点一次授权")
            resumeMove()
            return
        }

        if (lookUri != null) {
            setImage(lookUri, animate = true)
        }
        showBubble("我看一下屏幕……")
        handler.postDelayed({ captureLatestFrameAndAnalyze() }, 450)
    }

    private fun captureLatestFrameAndAnalyze() {
        val reader = imageReader ?: return
        val image = try {
            reader.acquireLatestImage()
        } catch (e: Exception) {
            null
        }

        if (image == null) {
            showBubble("没抓到屏幕画面")
            resumeMove()
            return
        }

        try {
            val metrics = resources.displayMetrics
            val w = metrics.widthPixels
            val h = metrics.heightPixels

            val plane = image.planes[0]
            val buffer = plane.buffer
            val rowStride = plane.rowStride
            val pixelStride = plane.pixelStride
            val rowPadding = rowStride - pixelStride * w
            val bitmap = Bitmap.createBitmap(
                w + rowPadding / pixelStride,
                h,
                Bitmap.Config.ARGB_8888
            )
            bitmap.copyPixelsFromBuffer(buffer)
            val cropped = Bitmap.createBitmap(bitmap, 0, 0, w, h)
            image.close()
            analyzeBitmap(cropped)
        } catch (e: Exception) {
            try { image.close() } catch (e2: Exception) {}
            showBubble("截图失败：${e.message}")
            resumeMove()
        }
    }

    private fun analyzeBitmap(bitmap: Bitmap) {
        val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
        val image = InputImage.fromBitmap(bitmap, 0)
        recognizer.process(image)
            .addOnSuccessListener { visionText ->
                val screenText = visionText.text.trim()
                val content = if (screenText.isEmpty()) "屏幕上有画面，但没识别到文字" else screenText
                askAiAboutScreen(content)
            }
            .addOnFailureListener { e ->
                showBubble("读屏失败：${e.message}")
                resumeMove()
            }
    }

    private fun askAiAboutScreen(screenText: String) {
        val sp = getSharedPreferences("pet", MODE_PRIVATE)
        val aiUrl = sp.getString("ai_url", "")?.trim().orEmpty()
        val aiKey = sp.getString("ai_key", "")?.trim().orEmpty()
        val aiModel = sp.getString("ai_model", "deepseek-flash")?.trim().orEmpty()

        val historyTail = chatHistory.toString().takeLast(300)
        val angles = listOf(
            "吐槽群友在聊什么",
            "像一个傲娇桌宠一样评价屏幕内容",
            "关心主人是不是在摸鱼",
            "用可爱又欠揍的语气点评",
            "假装看懂了图片内容然后玩梗"
        )
        val angle = angles.random()

        val prompt = "这是我手机屏幕上的文字内容：\n$screenText\n\n之前的聊天片段（不要重复上一次的说法）：\n$historyTail\n\n这次请你用桌宠口吻，从“$angle”这个角度，简短吐槽或解读我现在在看什么。要求：不超过30个字，不要重复你之前说过的句子。"

        if (aiUrl.isEmpty() || aiKey.isEmpty()) {
            chatHistory.append("你（看屏幕）：\n桌宠：屏幕内容大概是：${screenText.take(40)}\n")
            saveHistory()
            showBubble("屏幕内容：${screenText.take(40)}")
            resumeMove()
            return
        }

        thread {
            val reply = callAI(aiUrl, aiKey, aiModel, prompt)
            handler.post {
                chatHistory.append("你（看屏幕）：\n桌宠：$reply\n")
                saveHistory()
                showBubble(reply.take(80))
                resumeMove()
            }
        }
    }

    private fun addMessageBubble(container: LinearLayout, text: String, isUser: Boolean) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = if (isUser) Gravity.END else Gravity.START
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 6, 0, 6) }
        }

        val tv = TextView(this).apply {
            this.text = text
            textSize = 14f
            setTextColor(if (isUser) Color.WHITE else Color.parseColor("#333333"))
            setPadding(24, 14, 24, 14)
            background = GradientDrawable().apply {
                cornerRadius = 22f
                setColor(if (isUser) Color.parseColor("#4A90E2") else Color.parseColor("#F2F4F7"))
            }
            maxWidth = (resources.displayMetrics.widthPixels * 0.60).toInt()
        }
        row.addView(tv)
        container.addView(row)
    }

    private fun openChatPanel() {
        if (chatRootView != null) return
        isActing = true

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 20, 28, 20)
            background = GradientDrawable().apply {
                cornerRadius = 28f
                setColor(Color.parseColor("#E6FFFFFF"))
                setStroke(2, Color.parseColor("#D0D7DE"))
            }
        }
        if (chatUri != null) {
            try {
                val inputStream = contentResolver.openInputStream(Uri.parse(chatUri))
                val drawable = BitmapDrawable(resources, android.graphics.BitmapFactory.decodeStream(inputStream))
                inputStream?.close()
                panel.background = drawable
            } catch (e: Exception) {}
        }

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(18, 10, 18, 10)
            background = GradientDrawable().apply {
                cornerRadius = 24f
                setColor(Color.parseColor("#DDF2F4F7"))
            }
        }

        val barDot = TextView(this)
        barDot.setText("● ● ●")
        barDot.textSize = 10f
        barDot.setTextColor(Color.parseColor("#B0B7C3"))
        bar.addView(barDot)

        val barTitle = TextView(this)
        barTitle.setText("  ${petName} 的小网页")
        barTitle.textSize = 12f
        barTitle.setTextColor(Color.parseColor("#6B7280"))
        bar.addView(barTitle)
        panel.addView(bar)

        val scrollView = ScrollView(this)
        val messageContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(10, 10, 10, 10)
        }
        scrollView.addView(messageContainer)

        // 渲染已有聊天记录（按行解析）
        val lines = chatHistory.toString().split("\n").filter { it.isNotBlank() }
        for (line in lines) {
            if (line.startsWith("你：") || line.startsWith("你（看屏幕）：")) {
                addMessageBubble(messageContainer, line.removePrefix("你：").removePrefix("你（看屏幕）："), true)
            } else if (line.startsWith("${petName}：")) {
                addMessageBubble(messageContainer, line.removePrefix("${petName}："), false)
            } else {
                addMessageBubble(messageContainer, line, false)
            }
        }

        panel.addView(scrollView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            (160 * resources.displayMetrics.density).toInt()
        ))

        val inputRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = 26f
                setColor(Color.parseColor("#EEF7F9FC"))
                setStroke(2, Color.parseColor("#DCE5F0"))
            }
            setPadding(20, 4, 8, 4)
        }

        val input = EditText(this).apply {
            hint = "和${petName}说点什么..."
            inputType = InputType.TYPE_CLASS_TEXT
            setTextColor(Color.parseColor("#333333"))
            setHintTextColor(Color.parseColor("#9AA5B1"))
            background = null
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        inputRow.addView(input)

        val sendBtn = Button(this).apply {
            text = "搜索"
            textSize = 12f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = 20f
                setColor(Color.parseColor("#4A90E2"))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                val text = input.text.toString().trim()
                if (text.isEmpty()) return@setOnClickListener
                input.setText("")
                chatHistory.append("你：$text\n")
                saveHistory()
                addMessageBubble(messageContainer, text, true)
                scrollView.post { scrollView.fullScroll(ScrollView.FOCUS_DOWN) }

                val lower = text.lowercase()
                val keywordGif: String? = when {
                    listOf("吃", "饭", "饿", "零食").any { it in lower } -> eatUri
                    listOf("睡", "困", "晚安").any { it in lower } -> sleepUri
                    listOf("笨", "丑", "讨厌", "坏").any { it in lower } -> angryUri
                    listOf("喜欢", "可爱", "好看", "乖", "摸摸").any { it in lower } -> shyUri
                    listOf("开心", "你好", "嗨").any { it in lower } -> happyUri
                    else -> null
                }

                val sp = getSharedPreferences("pet", MODE_PRIVATE)
                val aiUrl = sp.getString("ai_url", "")?.trim().orEmpty()
                val aiKey = sp.getString("ai_key", "")?.trim().orEmpty()
                val aiModel = sp.getString("ai_model", "deepseek-flash")?.trim().orEmpty()

                if (aiUrl.isNotEmpty() && aiKey.isNotEmpty()) {
                    addMessageBubble(messageContainer, "思考中...", false)
                    scrollView.post { scrollView.fullScroll(ScrollView.FOCUS_DOWN) }
                    thread {
                        val reply = callAI(aiUrl, aiKey, aiModel, text)
                        handler.post {
                            // 移除“思考中”气泡（最后一个）
                            if (messageContainer.childCount > 0) {
                                messageContainer.removeViewAt(messageContainer.childCount - 1)
                            }
                            chatHistory.append("${petName}：$reply\n")
                            saveHistory()
                            addMessageBubble(messageContainer, reply, false)
                            scrollView.post { scrollView.fullScroll(ScrollView.FOCUS_DOWN) }
                            if (keywordGif != null) setImage(keywordGif, animate = true)
                        }
                    }
                } else {
                    val reply = localReply(lower)
                    chatHistory.append("${petName}：$reply\n")
                    saveHistory()
                    addMessageBubble(messageContainer, reply, false)
                }
                scrollView.post { scrollView.fullScroll(ScrollView.FOCUS_DOWN) }
            }
        }
        inputRow.addView(sendBtn)
        panel.addView(inputRow)

        val closeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, 10, 0, 0)
        }
        val closeBtn = Button(this).apply {
            text = "关闭"
            textSize = 12f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = 20f
                setColor(Color.parseColor("#9AA5B1"))
            }
            setOnClickListener { closeChatPanel() }
        }
        closeRow.addView(closeBtn)
        panel.addView(closeRow)

        root.addView(panel, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        val chatParams = WindowManager.LayoutParams(
            (resources.displayMetrics.widthPixels * 0.80).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        chatRootView = root
        windowManager.addView(root, chatParams)
    }

    private fun closeChatPanel() {
        val view = chatRootView
        if (view != null) {
            try {
                windowManager.removeView(view)
            } catch (e: Exception) {}
        }
        chatRootView = null
        resumeMove()
        setImage(idleUri, animate = true)
    }

    private fun localReply(lower: String): String = when {
        listOf("吃", "饭", "饿", "零食").any { it in lower } -> "有好吃的吗？我也要吃！"
        listOf("睡", "困", "晚安").any { it in lower } -> "晚安……我先趴一会儿～"
        listOf("笨", "丑", "讨厌", "坏").any { it in lower } -> "哼！不理你了！"
        listOf("喜欢", "可爱", "好看", "乖", "摸摸").any { it in lower } -> "嘿嘿，好害羞呀～"
        listOf("开心", "你好", "嗨").any { it in lower } -> "你开心我就开心呀！"
        else -> dailyLines.random()
    }

    private fun callAI(urlStr: String, apiKey: String, model: String, userText: String): String {
        return try {
            val url = URL(urlStr)
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Authorization", "Bearer $apiKey")
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            conn.doOutput = true

            val messages = JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", "你是一个可爱的桌面宠物，名字叫$petName，用简短、温柔、口语化的中文回复，不超过30个字。")
                })
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", userText)
                })
            }

            val body = JSONObject().apply {
                put("model", model)
                put("messages", messages)
                put("temperature", 1.0)
            }.toString()

            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val respText = stream?.bufferedReader()?.use { it.readText() } ?: ""
            conn.disconnect()

            if (code !in 200..299) {
                return "AI请求失败($code): ${respText.take(80)}"
            }

            val json = JSONObject(respText)
            val choices = json.optJSONArray("choices")
            val content = choices?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                ?.trim()
            content?.ifEmpty { null } ?: "我好像没听懂……"
        } catch (e: Exception) {
            "网络出错了：${e.message}"
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cancelLongPress()
        handler.removeCallbacksAndMessages(null)
        closeChatPanel()
        releaseProjection()
        bubbleView?.let {
            try {
                windowManager.removeView(it)
            } catch (e: Exception) {}
        }
        if (::petView.isInitialized) {
            windowManager.removeView(petView)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
