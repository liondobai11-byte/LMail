package com.beispiel.chathub

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import java.util.zip.ZipInputStream
import android.provider.OpenableColumns
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MessageStore.loadFromStorage(applicationContext)
        handleIncomingShare(intent)
        setContent {
            val prefs = remember { getSharedPreferences("lmail_prefs", Context.MODE_PRIVATE) }
            var accentHex by remember { mutableStateOf(prefs.getString("accent_hex", "#FACC15") ?: "#FACC15") }
            val accentColor = remember(accentHex) { Color(android.graphics.Color.parseColor(accentHex)) }

            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = accentColor,
                    onPrimary = Color(0xFF0B0D12),
                    background = Color(0xFF0B0D12),
                    surface = Color(0xFF222736),
                    onBackground = Color.White,
                    onSurface = Color.White
                )
            ) {
                LMailApp(
                    accentHex = accentHex,
                    onAccentChange = { newHex ->
                        accentHex = newHex
                        prefs.edit().putString("accent_hex", newHex).apply()
                    }
                )
            }
        }
    }

    private fun handleIncomingShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        @Suppress("DEPRECATION")
        val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM) ?: return
        try {
            var fileName = "Importierter Chat"
            contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (c.moveToFirst() && idx >= 0) {
                    fileName = c.getString(idx)
                        .removePrefix("WhatsApp-Chat mit ")
                        .removeSuffix(".zip")
                        .removeSuffix(".txt")
                        .trim()
                }
            }
            val mime = contentResolver.getType(uri) ?: ""
            val text = contentResolver.openInputStream(uri)?.use { stream ->
                if (mime.contains("zip") || fileName.endsWith(".zip", ignoreCase = true)) {
                    ZipInputStream(stream).use { zis ->
                        var entry = zis.nextEntry
                        var found = ""
                        while (entry != null) {
                            if (entry.name.endsWith(".txt", ignoreCase = true)) {
                                found = zis.bufferedReader().readText()
                                break
                            }
                            entry = zis.nextEntry
                        }
                        found
                    }
                } else {
                    stream.bufferedReader().readText()
                }
            } ?: ""
            if (text.isNotBlank()) {
                val count = MessageStore.importWhatsAppTxt(this, fileName, text)
                Toast.makeText(this, "$count Nachrichten von $fileName importiert!", Toast.LENGTH_LONG).show()
            }
        } catch (_: Exception) {
            Toast.makeText(this, "Teilen-Import fehlgeschlagen", Toast.LENGTH_SHORT).show()
        }
    }

}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LMailApp(accentHex: String, onAccentChange: (String) -> Unit) {
    var selectedTab by remember { mutableStateOf(0) }
    var activeChatId by remember { mutableStateOf<String?>(null) }
    val allMessages by MessageStore.messages.collectAsState()
    val context = LocalContext.current
    val listenerEnabled = remember(selectedTab) { isNotificationServiceEnabled(context) }

    Scaffold(
        topBar = {
            if (activeChatId == null) {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("L", fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary, fontSize = 22.sp)
                        Text("Mail", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 22.sp)
                    }
                },
                actions = {
                    if (selectedTab == 3 && activeChatId == null) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFF222736),
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .clickable {
                                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (listenerEnabled) Color(0xFF22C55E) else Color(0xFFFACC15))
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (listenerEnabled) "Aktiv" else "Zugriff",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF0B0D12))
            )
            }
        },
        bottomBar = {
            if (activeChatId == null) {
            NavigationBar(containerColor = Color(0xFF161B26)) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Chat, contentDescription = "Chats") },
                    label = { Text("Chats", fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Campaign, contentDescription = "Aktuelles") },
                    label = { Text("Aktuelles", fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Mail, contentDescription = "Mail") },
                    label = { Text("Mail", fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = "Einstellungen") },
                    label = { Text("Einstellungen", fontSize = 11.sp) }
                )
            }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
        ) {
            val activeChat = allMessages.firstOrNull { it.id == activeChatId }
            if (activeChat != null) {
                ChatDetailScreen(
                    msg = activeChat,
                    onBack = { activeChatId = null },
                    onOpenOriginal = { MessageStore.openChat(context, activeChat) }
                )
            } else when (selectedTab) {
                0 -> MessageListScreen(
                    messages = allMessages.filter { !it.isChannel },
                    filters = listOf("Alle", "Discord", "WhatsApp", "Signal"),
                    emptyText = "Noch keine Chats abgefangen.\nTippe oben auf „Zugriff“, falls noch nicht aktiv.",
                    onOpenChat = { activeChatId = it.id }
                )
                1 -> MessageListScreen(
                    messages = allMessages.filter { it.isChannel },
                    filters = listOf("Alle", "Discord", "WhatsApp"),
                    emptyText = "Noch keine Kanal- oder Status-Updates abgefangen.",
                    onOpenChat = { activeChatId = it.id }
                )
                2 -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Mail-Tab (IMAP / Gmail API)\nKommt im nächsten Schritt!", color = Color(0xFF94A3B8), fontSize = 14.sp)
                }
                3 -> SettingsScreen(accentHex = accentHex, onAccentChange = onAccentChange)
            }
        }
    }
}

@Composable
fun MessageListScreen(
    messages: List<HubMessage>,
    filters: List<String>,
    emptyText: String,
    onOpenChat: (HubMessage) -> Unit
) {
    var selectedFilter by remember(filters) { mutableStateOf("Alle") }
    val filtered = remember(messages, selectedFilter) {
        if (selectedFilter == "Alle") messages else messages.filter { it.appLabel == selectedFilter }
    }
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            filters.forEach { label ->
                val active = selectedFilter == label
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (active) MaterialTheme.colorScheme.primary else Color(0xFF161B26),
                    modifier = Modifier.clickable { selectedFilter = label }
                ) {
                    Text(
                        text = label,
                        color = if (active) Color(0xFF0B0D12) else Color(0xFFCBD5E1),
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(emptyText, color = Color(0xFF94A3B8), fontSize = 14.sp)
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filtered, key = { it.id }) { msg ->
                    ChatCard(
                        msg = msg,
                        onClick = {
                            onOpenChat(msg)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun ChatCard(msg: HubMessage, onClick: () -> Unit) {
    val timeStr = remember(msg.timestamp) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(msg.timestamp))
    }
    val initials = remember(msg.sender) {
        msg.sender.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }.ifBlank { "?" }
    }
    val badgeColor = when (msg.appLabel) {
        "Discord" -> Color(0xFF5865F2)
        "WhatsApp" -> Color(0xFF22C55E)
        "Signal" -> Color(0xFF3A76F0)
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF222736)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (msg.avatar != null) {
                AvatarBitmap(msg.avatar)
            } else {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(badgeColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(initials, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Text(
                            text = msg.sender,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(badgeColor)
                        )
                    }
                    Text(timeStr, color = Color(0xFF94A3B8), fontSize = 11.sp)
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = msg.text,
                    color = Color(0xFFCBD5E1),
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun AvatarBitmap(bitmap: Bitmap) {
    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.size(46.dp).clip(CircleShape)
    )
}

@Composable
fun SettingsScreen(accentHex: String, onAccentChange: (String) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("lmail_prefs", Context.MODE_PRIVATE) }
    val themes = listOf("L-Gelb" to "#FACC15", "Blau" to "#3B82F6", "Grün" to "#22C55E")
    val appToggles = listOf(
        Triple("Discord", "listen_discord", true),
        Triple("WhatsApp", "listen_whatsapp", true),
        Triple("Signal", "listen_signal", true),
        Triple("Messages (SMS)", "listen_messages", false),
        Triple("Gmail", "listen_gmail", false)
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Akzentfarbe", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                themes.forEach { (name, hex) ->
                    val active = accentHex.equals(hex, ignoreCase = true)
                    Button(
                        onClick = { onAccentChange(hex) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(android.graphics.Color.parseColor(hex)),
                            contentColor = Color(0xFF0B0D12)
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (active) "✓ $name" else name, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text("Benachrichtigungen abfangen", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
        }
        items(appToggles) { (label, key, def) ->
            var checked by remember { mutableStateOf(prefs.getBoolean(key, def)) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF222736))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(label, color = Color.White, fontSize = 14.sp)
                Switch(
                    checked = checked,
                    onCheckedChange = {
                        checked = it
                        prefs.edit().putBoolean(key, it).apply()
                    }
                )
            }
        }
        item {
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(
                onClick = {
                    MessageStore.clearAll(context)
                    Toast.makeText(context, "Nachrichten geleert", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Abgefangene Nachrichten leeren")
            }
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = {
                    val act = context as? ComponentActivity
                    if (act != null) UpdateManager.checkForUpdates(act, manual = true)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Nach Updates suchen")
            }
            Spacer(modifier = Modifier.height(6.dp))
            val importLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.GetContent()
            ) { uri: Uri? ->
                if (uri != null) {
                    try {
                        var fileName = "Importierter Chat"
                        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (c.moveToFirst() && idx >= 0) {
                                fileName = c.getString(idx)
                                    .removePrefix("WhatsApp-Chat mit ")
                                    .removeSuffix(".txt")
                                    .trim()
                            }
                        }
                        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                        val count = MessageStore.importWhatsAppTxt(context, fileName, text)
                        Toast.makeText(context, "$count Nachrichten von $fileName importiert!", Toast.LENGTH_LONG).show()
                    } catch (_: Exception) {
                        Toast.makeText(context, "Import fehlgeschlagen", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            OutlinedButton(
                onClick = { importLauncher.launch("text/plain") },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("WhatsApp-Chat (.txt) importieren")
            }
        }
    }
}

private fun isNotificationServiceEnabled(context: Context): Boolean {
    val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
    return flat.contains(context.packageName)
}


@Composable
fun ChatDetailScreen(
    msg: HubMessage,
    onBack: () -> Unit,
    onOpenOriginal: () -> Unit
) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().background(Color(0xFF0B0D12))) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF161B26))
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Zurück", tint = Color.White)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(msg.sender, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(msg.appLabel, color = MaterialTheme.colorScheme.primary, fontSize = 11.sp)
            }
            IconButton(onClick = onOpenOriginal) {
                Icon(Icons.Default.OpenInNew, contentDescription = "In App öffnen", tint = Color(0xFF94A3B8))
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(msg.history) { entry ->
                val isMine = entry.text.startsWith("Du: ")
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = if (isMine) Alignment.CenterEnd else Alignment.CenterStart
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isMine) MaterialTheme.colorScheme.primary else Color(0xFF222736),
                        modifier = Modifier.widthIn(max = 290.dp)
                    ) {
                        Text(
                            text = if (isMine) entry.text.removePrefix("Du: ") else entry.text,
                            color = if (isMine) Color(0xFF0B0D12) else Color.White,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF161B26))
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = { Text("Nachricht schreiben...", fontSize = 13.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = {
                    val text = draft.trim()
                    if (text.isNotEmpty()) {
                        val sentRemote = MessageStore.sendReply(context, msg, text)
                        MessageStore.addOutgoingMessage(context, msg, text)
                        draft = ""
                        if (!sentRemote) {
                            Toast.makeText(context, "Lokal gespeichert (keine aktive Benachrichtigung zum Senden)", Toast.LENGTH_SHORT).show()
                        }
                    }
                    }
                },
                modifier = Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primary)
            ) {
                Icon(Icons.Default.Send, contentDescription = "Senden", tint = Color(0xFF0B0D12))
            }
        }
    }
}
