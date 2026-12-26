package com.pet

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
    private var happyUri: String? = null
    private var shyUri: String? = null
    private var angryUri: String? = null
    private var eatUri: String? = null
    private var sleepUri: String? = null

    private val replies = listOf(
        "干嘛呀～", "今天也要开心哦", "摸摸我～", "我在这儿呢！", "你终于理我啦", "嘿嘿，你好呀",
        "别戳啦～", "再戳我要生气啦", "你吃饭了吗？", "工作辛苦啦～", "要不要休息一下？"
    )

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        loadUris()
        addPetView()
    }

    private fun loadUris() {
        val sp = getSharedPreferences("pet", MODE_PRIVATE)
        idleUri = sp.getString("idle_uri", null)
        happyUri = sp.getString("happy_uri", null)
        shyUri = sp.getString("shy_uri", null)
        angryUri = sp.getString("angry_uri", null)
        eatUri = sp.getString("eat_uri", null)
        sleepUri = sp.getString("sleep_uri", null)
    }

    private fun setImage(uri: String?) {
        val target = uri ?: idleUri
        if (target != null) {
            try {
                petView.setImageURI(Uri.parse(target))
                return
            } catch (e: Exception) {}
        }
        petView.setImageResource(android.R.drawable.ic_menu_compass)
    }

    private fun addPetView() {
        petView = GifImageView(this)
        setImage(idleUri)

        val size = (180 * resources.displayMetrics.density).toInt()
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
                    if (abs(dx) > 10 || abs(dy) > 10) isDragging = true
                    params.x = initialX + dx.toInt()
                    params.y = initialY + dy.toInt()
                    windowManager.updateViewLayout(petView, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) onPetClicked()
                    true
                }
                else -> false
            }
        }

        try {
            windowManager.addView(petView, params)
            Toast.makeText(this, "桌宠已启动", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "启动失败: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun onPetClicked() {
        val candidates = listOfNotNull(happyUri, shyUri, angryUri, eatUri)
        if (candidates.isNotEmpty()) setImage(candidates.random())

        Toast.makeText(this, replies.random(), Toast.LENGTH_SHORT).show()
        petView.postDelayed({ setImage(idleUri) }, 2000)

        showChatDialog()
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
                val text = input.text.toString().trim()
                if (text.isNotBlank()) handleUserMessage(text)
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun handleUserMessage(text: String) {
        val lower = text.lowercase()

        val keywordGif: String? = when {
            listOf("吃", "饭", "饿", "零食").any { it in lower } -> eatUri
            listOf("睡", "困", "晚安").any { it in lower } -> sleepUri
            listOf("笨", "丑", "讨厌", "坏").any { it in lower } -> angryUri
            listOf("喜欢", "可爱", "好看", "乖", "摸摸").any { it in lower } -> shyUri
            listOf("开心", "你好", "嗨").any { it in lower } -> happyUri
            else -> null
        }

        if (keywordGif != null) {
            setImage(keywordGif)
            petView.postDelayed({ setImage(idleUri) }, 2500)
        }

        val sp = getSharedPreferences("pet", MODE_PRIVATE)
        val aiUrl = sp.getString("ai_url", "")?.trim().orEmpty()
        val aiKey = sp.getString("ai_key", "")?.trim().orEmpty()
        val aiModel = sp.getString("ai_model", "deepseek-chat")?.trim().orEmpty()

        if (aiUrl.isNotEmpty() && aiKey.isNotEmpty()) {
            Toast.makeText(this, "桌宠正在思考...", Toast.LENGTH_SHORT).show()
            thread {
                val reply = callAI(aiUrl, aiKey, aiModel, text)
                petView.post {
                    Toast.makeText(this, "桌宠：$reply", Toast.LENGTH_LONG).show()
                }
            }
        } else {
            val reply = localReply(lower)
            Toast.makeText(this, "桌宠：$reply", Toast.LENGTH_SHORT).show()
        }
    }

    private fun localReply(lower: String): String = when {
        listOf("吃", "饭", "饿", "零食").any { it in lower } -> "有好吃的吗？我也要吃！"
        listOf("睡", "困", "晚安").any { it in lower } -> "晚安……我先趴一会儿～"
        listOf("笨", "丑", "讨厌", "坏").any { it in lower } -> "哼！不理你了！"
        listOf("喜欢", "可爱", "好看", "乖", "摸摸").any { it in lower } -> "嘿嘿，好害羞呀～"
        listOf("开心", "你好", "嗨").any { it in lower } -> "你开心我就开心呀！"
        else -> replies.random()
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
        if (::petView.isInitialized) {
            windowManager.removeView(petView)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
