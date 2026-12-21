package com.beispiel.chathub

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Email
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val BlauesTheme = darkColorScheme(
    primary = Color(0xFF2196F3),
    secondary = Color(0xFF64B5F6),
    background = Color(0xFF0A1929),
    surface = Color(0xFF0D2137),
    onPrimary = Color.White,
    onBackground = Color.White,
    onSurface = Color.White
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = BlauesTheme) {
                HubApp()
            }
        }
    }
}

@Composable
fun HubApp() {
    var selectedTab by remember { mutableIntStateOf(0) }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Chat, contentDescription = "Chats") },
                    label = { Text("Chats") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Email, contentDescription = "Gmail") },
                    label = { Text("Gmail") }
                )
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when (selectedTab) {
                0 -> ChatsScreen()
                1 -> GmailScreen()
            }
        }
    }
}

@Composable
fun ChatsScreen() {
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Alle Chats", style = MaterialTheme.typography.headlineMedium)
        Text("Später erscheinen hier deine abgefangenen Nachrichten.")

        Spacer(modifier = Modifier.height(8.dp))

        Button(
            onClick = { openApp(context, "com.whatsapp") },
            modifier = Modifier.fillMaxWidth()
        ) { Text("WhatsApp öffnen") }

        Button(
            onClick = { openApp(context, "org.thoughtcrime.securesms") },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Signal öffnen") }

        Button(
            onClick = { openApp(context, "com.discord") },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Discord öffnen") }
    }
}

@Composable
fun GmailScreen() {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Gmail / E-Mail", style = MaterialTheme.typography.headlineMedium)
        Text("Hier bauen wir später deinen eigenen E-Mail-Eingang ein.")
    }
}

fun openApp(context: Context, packageName: String) {
    val intent: Intent? = context.packageManager.getLaunchIntentForPackage(packageName)
    if (intent != null) {
        context.startActivity(intent)
    }
}
