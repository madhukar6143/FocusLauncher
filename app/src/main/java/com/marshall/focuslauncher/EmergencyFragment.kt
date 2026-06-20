package com.marshall.focuslauncher

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.fragment.app.Fragment

/**
 * Slide 2: emergency apps. Always launchable, no timers, regardless of session state.
 */
class EmergencyFragment : Fragment() {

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
        container.addView(TextView(ctx).apply {
            text = "Emergency apps"
            textSize = 26f
            setPadding(0, 0, 0, 16)
        })

        val apps = Store.loadEmergency(ctx)
        if (apps.isEmpty()) {
            container.addView(TextView(ctx).apply {
                text = "None added. Tap Setup to add emergency apps (always available)."
            })
            return
        }
        apps.forEach { app ->
            val btn = Button(ctx).apply {
                text = app.label
                textSize = 18f
                setPadding(0, 24, 0, 24)
            }
            btn.setOnClickListener { HomeActivity.launchApp(ctx, app.packageName) }
            container.addView(btn)
        }
    }
}
