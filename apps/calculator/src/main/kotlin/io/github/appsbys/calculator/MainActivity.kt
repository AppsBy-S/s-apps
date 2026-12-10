package io.github.appsbys.calculator

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.appsbys.calculator.ui.CalculatorApp
import io.github.appsbys.core.design.SAppsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SAppsTheme {
                CalculatorApp()
            }
        }
    }
}
