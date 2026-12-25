package com.dispatcharr.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.dispatcharr.android.ui.navigation.DispatcharrNavHost
import com.dispatcharr.android.ui.theme.DispatcharrTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as DispatcharrApp).container
        setContent {
            DispatcharrTheme {
                DispatcharrNavHost(container)
            }
        }
    }
}
