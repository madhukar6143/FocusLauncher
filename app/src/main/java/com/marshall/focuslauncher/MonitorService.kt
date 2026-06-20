package com.marshall.focuslauncher

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.admin.DevicePolicyManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock

/**
 * Polls frequently (every 500ms) but measures REAL elapsed time rather than
 * counting ticks. This means even if the system throttles or delays our polling,
 * the timer stays accurate to wall-clock seconds (fixes "1 min takes longer" and
 * "stuck at 27s"). State is persisted every cycle so a service restart resumes
 * correctly instead of freezing.
 */
class MonitorService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private val channelId = "focuslauncher_monitor"
    private val selfPkg by lazy { packageName }

    private var sessionStartMs: Long = 0L   // wall-clock (System.currentTimeMillis) at session start

    private val tick = object : Runnable {
        override fun run() {
            try { checkOnce() } catch (_: Exception) {}
            handler.postDelayed(this, 500L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(9, buildNotification("Focus session running"))
        handler.removeCallbacks(tick)
        if (sessionStartMs == 0L) sessionStartMs = System.currentTimeMillis()
        handler.post(tick)
        return START_STICKY
    }

    private fun checkOnce() {
        if (!Store.isSessionActive(this)) {
            sessionStartMs = 0L
            Store.setDebug(this, "session not active")
            return
        }
        if (sessionStartMs == 0L) sessionStartMs = System.currentTimeMillis()

        val timed = Store.loadSessionTimed(this)
        // Ask Android how long each timed app was actually foreground since session start.
        val usage = foregroundMsSince(sessionStartMs, timed.map { it.packageName }.toSet())

        var anyChanged = false
        var newlyBlocked: TimedApp? = null
        timed.forEach { app ->
            if (app.blocked) return@forEach
            val usedSec = ((usage.totals[app.packageName] ?: 0L) / 1000L).toInt()
            if (usedSec != app.usedSeconds) { app.usedSeconds = usedSec; anyChanged = true }
            if (app.usedSeconds >= app.limitSeconds) {
                app.blocked = true; anyChanged = true; newlyBlocked = app
            }
        }
        if (anyChanged) Store.saveSessionTimed(this, timed)

        // foregroundPkg() reads null/launcher most cycles on this device, so fall back
        // to the app Android still has open per the usage events.
        val current = foregroundPkg() ?: usage.openNow
        val usedStr = timed.joinToString(", ") { "${it.label}=${it.usedSeconds}s" }
        Store.setDebug(this, "fg=${current ?: "null"} | $usedStr")

        // An app just hit its limit: throw out NOW. Don't depend on the flaky reading —
        // the usage math already proved it's over, and that's enough to enforce.
        if (newlyBlocked != null) {
            block("${newlyBlocked!!.label} time is up")
            if (timed.all { it.blocked }) lockAndReset()
            return
        }

        // Blocking logic based on what's in front right now.
        if (current == null || current == selfPkg ||
            current.startsWith("com.android.systemui")) return
        if (Store.loadEmergency(this).any { it.packageName == current }) return

        val match = timed.firstOrNull { it.packageName == current }
        if (match == null) { block("This app isn't in your session"); return }
        if (match.blocked) {
            block("${match.label} time is up")
            if (timed.all { it.blocked }) lockAndReset()
            return
        }
        updateNotification(timed)
    }

    /** Per-package foreground ms since session start, plus the app still open now. */
    private data class Usage(val totals: Map<String, Long>, val openNow: String?)

    /**
     * Returns, for each package in [pkgs], the total milliseconds it was in the
     * foreground between [startMs] and now, using Android's own usage events.
     * Pairs RESUMED/PAUSED (and MOVE_TO_FOREGROUND/BACKGROUND) events per package.
     * [Usage.openNow] is the timed app that currently has an unclosed RESUMED, if any.
     */
    private fun foregroundMsSince(startMs: Long, pkgs: Set<String>): Usage {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val totals = HashMap<String, Long>()
        val openSince = HashMap<String, Long>()
        val events = usm.queryEvents(startMs, now)
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val pkg = e.packageName ?: continue
            if (pkg !in pkgs) continue
            when (e.eventType) {
                UsageEvents.Event.MOVE_TO_FOREGROUND, UsageEvents.Event.ACTIVITY_RESUMED -> {
                    openSince[pkg] = e.timeStamp
                }
                UsageEvents.Event.MOVE_TO_BACKGROUND, UsageEvents.Event.ACTIVITY_PAUSED -> {
                    val s = openSince.remove(pkg)
                    if (s != null) totals[pkg] = (totals[pkg] ?: 0L) + (e.timeStamp - s)
                }
            }
        }
        // App(s) still open right now (no closing event yet): count up to 'now'. The
        // one with the latest RESUMED is what's actually in front.
        var openNow: String? = null
        var openNowTs = 0L
        openSince.forEach { (pkg, s) ->
            totals[pkg] = (totals[pkg] ?: 0L) + (now - s)
            if (s >= openNowTs) { openNowTs = s; openNow = pkg }
        }
        return Usage(totals, openNow)
    }

    private fun foregroundPkg(): String? {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        // Wider window (15s) so we don't miss the last foreground event if polling lagged.
        val events = usm.queryEvents(now - 15_000, now)
        val e = UsageEvents.Event()
        var pkg: String? = null
        var lastTime = 0L
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND ||
                e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                if (e.timeStamp >= lastTime) { lastTime = e.timeStamp; pkg = e.packageName }
            }
        }
        return pkg
    }

    private fun block(reason: String) {
        startActivity(Intent(this, BlockActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)
            putExtra("reason", reason)
        })
    }

    private fun lockAndReset() {
        Store.endSession(this)
        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val admin = ComponentName(this, LockAdminReceiver::class.java)
        if (dpm.isAdminActive(admin)) dpm.lockNow()
        stopSelf()
    }

    private fun updateNotification(apps: List<TimedApp>) {
        val text = apps.joinToString("  •  ") {
            val left = (it.limitSeconds - it.usedSeconds).coerceAtLeast(0)
            if (it.blocked) "${it.label}: done"
            else "${it.label}: ${left / 60}:${"%02d".format(left % 60)}"
        }
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
            .notify(9, buildNotification(text))
    }

    private fun buildNotification(text: String): Notification {
        val mgr = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            mgr.createNotificationChannel(
                NotificationChannel(channelId, "Focus monitor",
                    NotificationManager.IMPORTANCE_LOW))
        }
        return Notification.Builder(this, channelId)
            .setContentTitle("FocusLauncher")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        super.onDestroy()
    }
}
