package com.example.texteditor

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.texteditor.ui.EditorApp
import com.example.texteditor.ui.TextEditorTheme
import com.example.texteditor.viewmodel.EditorViewModel

class MainActivity : ComponentActivity() {

    private val vm: EditorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Hanya sekali saat aktivitas dibuat, bukan setiap kali rotasi layar.
        if (savedInstanceState == null) vm.handleIncomingIntent(intent)

        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            TextEditorTheme(settings.theme) {
                EditorApp(vm = vm, onExit = { finish() })
            }
        }
    }

    /** Dipanggil bila aplikasi sudah terbuka lalu menerima file/teks dari aplikasi lain. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        vm.handleIncomingIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        vm.flushDraft() // simpan draf terakhir sebelum app ke background
    }
}
