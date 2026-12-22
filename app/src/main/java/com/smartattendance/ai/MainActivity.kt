package com.smartattendance.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.smartattendance.ai.ui.navigation.SmartAttendanceNavHost
import com.smartattendance.ai.ui.theme.SmartAttendanceTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as SmartAttendanceApp).container
        setContent {
            SmartAttendanceTheme {
                SmartAttendanceNavHost(container = container)
            }
        }
    }
}
