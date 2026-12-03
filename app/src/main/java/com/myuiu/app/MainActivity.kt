package com.myuiu.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.myuiu.app.ui.MyUiuApp
import com.myuiu.app.ui.theme.MyUiuTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyUiuTheme {
                MyUiuApp()
            }
        }
    }
}
