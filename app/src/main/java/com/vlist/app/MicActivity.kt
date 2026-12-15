package com.vlist.app

import android.app.Activity
import android.os.Bundle
import android.widget.Toast

/**
 * Placeholder translucent activity for the widget mic button until Stage 3 implements SpeechEngine.
 */
class MicActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Toast.makeText(this, R.string.mic_placeholder, Toast.LENGTH_SHORT).show()
        finish()
    }
}
