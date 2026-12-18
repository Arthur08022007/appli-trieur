package com.applitrieur.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.applitrieur.app.ui.AppNavigation
import com.applitrieur.app.ui.theme.TrieurTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TrieurTheme { AppNavigation() }
        }
    }
}
