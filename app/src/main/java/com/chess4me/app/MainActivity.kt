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
        if (savedInstanceState == null || viewModel.ui.value.game == null) {
            intent.getStringExtra(EXTRA_CHESS_COM_GAME_ID)?.let(viewModel::loadChessComGame)
        }
        setContent {
            Chess4MeTheme {
                ReviewScreen(viewModel)
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(EXTRA_CHESS_COM_GAME_ID)?.let { gameId ->
            ViewModelProvider(this, ReviewViewModel.Factory(this))[ReviewViewModel::class.java]
                .loadChessComGame(gameId)
        }
    }

    companion object {
        const val EXTRA_CHESS_COM_GAME_ID = "com.chess4me.app.CHESS_COM_GAME_ID"
    }
}
