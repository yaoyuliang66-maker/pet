package com.pet

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private val slots = listOf(
        "idle_uri" to "待机图",
        "walk_uri" to "走路图",
        "happy_uri" to "点击互动1(开心)",
        "shy_uri" to "点击互动2(害羞)",
        "surprise_uri" to "被点(惊讶)",
        "eat_uri" to "日常动作1(吃东西)",
        "sleep_uri" to "日常动作2(睡觉)",
        "work_uri" to "日常动作3(工作)",
        "angry_uri" to "生气图",
        "chat_uri" to "聊天背景图",
        "look_uri" to "看屏幕动画"
    )

    private val sizes = listOf(80, 100, 120, 140)

    private fun cuteButton(textStr: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = textStr
            textSize = 14f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = 32f
                setColor(Color.parseColor("#F48FB1"))
            }
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 8, 0, 8) }
        }
    }

    private fun purpleButton(textStr: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = textStr
            textSize = 14f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = 32f
                setColor(Color.parseColor("#5E4B8B"))
            }
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 8, 0, 8) }
        }
    }

    private fun cuteInput(hintText: String, value: String, password: Boolean = false): EditText {
        return EditText(this).apply {
            hint = hintText
            setText(value)
            textSize = 14f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#B39DDB"))
            if (password) {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            background = GradientDrawable().apply {
                cornerRadius = 20f
                setColor(Color.parseColor("#2B223A"))
                setStroke(2, Color.parseColor("#7E57C2"))
            }
            setPadding(24, 16, 24, 16)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 10, 0, 10) }
        }
    }

    private fun sectionTitle(textStr: String): TextView {
        return TextView(this).apply {
            text = textStr
            textSize = 16f
            setTextColor(Color.parseColor("#F48FB1"))
            setPadding(0, 24, 0, 8)
        }
    }

    private fun saveLastSnapshot(sp: android.content.SharedPreferences, key: String, oldUri: String?) {
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
        if (oldUri != null) {
            sp.edit()
                .putString("last_$key", oldUri)
                .putString("last_${key}_time", now)
                .apply()
        }
    }

    private fun registerPicker(key: String, label: String): () -> Unit {
        val launcher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri != null) {
                try {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (e: Exception) {}
                val sp = getSharedPreferences("pet", MODE_PRIVATE)
                saveLastSnapshot(sp, key, sp.getString(key, null))
                sp.edit().putString(key, uri.toString()).apply()
                Toast.makeText(this, label + " 已保存", Toast.LENGTH_SHORT).show()
            }
        }
        return { launcher.launch("image/*") }
    }

    private val mediaProjectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            ScreenCaptureHolder.resultCode = result.resultCode
            ScreenCaptureHolder.data = result.data
            Toast.makeText(this, "屏幕授权成功，长按桌宠可反复看屏幕", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "屏幕授权已取消", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Color.parseColor("#14101E"))

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 80, 48, 80)
        }
        scroll.addView(layout)

        val title = TextView(this).apply {
            text = "桌 酱"
            textSize = 26f
            setTextColor(Color.parseColor("#F8BBD0"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 24)
        }
        layout.addView(title)

        val sp = getSharedPreferences("pet", MODE_PRIVATE)

        layout.addView(sectionTitle("基础设置"))

        val etName = cuteInput("给桌宠起个名字", sp.getString("pet_name", "大肥鱼") ?: "大肥鱼")
        layout.addView(etName)

        layout.addView(cuteButton("保存名字") {
            val name = etName.text.toString().trim().ifEmpty { "大肥鱼" }
            sp.edit().putString("pet_name", name).apply()
            Toast.makeText(this@MainActivity, "名字已保存：$name", Toast.LENGTH_SHORT).show()
        })

        val currentSize = sp.getInt("pet_size", 110)
        layout.addView(TextView(this).apply {
            text = "当前桌宠大小：${currentSize}dp"
            setTextColor(Color.parseColor("#D1C4E9"))
            setPadding(0, 12, 0, 4)
        })

        for (s in sizes) {
            layout.addView(purpleButton("设置大小 ${s}dp") {
                sp.edit().putInt("pet_size", s).apply()
                Toast.makeText(this@MainActivity, "大小已设为 ${s}dp，重启桌宠生效", Toast.LENGTH_SHORT).show()
            })
        }

        val moveSpeed = sp.getInt("move_speed", 10)
        layout.addView(TextView(this).apply {
            text = "当前走动速度：${moveSpeed}"
            setTextColor(Color.parseColor("#D1C4E9"))
            setPadding(0, 12, 0, 4)
        })

        for (speed in listOf(6, 10, 14, 18)) {
            layout.addView(purpleButton("设置走动速度 ${speed}") {
                sp.edit().putInt("move_speed", speed).apply()
                Toast.makeText(this@MainActivity, "速度已设为 ${speed}", Toast.LENGTH_SHORT).show()
            })
        }

        layout.addView(purpleButton("重置桌宠位置") {
            sp.edit().putInt("pet_x", 100).putInt("pet_y", 500).apply()
            Toast.makeText(this@MainActivity, "位置已重置，重启桌宠生效", Toast.LENGTH_SHORT).show()
        })

        layout.addView(sectionTitle("动作图片"))

        for ((key, label) in slots) {
            val picker = registerPicker(key, label)
            layout.addView(cuteButton("选择 $label") { picker() })
        }

        val advancedContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }

        advancedContainer.addView(sectionTitle("上次记录"))

        advancedContainer.addView(purpleButton("查看上次设置") {
            val sb = StringBuilder()
            for ((key, label) in slots) {
                val uri = sp.getString("last_$key", null)
                val time = sp.getString("last_${key}_time", "无") ?: "无"
                val shortUri = if (uri != null) uri.substringAfterLast("/").take(30) else "未选择"
                sb.append("$label：$shortUri（$time）\n")
            }
            AlertDialog.Builder(this@MainActivity)
                .setTitle("上次选图记录")
                .setMessage(sb.toString())
                .setPositiveButton("知道了", null)
                .show()
        })

        advancedContainer.addView(purpleButton("应用上次设置") {
            val editor = sp.edit()
            var count = 0
            for ((key, _) in slots) {
                val lastUri = sp.getString("last_$key", null)
                if (lastUri != null) {
                    editor.putString(key, lastUri)
                    count++
                }
            }
            editor.apply()
            Toast.makeText(this@MainActivity, "已恢复 $count 个上次选图", Toast.LENGTH_SHORT).show()
        })

        advancedContainer.addView(sectionTitle("AI 设置"))

        val etApiUrl = cuteInput("AI接口地址", sp.getString("ai_url", "") ?: "")
        advancedContainer.addView(etApiUrl)

        val etApiKey = cuteInput("API Key", sp.getString("ai_key", "") ?: "", true)
        advancedContainer.addView(etApiKey)

        val etModel = cuteInput("模型名", sp.getString("ai_model", "deepseek-flash") ?: "deepseek-flash")
        advancedContainer.addView(etModel)

        advancedContainer.addView(cuteButton("保存 AI 设置") {
            sp.edit()
                .putString("ai_url", etApiUrl.text.toString().trim())
                .putString("ai_key", etApiKey.text.toString().trim())
                .putString("ai_model", etModel.text.toString().trim().ifEmpty { "deepseek-flash" })
                .apply()
            Toast.makeText(this@MainActivity, "AI设置已保存", Toast.LENGTH_SHORT).show()
        })

        advancedContainer.addView(cuteButton("清空聊天记录") {
            sp.edit().putString("chat_history", "").apply()
            Toast.makeText(this@MainActivity, "聊天记录已清空", Toast.LENGTH_SHORT).show()
        })

        advancedContainer.addView(sectionTitle("权限与启动"))

        advancedContainer.addView(purpleButton("开启屏幕捕获授权（只需一次）") {
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjectionLauncher.launch(mgr.createScreenCaptureIntent())
        })

        advancedContainer.addView(purpleButton("开启悬浮窗权限") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        })

        advancedContainer.addView(cuteButton("启动桌宠") {
            if (!Settings.canDrawOverlays(this@MainActivity)) {
                Toast.makeText(this@MainActivity, "请先开启悬浮窗权限", Toast.LENGTH_SHORT).show()
                return@cuteButton
            }
            startService(Intent(this@MainActivity, PetService::class.java))
            Toast.makeText(this@MainActivity, "正在启动桌宠...", Toast.LENGTH_SHORT).show()
            moveTaskToBack(true)
        })

        advancedContainer.addView(purpleButton("停止桌宠") {
            stopService(Intent(this@MainActivity, PetService::class.java))
            Toast.makeText(this@MainActivity, "已停止", Toast.LENGTH_SHORT).show()
        })

        val toggleBtn = purpleButton("展开高级设置 ▼") {
            if (advancedContainer.visibility == View.GONE) {
                advancedContainer.visibility = View.VISIBLE
                text = "收起高级设置 ▲"
            } else {
                advancedContainer.visibility = View.GONE
                text = "展开高级设置 ▼"
            }
        }
        layout.addView(toggleBtn)
        layout.addView(advancedContainer)

        setContentView(scroll)
    }
}

object ScreenCaptureHolder {
    var resultCode: Int = 0
    var data: Intent? = null
}
