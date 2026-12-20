package com.finpop.app

import com.finpop.app.ui.FinPopColors
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import com.finpop.app.navigation.Navigation
import androidx.lifecycle.ViewModelProvider
import com.finpop.app.feature.game.GameSessionViewModel

class MainActivity : ComponentActivity() {
    private lateinit var audio: GameAudio

    override fun onResume() {
        super.onResume()
        audio.setForeground(true)
    }

    override fun onPause() {
        audio.setForeground(false)
        super.onPause()
    }

    override fun onDestroy() {
        audio.release()
        super.onDestroy()
    }

    private var splashSession by mutableIntStateOf(0)

    override fun onRestart() {
        super.onRestart()
        splashSession++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        audio = GameAudio(applicationContext)
        enableEdgeToEdge()
        val gameModel = ViewModelProvider(this)[GameSessionViewModel::class.java]
        setContent {
            MaterialTheme(
                colorScheme = FinPopColors.Scheme,
            ) {
                androidx.compose.runtime.CompositionLocalProvider(LocalGameAudio provides audio) {
                    Navigation(onMessage = ::showMessage, gameStore = gameModel.store, splashSession = splashSession)
                }
            }
        }
    }

    private fun showMessage(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}
