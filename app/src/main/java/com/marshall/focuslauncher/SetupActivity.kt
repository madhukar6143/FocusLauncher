package com.marshall.focuslauncher

import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.text.InputType
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

/**
 * Control panel. Reached from the Setup button on the home screen.
 * Handles: permissions, choosing timed apps + limits, choosing emergency apps,
 * setting/clearing this app as Home, and clean exit/uninstall.
 */
class SetupActivity : AppCompatActivity() {

    private lateinit var dpm: DevicePolicyManager
    private lateinit var admin: ComponentName
    private lateinit var root: LinearLayout

    /** Opens the gallery; on pick, copies the image into app storage as wallpaper. */
    private val pickWallpaper = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) saveWallpaperFromUri(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        admin = ComponentName(this, LockAdminReceiver::class.java)

        val scroll = ScrollView(this)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }
        scroll.addView(root)
        setContentView(scroll)
        build()
    }

    override fun onResume() { super.onResume(); build() }

    private fun build() {
        root.removeAllViews()
        head("FocusLauncher setup", 26f)

        // ---- permissions ----
        head("1. Permissions", 20f)
        btn("Grant usage access") { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
        btn("Grant overlay permission") {
            if (!Settings.canDrawOverlays(this))
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")))
            else toast("Already granted")
        }
        btn("Enable device admin (lock)") {
            if (!dpm.isAdminActive(admin))
                startActivity(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                    putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
                    putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                        "Lets FocusLauncher lock the screen when your session ends.")
                })
            else toast("Already active")
        }
        info("IMPORTANT: if the timer freezes/sticks, your phone is killing the background service. Tap below and set FocusLauncher to NOT optimized / Unrestricted.")
        btn("Fix battery optimization (stops freezing)") {
            try {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:$packageName")))
            } catch (e: Exception) {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }

        // ---- set as home ----
        head("2. Make this your Home screen", 20f)
        info("Tap below, choose FocusLauncher, and pick \"Always\". This is what makes it appear on unlock.")
        btn("Choose home app") {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        }

        // ---- wallpaper ----
        head("Wallpaper", 20f)
        info(if (Store.getWallpaperPath(this) == null)
            "Using the default gradient. Pick any photo for your home screen."
        else "Custom wallpaper set.")
        btn("Choose wallpaper") { pickWallpaper.launch("image/*") }
        if (Store.getWallpaperPath(this) != null) {
            btn("Reset to default wallpaper") {
                Store.setWallpaperPath(this, null); toast("Reset"); build()
            }
        }

        // ---- timed apps ----
        head("3. Timed apps (slide 1 choices)", 20f)
        info("Add apps you want to limit, with minutes each. You'll pick up to 3 of these per session.")
        Store.loadTimedConfig(this).forEach { a ->
            row("${a.label} — ${a.limitSeconds / 60} min", "Remove") {
                Store.saveTimedConfig(this,
                    Store.loadTimedConfig(this).filterNot { it.packageName == a.packageName })
                build()
            }
        }
        btn("+ Add timed app") { pickApp(timed = true) }

        // ---- emergency apps ----
        head("4. Emergency apps (slide 2, always allowed)", 20f)
        Store.loadEmergency(this).forEach { a ->
            row(a.label, "Remove") {
                Store.saveEmergency(this,
                    Store.loadEmergency(this).filterNot { it.packageName == a.packageName })
                build()
            }
        }
        btn("+ Add emergency app") { pickApp(timed = false) }

        // ---- status ----
        head("Status", 20f)
        info(statusText())

        // ---- EXIT / UNINSTALL ----
        head("Turn it off / uninstall", 20f)
        info("To stop using FocusLauncher and return your phone to normal:")
        btn("Step A: End current session") {
            Store.endSession(this); stopService(Intent(this, MonitorService::class.java))
            toast("Session ended"); build()
        }
        btn("Step B: Change Home back to normal") {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        }
        btn("Step C: Disable device admin") {
            startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
        }
        btn("Step D: Open app info to Uninstall") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName")))
        }
    }

    /** Simple app chooser dialog. */
    private fun pickApp(timed: Boolean) {
        val pm = packageManager
        val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(launch, 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .distinctBy { it.first }
            .filter { it.first != packageName }
            .sortedBy { it.second.lowercase() }

        val labels = apps.map { it.second }.toTypedArray()
        android.app.AlertDialog.Builder(this)
            .setTitle(if (timed) "Pick a timed app" else "Pick an emergency app")
            .setItems(labels) { _, which ->
                val (pkg, label) = apps[which]
                if (timed) askMinutes(pkg, label) else {
                    val cur = Store.loadEmergency(this)
                    if (cur.none { it.packageName == pkg })
                        Store.saveEmergency(this, cur + EmergencyApp(pkg, label))
                    build()
                }
            }.show()
    }

    private fun askMinutes(pkg: String, label: String) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "minutes (e.g. 5)"
        }
        android.app.AlertDialog.Builder(this)
            .setTitle("Limit for $label")
            .setView(input)
            .setPositiveButton("Add") { _, _ ->
                val mins = input.text.toString().toIntOrNull() ?: 5
                val cur = Store.loadTimedConfig(this).filterNot { it.packageName == pkg }
                Store.saveTimedConfig(this, cur + TimedApp(pkg, label, mins * 60))
                build()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun statusText(): String {
        val ops = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val usage = ops.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName
        ) == AppOpsManager.MODE_ALLOWED
        return buildString {
            append("Usage access: ").append(if (usage) "OK" else "needed").append("\n")
            append("Overlay: ").append(if (Settings.canDrawOverlays(this@SetupActivity)) "OK" else "needed").append("\n")
            append("Device admin: ").append(if (dpm.isAdminActive(admin)) "OK" else "needed").append("\n")
            append("Session active: ").append(if (Store.isSessionActive(this@SetupActivity)) "yes" else "no")
        }
    }

    // ---- tiny UI helpers ----
    private fun head(t: String, size: Float) = root.addView(TextView(this).apply {
        text = t; textSize = size; setPadding(0, 32, 0, 12)
    })
    private fun info(t: String) = root.addView(TextView(this).apply {
        text = t; alpha = 0.7f; setPadding(0, 0, 0, 8)
    })
    private fun btn(t: String, f: () -> Unit) = root.addView(Button(this).apply {
        text = t; setOnClickListener { f() }
    })
    private fun row(left: String, action: String, f: () -> Unit) {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        r.addView(TextView(this).apply {
            text = left; layoutParams = LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f); textSize = 16f
        })
        r.addView(Button(this).apply { text = action; setOnClickListener { f() } })
        root.addView(r)
    }
    /** Copy the chosen image into app-private storage and remember its path. */
    private fun saveWallpaperFromUri(uri: Uri) {
        try {
            val input = contentResolver.openInputStream(uri) ?: return
            val file = java.io.File(filesDir, "wallpaper.jpg")
            input.use { ins -> file.outputStream().use { outs -> ins.copyTo(outs) } }
            Store.setWallpaperPath(this, file.absolutePath)
            toast("Wallpaper set")
            build()
        } catch (e: Exception) {
            toast("Couldn't set wallpaper")
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
