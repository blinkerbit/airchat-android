package com.aird

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.aird.app.Startup
import com.aird.chat.ui.ChatBubbleHost
import com.aird.designsystem.theme.AirdTheme

class ChatBubbleActivity : ComponentActivity() {
    private val conversationId = mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Startup.restore(this, fresh = false)
        conversationId.value = parseConversationId(intent)
        setContent {
            AirdTheme {
                ChatBubbleHost(
                    conversationId = conversationId.value,
                    onOpenFullApp = { id ->
                        val fullIntent = Intent(this, MainActivity::class.java).apply {
                            action = Intent.ACTION_VIEW
                            putExtra("conversation_id", id)
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        }
                        startActivity(fullIntent)
                        finish()
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        conversationId.value = parseConversationId(intent)
    }

    private fun parseConversationId(intent: Intent?): String {
        if (intent == null) return ""
        val extra = intent.getStringExtra("conversation_id")
        if (!extra.isNullOrBlank()) return extra
        val uri = intent.data
        if (uri != null) {
            val query = uri.getQueryParameter("conversation_id")
            if (!query.isNullOrBlank()) return query
            val last = uri.lastPathSegment
            if (!last.isNullOrBlank() && last != "bubble") return last
        }
        return ""
    }
}
