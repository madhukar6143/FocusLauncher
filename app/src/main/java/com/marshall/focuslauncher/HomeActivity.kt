package com.marshall.focuslauncher

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.fragment.app.Fragment
import androidx.viewpager2.widget.ViewPager2

/**
 * The home screen. Because this app is the HOME launcher, this shows on every
 * unlock and when Home is pressed.
 *
 * Two slides:
 *   Slide 0 — "Choose your apps": before a session, shows configured timed apps to pick
 *             (up to 3). After choosing, shows ONLY those icons to launch.
 *   Slide 1 — "Emergency": always-allowed apps, launchable anytime.
 *
 * When all chosen timed apps are used up, MonitorService locks the phone and ends the
 * session, so the next unlock starts fresh at the chooser again.
 */
class HomeActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)

        val pager = findViewById<ViewPager2>(R.id.pager)
        pager.adapter = object : FragmentStateAdapter(this) {
            override fun getItemCount() = 2
            override fun createFragment(position: Int): Fragment =
                if (position == 0) AppsFragment() else EmergencyFragment()
        }

        // Make sure the monitor service is running if a session is active.
        if (Store.isSessionActive(this)) ensureService()

        findViewById<Button>(R.id.setupBtn).setOnClickListener {
            startActivity(Intent(this, SetupActivity::class.java))
        }
        findViewById<TextView>(R.id.slideHintApps).setOnClickListener { pager.currentItem = 0 }
        findViewById<TextView>(R.id.slideHintEmerg).setOnClickListener { pager.currentItem = 1 }

        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                findViewById<TextView>(R.id.slideHintApps).alpha = if (position == 0) 1f else 0.4f
                findViewById<TextView>(R.id.slideHintEmerg).alpha = if (position == 1) 1f else 0.4f
            }
        })

        loadWallpaper()
    }

    override fun onResume() {
        super.onResume()
        loadWallpaper()   // refresh if the user changed it in Setup
        startDebugRefresh()
    }

    override fun onPause() {
        super.onPause()
        debugHandler.removeCallbacksAndMessages(null)
    }

    private val debugHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private fun startDebugRefresh() {
        debugHandler.removeCallbacksAndMessages(null)
        val r = object : Runnable {
            override fun run() {
                findViewById<TextView>(R.id.debugText)?.text = Store.getDebug(this@HomeActivity)
                debugHandler.postDelayed(this, 1000L)
            }
        }
        debugHandler.post(r)
    }

    /** Loads a user-picked wallpaper from storage, or leaves the default gradient. */
    private fun loadWallpaper() {
        val iv = findViewById<ImageView>(R.id.wallpaper) ?: return
        val path = Store.getWallpaperPath(this)
        if (path == null) {
            iv.setImageResource(R.drawable.default_wallpaper)
            return
        }
        try {
            val bmp = android.graphics.BitmapFactory.decodeFile(path)
            if (bmp != null) iv.setImageBitmap(bmp)
            else iv.setImageResource(R.drawable.default_wallpaper)
        } catch (_: Exception) {
            iv.setImageResource(R.drawable.default_wallpaper)
        }
    }

    // Pressing Home/back shouldn't escape to another launcher; just stay here.
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { /* stay on home */ }

    private fun ensureService() {
        val i = Intent(this, MonitorService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(i)
        else startService(i)
    }

    companion object {
        fun launchApp(ctx: Context, pkg: String) {
            val i = ctx.packageManager.getLaunchIntentForPackage(pkg)
            if (i != null) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(i)
            } else {
                Toast.makeText(ctx, "Can't open app", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
