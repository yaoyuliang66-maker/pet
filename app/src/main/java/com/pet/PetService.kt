package com.pet

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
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
import org.json.JSONArray
import org.json.JSONObject
import pl.droidsonroids.gif.GifImageView
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread
import kotlin.math.abs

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

    private val handler = Handler(Looper.getMainLooper())
    private var isDragging = false
    private var isActing = false
    private var autoMoveDir = 1
    private var currentGifUri: String? = null

    private var lastClickTime = 0L
    private var clickCount = 0
    private val doubleClickDelay = 320L

    private var bubbleView: TextView? = null
    private var chatPanel: LinearLayout? = null
    private var chatParams: WindowManager.LayoutParams? = null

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
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        loadUris()
        addPetView()
        startAutoMove()
        startRandomBubble()
        startIdleCycle()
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
    }

    private fun setImage(uri: String?, animate: Boolean = false) {
        val target = uri ?: idleUri
        if (target == currentGifUri) return

        if (target != null) {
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
                return
            } catch (e: Exception) {}
        }
        petView.setImageResource(android.R.drawable.ic_menu_compass)
    }

    private fun addPetView() {
        petView = GifImageView(this)
        setImage(idleUri)

        val size = (110 * resources.displayMetrics.density).toInt()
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
            y = 500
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
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - initialTouchX
                    val dy = event.rawY - initialTouchY
                    if (abs(dx) > 10 || abs(dy) > 10) isDragging = true
                    params.x = initialX + dx.toInt()
                    params.y = initialY + dy.toInt()
                    windowManager.updateViewLayout(petView, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) handleClick()
                    true
                }
                else -> false
            }
        }

        try {
            windowManager.addView(petView, params)
            showBubble("我出来啦～")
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
        val actingNow = isActing
        val candidates = if (actingNow) {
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

    private fun startAutoMove() {
        handler.postDelayed(object : Runnable {
            override fun run() {
                if (!isDragging && !isActing) {
                    val screenWidth = resources.displayMetrics.widthPixels
                    val petWidth = params.width
                    val step = (14 * resources.displayMetrics.density).toInt()

                    params.x += autoMoveDir * step
                    if (params.x < 0) {
                        params.x = 0
                        autoMoveDir = 1
                    }
                    if (params.x > screenWidth - petWidth) {
                        params.x = screenWidth - petWidth
                        autoMoveDir = -1
                    }
                    if (::petView.isInitialized) {
                        windowManager.updateViewLayout(petView, params)
                    }
                    if (walkUri != null) {
                        setImage(walkUri, animate = false)
                    }
                }
                handler.postDelayed(this, 1200)
            }
        }, 2000)
    }

    private fun startRandomBubble() {
        handler.postDelayed(object : Runnable {
            override fun run() {
                if (!isDragging) {
                    showBubble(dailyLines.random())
                }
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

            val tv = TextView(this).apply {
                this.text = text
                textSize = 13f
                setTextColor(Color.parseColor("#4A3B5C"))
                setPadding(32, 18, 32, 18)
                background = GradientDrawable().apply {
                    cornerRadius = 30f
                    setColor(Color.parseColor("#FFF0F6"))
                    setStroke(2, Color.parseColor("#FFB6D9"))
                }
            }

            val bubbleParams = WindowManager.LayoutParams(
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
                x = params.x
                y = (params.y - 100).coerceAtLeast(0)
            }

            bubbleView = tv
            windowManager.addView(tv, bubbleParams)

            handler.postDelayed({
                try {
                    windowManager.removeView(tv)
                } catch (e: Exception) {}
                if (bubbleView === tv) bubbleView = null
            }, 3500)
        }
    }

    // ===== 悬浮聊天面板（不依赖 AlertDialog） =====
    private fun openChatPanel() {
        if (chatPanel != null) return
        isActing = true

        if (chatUri != null) {
            setImage(chatUri, animate = false)
        }

        val history = StringBuilder()
        val scrollView = ScrollView(this)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 28, 36, 28)
            background = GradientDrawable().apply {
                cornerRadius = 36f
                setColor(Color.parseColor("#FFF7FB"))
                setStroke(3, Color.parseColor("#FFB6D9"))
            }
        }

        val title = TextView(this).apply {
            text = "♡ 和桌宠聊天 ♡"
            textSize = 17f
            setTextColor(Color.parseColor("#6B4A7A"))
            setPadding(0, 0, 0, 16)
        }
        panel.addView(title)

        val chatText = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.parseColor("#4A3B5C"))
            setPadding(0, 0, 0, 20)
        }
        panel.addView(chatText)

        val input = EditText(this).apply {
            hint = "和它说点什么..."
            inputType = InputType.TYPE_CLASS_TEXT
            setTextColor(Color.parseColor("#4A3B5C"))
            setHintTextColor(Color.parseColor("#B99AC8"))
        }
        panel.addView(input)

        val buttonRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 16, 0, 0)
        }

        val sendBtn = Button(this).apply {
            text = "发送"
            setOnClickListener {
                val text = input.text.toString().trim()
                if (text.isEmpty()) return@setOnClickListener
                input.setText("")
                history.append("你：$text\n")
                chatText.text = history.toString()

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
                    history.append("桌宠：思考中...\n")
                    chatText.text = history.toString()
                    thread {
                        val reply = callAI(aiUrl, aiKey, aiModel, text)
                        handler.post {
                            val current = history.toString()
                            val replaced = current.replaceLast("桌宠：思考中...", "桌宠：$reply")
                            history.setLength(0)
                            history.append(replaced)
                            chatText.text = history.toString()
                            scrollView.post { scrollView.fullScroll(ScrollView.FOCUS_DOWN) }
                            if (keywordGif != null) {
                                setImage(keywordGif, animate = true)
                            }
                        }
                    }
                } else {
                    val reply = localReply(lower)
                    history.append("桌宠：$reply\n")
                    chatText.text = history.toString()
                }
                scrollView.post { scrollView.fullScroll(ScrollView.FOCUS_DOWN) }
            }
        }

        val closeBtn = Button(this).apply {
            text = "关闭"
            setOnClickListener { closeChatPanel() }
        }

        val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        buttonRow.addView(sendBtn, lp)
        buttonRow.addView(closeBtn, lp)
        panel.addView(buttonRow)

        scrollView.addView(panel)

        chatParams = WindowManager.LayoutParams(
            (resources.displayMetrics.widthPixels * 0.86).toInt(),
            (resources.displayMetrics.heightPixels * 0.52).toInt(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        // 重点：聊天面板需要能输入，所以要移除 NOT_FOCUSABLE，否则键盘弹不出来
        chatParams!!.flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN

        chatPanel = panel
        windowManager.addView(scrollView, chatParams)
        chatPanel = panel
        // 记录 scrollView 以便关闭时移除
        chatScrollView = scrollView
    }

    private var chatScrollView: ScrollView? = null

    private fun closeChatPanel() {
        val view = chatScrollView
        if (view != null) {
            try {
                windowManager.removeView(view)
            } catch (e: Exception) {}
        }
        chatScrollView = null
        chatPanel = null
        isActing = false
        setImage(idleUri, animate = true)
    }

    private fun String.replaceLast(old: String, new: String): String {
        val idx = lastIndexOf(old)
        return if (idx == -1) this else substring(0, idx) + new + substring(idx + old.length)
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
                    put("content", "你是一个可爱的桌面宠物，用简短、温柔、口语化的中文回复，不超过30个字。")
                })
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", userText)
                })
            }

            val body = JSONObject().apply {
                put("model", model)
                put("messages", messages)
                put("temperature", 0.8)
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
        handler.removeCallbacksAndMessages(null)
        closeChatPanel()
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
