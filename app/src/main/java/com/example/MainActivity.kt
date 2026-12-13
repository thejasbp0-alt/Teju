package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.OrderFlowApp
import com.example.ui.TerminalViewModel
import com.example.ui.theme.OrderFlowProTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        val app = application as OrderFlowApplication
        setContent {
            OrderFlowProTheme {
                val vm: TerminalViewModel = viewModel(
                    factory = TerminalViewModel.Factory(app, app.container)
                )
                OrderFlowApp(viewModel = vm)
            }
        }
    }
}
