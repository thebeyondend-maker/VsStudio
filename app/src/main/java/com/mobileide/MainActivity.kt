package com.mobileide

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import com.mobileide.ui.AppTheme
import com.mobileide.ui.IdeApp

class MainActivity : ComponentActivity() {
    private val vm: IdeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val dark = vm.theme != AppTheme.LIGHT
            LaunchedEffect(dark) {
                val style = SystemBarStyle.auto(0, 0) { dark }
                enableEdgeToEdge(style, style)
            }
            MaterialTheme(colorScheme = vm.theme.colors) { IdeApp(vm) }
        }
    }

    override fun onStop() {
        vm.save()
        super.onStop()
    }
}
