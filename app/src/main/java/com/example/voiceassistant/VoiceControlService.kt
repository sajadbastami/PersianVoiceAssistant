package com.example.voiceassistant

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Path
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import androidx.core.content.ContextCompat
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

class VoiceControlService : AccessibilityService(), RecognitionListener {

    private var model: Model? = null
    private var speechService: SpeechService? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    private val appAliases = mapOf(
        "اینستا" to "instagram",
        "اینستاگرام" to "instagram",
        "تلگرام" to "telegram",
        "واتساپ" to "whatsapp",
        "واتس اپ" to "whatsapp",
        "دوربین" to "camera",
        "تنظیمات" to "settings",
        "گالری" to "gallery",
        "ساعت" to "clock",
        "ماشین حساب" to "calculator",
        "مخاطبین" to "contacts",
        "تقویم" to "calendar",
        "کروم" to "chrome",
        "یوتیوب" to "youtube",
        "روبیکا" to "rubika",
        "ایتا" to "eitaa",
        "بله" to "bale",
        "شاد" to "shad",
        "اسنپ" to "snapp"
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        showToast("در حال آماده‌سازی مدل صوتی آفلاین...")
        initOfflineModel()
    }

    private fun initOfflineModel() {
        executor.execute {
            try {
                val targetDir = File(filesDir, "model-fa")
                val markerFile = File(targetDir, ".ready_v2")
                if (!markerFile.exists()) {
                    if (targetDir.exists()) targetDir.deleteRecursively()
                    copyAssetFolder("model-fa", targetDir)
                    markerFile.createNewFile()
                }
                model = Model(targetDir.absolutePath)
                mainHandler.post {
                    startListening()
                    showToast("دستیار صوتی آفلاین آماده است")
                }
            } catch (e: Exception) {
                e.printStackTrace()
                mainHandler.post {
                    showToast("خطا در بارگذاری مدل صوتی: ${e.message}")
                }
            }
        }
    }

    private fun copyAssetFolder(assetPath: String, targetDir: File) {
        val list = assets.list(assetPath) ?: return
        if (list.isEmpty()) {
            targetDir.parentFile?.mkdirs()
            assets.open(assetPath).use { input ->
                FileOutputStream(targetDir).use { output ->
                    input.copyTo(output)
                }
            }
        } else {
            targetDir.mkdirs()
            for (item in list) {
                copyAssetFolder("$assetPath/$item", File(targetDir, item))
            }
        }
    }

    private fun startListening() {
        try {
            val loadedModel = model ?: return
            speechService?.stop()
            speechService?.shutdown()
            val recognizer = Recognizer(loadedModel, 16000.0f)
            speechService = SpeechService(recognizer, 16000.0f)
            speechService?.startListening(this)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onPartialResult(hypothesis: String?) {}

    override fun onResult(hypothesis: String?) {
        if (hypothesis.isNullOrBlank()) return
        try {
            val text = JSONObject(hypothesis).optString("text", "").trim()
            if (text.isNotEmpty()) {
                mainHandler.post { handleCommand(text) }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onFinalResult(hypothesis: String?) {
        onResult(hypothesis)
    }

    override fun onError(exception: Exception?) {
        mainHandler.postDelayed({ startListening() }, 1500)
    }

    override fun onTimeout() {
        startListening()
    }

    private fun handleCommand(rawText: String) {
        val text = normalizePersian(rawText)

        when {
            // جهت‌ها و اسکرول
            text == "راست" || text.contains("برو راست") -> performSwipe(SwipeDir.RIGHT)
            text == "چپ" || text.contains("برو چپ") -> performSwipe(SwipeDir.LEFT)
            text == "بالا" || text.contains("برو بالا") -> performSwipe(SwipeDir.DOWN)
            text == "پایین" || text.contains("برو پایین") -> performSwipe(SwipeDir.UP)

            // ناوبری سیستم
            text.contains("خانه") || text.contains("صفحه اصلی") -> performGlobalAction(GLOBAL_ACTION_HOME)
            text.contains("عقب") || text.contains("برگرد") -> performGlobalAction(GLOBAL_ACTION_BACK)
            text.contains("اعلان") || text.contains("نوتیفیکیشن") -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            text.contains("برنامه های اخیر") || text.contains("اخیر") -> performGlobalAction(GLOBAL_ACTION_RECENTS)
            text.contains("اسکرین شات") || text.contains("عکس از صفحه") -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
                }
            }

            // سخت‌افزار (چراغ‌قوه و صدا)
            text.contains("چراغ قوه روشن") || text.contains("چراغ روشن") -> setFlashlight(true)
            text.contains("چراغ قوه خاموش") || text.contains("چراغ خاموش") -> setFlashlight(false)
            text.contains("صدا زیاد") || text.contains("صدا را زیاد") -> adjustVolume(AudioManager.ADJUST_RAISE)
            text.contains("صدا کم") || text.contains("صدا را کم") -> adjustVolume(AudioManager.ADJUST_LOWER)
            text.contains("بی صدا") || text.contains("ساکت") -> adjustVolume(AudioManager.ADJUST_MUTE)

            // کلیک روی هر دکمه در صفحه (مثلاً: روی ارسال بزن)
            text.startsWith("روی ") && text.endsWith(" بزن") -> {
                val target = text.removePrefix("روی ").removeSuffix(" بزن").trim()
                if (!clickNodeByText(target)) {
                    showToast("گزینه «$target» روی صفحه پیدا نشد")
                }
            }
            text.startsWith("بزن روی ") -> {
                val target = text.removePrefix("بزن روی ").trim()
                if (!clickNodeByText(target)) {
                    showToast("گزینه «$target» روی صفحه پیدا نشد")
                }
            }

            // تماس صوتی با مخاطب (مثلاً: زنگ بزن به علی)
            text.contains("زنگ بزن به ") || text.contains("تماس با ") -> {
                val name = text
                    .substringAfter("زنگ بزن به ", text.substringAfter("تماس با ", ""))
                    .trim()
                if (name.isNotEmpty()) callContactByName(name)
            }

            // پیامک به مخاطب (مثلاً: پیام بده به مریم سلام خوبی)
            text.contains("پیام بده به ") -> {
                val rest = text.substringAfter("پیام بده به ").trim()
                val parts = rest.split(" ", limit = 2)
                val name = parts.getOrNull(0) ?: ""
                val body = parts.getOrNull(1) ?: ""
                if (name.isNotEmpty()) smsContactByName(name, body)
            }

            // باز کردن برنامه پیام‌ها
            text.contains("پیام ها") || text.contains("پیامها") -> {
                val intent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_APP_MESSAGING)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                startActivity(intent)
            }

            // باز کردن هر اپلیکیشنی (مثلاً: تلگرام را باز کن / باز کن دوربین)
            text.contains("باز کن") -> {
                val appName = text
                    .replace("را باز کن", "")
                    .replace("رو باز کن", "")
                    .replace("باز کن", "")
                    .trim()
                if (appName.isNotEmpty()) openAppByName(appName)
            }
        }
    }

    private fun normalizePersian(input: String): String {
        return input
            .replace('ي', 'ی')
            .replace('ك', 'ک')
            .replace('‌', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private enum class SwipeDir { LEFT, RIGHT, UP, DOWN }

    private fun performSwipe(dir: SwipeDir) {
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()
        val path = Path()

        when (dir) {
            SwipeDir.RIGHT -> { path.moveTo(w * 0.2f, h * 0.5f); path.lineTo(w * 0.8f, h * 0.5f) }
            SwipeDir.LEFT -> { path.moveTo(w * 0.8f, h * 0.5f); path.lineTo(w * 0.2f, h * 0.5f) }
            SwipeDir.UP -> { path.moveTo(w * 0.5f, h * 0.75f); path.lineTo(w * 0.5f, h * 0.25f) }
            SwipeDir.DOWN -> { path.moveTo(w * 0.5f, h * 0.25f); path.lineTo(w * 0.5f, h * 0.75f) }
        }

        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 280))
            .build()
        dispatchGesture(gesture, null, null)
    }

    private fun clickNodeByText(query: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val normalizedQuery = normalizePersian(query).lowercase()
        val match = findNodeRecursive(root, normalizedQuery) ?: return false

        var current: AccessibilityNodeInfo? = match
        while (current != null) {
            if (current.isClickable) {
                return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            current = current.parent
        }
        return false
    }

    private fun findNodeRecursive(node: AccessibilityNodeInfo, query: String): AccessibilityNodeInfo? {
        val nodeText = normalizePersian(node.text?.toString() ?: "").lowercase()
        val descText = normalizePersian(node.contentDescription?.toString() ?: "").lowercase()
        if (nodeText.contains(query) || descText.contains(query)) {
            return node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findNodeRecursive(child, query)
            if (found != null) return found
        }
        return null
    }

    private fun openAppByName(spokenName: String) {
        val query = normalizePersian(spokenName).lowercase()
        val alias = appAliases[query]

        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = packageManager.queryIntentActivities(launcherIntent, 0)

        for (info in apps) {
            val label = normalizePersian(info.loadLabel(packageManager).toString()).lowercase()
            val pkg = info.activityInfo.packageName.lowercase()
            if (label.contains(query) || (alias != null && (pkg.contains(alias) || label.contains(alias)))) {
                val launch = packageManager.getLaunchIntentForPackage(info.activityInfo.packageName)
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(launch)
                    return
                }
            }
        }
        showToast("برنامه «$spokenName» پیدا نشد")
    }

    private fun findPhoneNumber(contactName: String): String? {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            showToast("مجوز مخاطبین داده نشده است")
            return null
        }
        val query = normalizePersian(contactName).lowercase()
        contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            null, null, null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val name = normalizePersian(cursor.getString(0) ?: "").lowercase()
                val number = cursor.getString(1) ?: ""
                if (name.contains(query) && number.isNotBlank()) {
                    return number
                }
            }
        }
        return null
    }

    private fun callContactByName(name: String) {
        val number = findPhoneNumber(name)
        if (number == null) {
            showToast("مخاطب «$name» پیدا نشد")
            return
        }
        val hasCallPerm = ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        val action = if (hasCallPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val intent = Intent(action, Uri.parse("tel:$number")).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(intent)
    }

    private fun smsContactByName(name: String, body: String) {
        val number = findPhoneNumber(name) ?: ""
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("smsto:$number")
            putExtra("sms_body", body)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(intent)
    }

    private fun setFlashlight(enable: Boolean) {
        try {
            val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull() ?: return
            cm.setTorchMode(cameraId, enable)
        } catch (e: Exception) {
            showToast("خطا در کنترل چراغ‌قوه")
        }
    }

    private fun adjustVolume(direction: Int) {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
    }

    private fun showToast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        speechService?.stop()
        speechService?.shutdown()
        model?.close()
    }
}
