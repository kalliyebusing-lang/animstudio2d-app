package com.animstudio

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.animstudio.ui.AnimStudioApp
import com.animstudio.ui.AppHooks

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Esconde a barra de estado para dar mais altura ao palco.
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        setContent { AnimStudioApp() }
    }

    override fun onStop() {
        super.onStop()
        AppHooks.onStop?.invoke()
    }
}
