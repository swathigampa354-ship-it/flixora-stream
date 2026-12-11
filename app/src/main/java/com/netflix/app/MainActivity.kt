package com.netflix.app

import android.graphics.Color
import android.os.Bundle
import android.webkit.CookieManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.netflix.app.ui.AppNav
import com.netflix.app.ui.theme.FlixoraTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.BLACK),
        )
        super.onCreate(savedInstanceState)
        setContent { FlixoraTheme { AppNav() } }
    }

    // The site refreshes its session cookie while streaming; without a flush those
    // updates die with the process and the next launch lands on the login page.
    override fun onStop() {
        super.onStop()
        CookieManager.getInstance().flush()
    }
}
