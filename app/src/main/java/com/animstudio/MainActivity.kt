package com.animstudio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.animstudio.ui.AnimStudioApp
import com.animstudio.ui.AppHooks

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AnimStudioApp() }
    }

    override fun onStop() {
        super.onStop()
        AppHooks.onStop?.invoke()
    }
}
