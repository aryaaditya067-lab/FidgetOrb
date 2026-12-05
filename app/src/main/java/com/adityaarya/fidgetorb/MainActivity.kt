package com.adityaarya.fidgetorb

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.adityaarya.fidgetorb.core.Sfx
import com.adityaarya.fidgetorb.core.Stats

class MainActivity : ComponentActivity() {
    private lateinit var sfx: Sfx
    private lateinit var stats: Stats

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sfx = Sfx(applicationContext)
        stats = Stats(applicationContext)
        setContent { FidgetApp(sfx, stats) }
    }

    override fun onStop() {
        super.onStop()
        stats.save()
    }

    override fun onDestroy() {
        super.onDestroy()
        sfx.release()
    }
}
