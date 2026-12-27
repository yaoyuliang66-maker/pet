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
        "surprise_uri" to "移动被点(惊讶)",
        "eat_uri" to "日常动作1(吃东西)",
        "sleep_uri" to "日常动作2(睡觉)",
        "work_uri" to "日常动作3(工作)",
        "angry_uri" to "生气图",
        "chat_uri" to "聊天背景图"
    )

    private fun cuteButton(textStr: String, onClick: () -> Unit): Button {
        return Button(this).apply {
            text = textStr
            textSize = 14f
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                cornerRadius = 28f
                setColor(Color.parseColor("#7EC8E3"))
            }
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 10, 0, 10) }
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
        scroll.setBackgroundColor(Color.parseColor("#EAF6FF"))

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(56, 100, 56, 60)
        }
        scroll.addView(layout)

        val title = TextView(this).apply {
            text = "🐟 桌酱 🐟"
            textSize = 24f
            setTextColor(Color.parseColor("#3B82A6"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 24)
        }
        layout.addView(title)

        val sp = getSharedPreferences("pet", MODE_PRIVATE)

        val etName = EditText(this).apply {
            hint = "给桌宠起个名字"
            setText(sp.getString("pet_name", "大肥鱼"))
            setTextColor(Color.parseColor("#2C5D73"))
            setHintTextColor(Color.parseColor("#8FC1D4"))
            background = GradientDrawable().apply {
                cornerRadius = 18f
                setColor(Color.WHITE)
                setStroke(2, Color.parseColor("#A8D8EA"))
            }
            setPadding(24, 16, 24, 16)
        }
        layout.addView(etName)

        layout.addView(cuteButton("保存名字") {
            val name = etName.text.toString().trim().ifEmpty { "大肥鱼" }
            sp.edit().putString("pet_name", name).apply()
            Toast.makeText(this@MainActivity, "名字已保存：$name", Toast.LENGTH_SHORT).show()
        })

        for ((key, label) in slots) {
            val picker = registerPicker(key, label)
            layout.addView(cuteButton("选择 $label") { picker() })
        }

        layout.addView(cuteButton("查看上次设置") {
            val sb = StringBuilder()
            for ((key, label) in slots) {
                val uri = sp.getString("last_$key", null)
                val time = sp.getString("last_${key}_time", "无")
                val shortUri = if (uri != null) uri.substringAfterLast("/").take(30) else "未选择"
                sb.append("$label：$shortUri（$time）\n")
            }
            AlertDialog.Builder(this@MainActivity)
                .setTitle("上次选图记录")
                .setMessage(sb.toString())
                .setPositiveButton("知道了", null)
                .show()
        })

        layout.addView(cuteButton("应用上次设置") {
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

        val etApiUrl = EditText(this).apply {
            hint = "AI接口地址"
            setText(sp.getString("ai_url", ""))
            setTextColor(Color.parseColor("#2C5D73"))
            setHintTextColor(Color.parseColor("#8FC1D4"))
            background = GradientDrawable().apply {
                cornerRadius = 18f
                setColor(Color.WHITE)
                setStroke(2, Color.parseColor("#A8D8EA"))
            }
            setPadding(24, 16, 24, 16)
        }
        layout.addView(etApiUrl)

        val etApiKey = EditText(this).apply {
            hint = "API Key"
            setText(sp.getString("ai_key", ""))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setTextColor(Color.parseColor("#2C5D73"))
            setHintTextColor(Color.parseColor("#8FC1D4"))
            background = GradientDrawable().apply {
                cornerRadius = 18f
                setColor(Color.WHITE)
                setStroke(2, Color.parseColor("#A8D8EA"))
            }
            setPadding(24, 16, 24, 16)
        }
        layout.addView(etApiKey)

        val etModel = EditText(this).apply {
            hint = "模型名"
            setText(sp.getString("ai_model", "deepseek-flash"))
            setTextColor(Color.parseColor("#2C5D73"))
            setHintTextColor(Color.parseColor("#8FC1D4"))
            background = GradientDrawable().apply {
                cornerRadius = 18f
                setColor(Color.WHITE)
                setStroke(2, Color.parseColor("#A8D8EA"))
            }
            setPadding(24, 16, 24, 16)
        }
        layout.addView(etModel)

        layout.addView(cuteButton("保存 AI 设置") {
            sp.edit()
                .putString("ai_url", etApiUrl.text.toString().trim())
                .putString("ai_key", etApiKey.text.toString().trim())
                .putString("ai_model", etModel.text.toString().trim().ifEmpty { "deepseek-flash" })
                .apply()
            Toast.makeText(this@MainActivity, "AI设置已保存", Toast.LENGTH_SHORT).show()
        })

        layout.addView(cuteButton("开启屏幕捕获授权（只需一次）") {
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjectionLauncher.launch(mgr.createScreenCaptureIntent())
        })

        layout.addView(cuteButton("开启悬浮窗权限") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        })

        layout.addView(cuteButton("启动桌宠") {
            if (!Settings.canDrawOverlays(this@MainActivity)) {
                Toast.makeText(this@MainActivity, "请先开启悬浮窗权限", Toast.LENGTH_SHORT).show()
                return@cuteButton
            }
            startService(Intent(this@MainActivity, PetService::class.java))
            Toast.makeText(this@MainActivity, "正在启动桌宠...", Toast.LENGTH_SHORT).show()
            moveTaskToBack(true)
        })

        layout.addView(cuteButton("停止桌宠") {
            stopService(Intent(this@MainActivity, PetService::class.java))
            Toast.makeText(this@MainActivity, "已停止", Toast.LENGTH_SHORT).show()
        })

        setContentView(scroll)
    }
}

object ScreenCaptureHolder {
    var resultCode: Int = 0
    var data: Intent? = null
}
