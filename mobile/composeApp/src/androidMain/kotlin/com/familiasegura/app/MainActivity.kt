package com.familiasegura.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.familiasegura.platform.AndroidPlatformHolder
import com.familiasegura.ui.App

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AndroidPlatformHolder.init(applicationContext)
        setContent {
            App()
        }
    }
}
