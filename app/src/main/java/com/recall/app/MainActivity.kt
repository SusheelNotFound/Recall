package com.recall.app

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.recall.app.ai.Brain
import com.recall.app.ai.Turn
import com.recall.app.ui.ChatScreen
import com.recall.app.ui.SetupScreen
import kotlinx.coroutines.launch

class ChatVm(app: Application) : AndroidViewModel(app) {
    private val brain = Brain(app)
    val turns = mutableStateListOf<Turn>()
    var busy by mutableStateOf(false)
        private set

    fun send(q: String) {
        if (q.isBlank() || busy) return
        val history = turns.toList()
        turns += Turn(true, q.trim())
        busy = true
        viewModelScope.launch {
            val r = brain.ask(q.trim(), history)
            turns += Turn(false, r.text, r.shotIds)
            busy = false
        }
    }
}

private val RecallColors = darkColorScheme(
    primary = Color(0xFF7CF5C4),
    onPrimary = Color(0xFF00281A),
    secondary = Color(0xFFB69CFF),
    background = Color(0xFF0E1114),
    surface = Color(0xFF161B20),
    surfaceVariant = Color(0xFF212830),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        scanNow(this)
        setContent {
            MaterialTheme(colorScheme = RecallColors) {
                var onSetup by rememberSaveable { mutableStateOf(Prefs.apiKey(this).isBlank()) }
                val vm: ChatVm = viewModel()
                if (onSetup) SetupScreen(onDone = { onSetup = false })
                else ChatScreen(vm, openSetup = { onSetup = true })
            }
        }
    }
}
