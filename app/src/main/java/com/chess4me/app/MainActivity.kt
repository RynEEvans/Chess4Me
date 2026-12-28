package com.chess4me.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.chess4me.app.ui.ReviewScreen
import com.chess4me.app.ui.ReviewViewModel
import com.chess4me.app.ui.theme.Chess4MeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val viewModel = ViewModelProvider(this, ReviewViewModel.Factory(this))[ReviewViewModel::class.java]
        setContent {
            Chess4MeTheme {
                ReviewScreen(viewModel)
            }
        }
    }
}
