package com.marshall.focuslauncher

import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.fragment.app.Fragment

/**
 * Slide 1.
 * - No active session: show configured timed apps as checkable rows; pick up to 3,
 *   tap "Start" -> session begins, list collapses to just those launchable icons.
 * - Active session: show only the chosen apps as big launch buttons with time left.
 */
class AppsFragment : Fragment() {

    private lateinit var container: LinearLayout

    override fun onCreateView(
        inflater: LayoutInflater, parent: ViewGroup?, s: Bundle?
    ): View {
        val scroll = ScrollView(requireContext())
        container = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 64, 48, 48)
        }
        scroll.addView(container)
        return scroll
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        container.removeAllViews()
        val ctx = requireContext()

        val title = TextView(ctx).apply {
            text = if (Store.isSessionActive(ctx)) "Your apps" else "Choose your apps"
            textSize = 26f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, 0, 0, 8)
        }
        container.addView(title)

        if (Store.isSessionActive(ctx)) {
            renderSession()
        } else {
            renderChooser()
        }
    }

    /** Pre-session: checkboxes to pick up to 3 + Start button. */
    private fun renderChooser() {
        val ctx = requireContext()
        val cfg = Store.loadTimedConfig(ctx)
        if (cfg.isEmpty()) {
            container.addView(TextView(ctx).apply {
                text = "No apps configured yet. Tap Setup below to add timed apps."
                setPadding(0, 24, 0, 0)
            })
            return
        }
        container.addView(TextView(ctx).apply {
            text = "Pick up to 3 for this session:"
            setPadding(0, 0, 0, 16)
        })

        val checks = mutableListOf<Pair<String, CheckBox>>()
        cfg.forEach { app ->
            val cb = CheckBox(ctx).apply {
                text = "${app.label}  •  ${app.limitSeconds / 60} min"
                textSize = 18f
                setPadding(0, 16, 0, 16)
            }
            checks.add(app.packageName to cb)
            container.addView(cb)
        }

        val start = Button(ctx).apply { text = "Start session" }
        start.setOnClickListener {
            val chosen = checks.filter { it.second.isChecked }.map { it.first }
            if (chosen.isEmpty()) {
                Toast.makeText(ctx, "Pick at least one app", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (chosen.size > 3) {
                Toast.makeText(ctx, "Pick at most 3", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            Store.startSession(ctx, chosen)
            val i = android.content.Intent(ctx, MonitorService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                ctx.startForegroundService(i) else ctx.startService(i)
            render()
        }
        container.addView(start)
    }

    /** In-session: show chosen apps as launch buttons with remaining time. */
    private fun renderSession() {
        val ctx = requireContext()
        val apps = Store.loadSessionTimed(ctx)
        apps.forEach { app ->
            val left = (app.limitSeconds - app.usedSeconds).coerceAtLeast(0)
            val btn = Button(ctx).apply {
                text = if (app.blocked)
                    "${app.label} — done"
                else
                    "${app.label} — ${left / 60}:${"%02d".format(left % 60)} left"
                textSize = 18f
                isEnabled = !app.blocked
                setPadding(0, 24, 0, 24)
            }
            btn.setOnClickListener { HomeActivity.launchApp(ctx, app.packageName) }
            container.addView(btn)
        }
        container.addView(TextView(ctx).apply {
            text = "\nWhen all are used up, the phone locks and resets."
            alpha = 0.6f
        })
    }
}
