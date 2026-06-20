package com.marshall.focuslauncher

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView

/** Shown over a blocked app; the only way out is back to the FocusLauncher home. */
class BlockActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_block)
        findViewById<TextView>(R.id.blockBody).text =
            intent.getStringExtra("reason") ?: "This app isn't available right now."
        findViewById<Button>(R.id.homeBtn).setOnClickListener { goHome() }
    }

    private fun goHome() {
        startActivity(Intent(this, HomeActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        })
        finish()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = goHome()
}
