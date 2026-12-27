package com.pet

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private val slots = listOf(
        "idle_uri" to "待机图",
        "walk_uri" to "走路图",
        "happy_uri" to "点击互动1(开心)",
        "shy_uri" to "点击互动2(害羞)",
        "surprise_uri" to "移动被点(惊讶)",
        "eat_uri" to "日常动作1(吃东西)",
        "sleep_uri" to "日常动作2(睡觉)",
        "work_uri" to "日常动作3(工作)",
        "angry_uri" to "生气图",
        "chat_uri" to "聊天专用静态图"
    )

    private fun registerPicker(key: String, label: String): () -> Unit {
        val launcher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri != null) {
                try {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (e: Exception) {}
                getSharedPreferences("pet", MODE_PRIVATE).edit().putString(key, uri.toString()).apply()
                Toast.makeText(this, label + " 已保存", Toast.LENGTH_SHORT).show()
            }
        }
        return { launcher.launch("image/*") }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scroll = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(60, 100, 60, 60)
        }
        scroll.addView(layout)

        val title = TextView(this).apply {
            text = "我的桌面宠物"
            textSize = 24f
        }
        layout.addView(title)

        for ((key, label) in slots) {
            val picker = registerPicker(key, label)
            val btn = Button(this).apply {
                text = "选择 $label"
                setOnClickListener { picker() }
            }
            layout.addView(btn)
        }

        val sp = getSharedPreferences("pet", MODE_PRIVATE)

        val etApiUrl = EditText(this).apply {
            hint = "AI接口地址"
            setText(sp.getString("ai_url", ""))
        }
        layout.addView(etApiUrl)

        val etApiKey = EditText(this).apply {
            hint = "API Key"
            setText(sp.getString("ai_key", ""))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        layout.addView(etApiKey)

        val etModel = EditText(this).apply {
            hint = "模型名"
            setText(sp.getString("ai_model", "deepseek-flash"))
        }
        layout.addView(etModel)

        val btnSaveAi = Button(this).apply {
            text = "保存 AI 设置"
            setOnClickListener {
                sp.edit()
                    .putString("ai_url", etApiUrl.text.toString().trim())
                    .putString("ai_key", etApiKey.text.toString().trim())
                    .putString("ai_model", etModel.text.toString().trim().ifEmpty { "deepseek-flash" })
                    .apply()
                Toast.makeText(this@MainActivity, "AI设置已保存", Toast.LENGTH_SHORT).show()
            }
        }
        layout.addView(btnSaveAi)

        val btnPerm = Button(this).apply {
            text = "开启悬浮窗权限"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
        }
        layout.addView(btnPerm)

        val btnStart = Button(this).apply {
            text = "启动桌宠"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    Toast.makeText(this@MainActivity, "请先开启悬浮窗权限", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                startService(Intent(this@MainActivity, PetService::class.java))
                Toast.makeText(this@MainActivity, "正在启动桌宠...", Toast.LENGTH_SHORT).show()
                moveTaskToBack(true)
            }
        }
        layout.addView(btnStart)

        val btnStop = Button(this).apply {
            text = "停止桌宠"
            setOnClickListener {
                stopService(Intent(this@MainActivity, PetService::class.java))
                Toast.makeText(this@MainActivity, "已停止", Toast.LENGTH_SHORT).show()
            }
        }
        layout.addView(btnStop)

        setContentView(scroll)
    }
}
