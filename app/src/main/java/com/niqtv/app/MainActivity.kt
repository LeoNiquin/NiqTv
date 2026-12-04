package com.niqtv.app

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Night = Color(0xFF101114)
private val Panel = Color(0xFF1B1D22)
private val Gold = Color(0xFFFFC400)
private val Soft = Color(0xFFB9BDC7)
private val categories = listOf("TV en vivo", "Deportes", "Películas", "Series", "General")

private data class Channel(val id: String = UUID.randomUUID().toString(), val name: String, val url: String, val category: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NiqTVApp() }
    }
}

private fun loadChannels(context: Context): List<Channel> = try {
    val raw = context.getSharedPreferences("niqtv_library", Context.MODE_PRIVATE).getString("items", "[]") ?: "[]"
    val array = JSONArray(raw)
    buildList {
        for (i in 0 until array.length()) {
            val item = array.getJSONObject(i)
            add(Channel(item.optString("id", UUID.randomUUID().toString()), item.optString("name"), item.optString("url"), item.optString("category", "General")))
        }
    }
} catch (_: Exception) { emptyList() }

private fun seedOfficialChannels(context: Context): List<Channel> {
    val prefs = context.getSharedPreferences("niqtv_library", Context.MODE_PRIVATE)
    if (prefs.getBoolean("official_channels_seeded", false)) return loadChannels(context)
    val starter = listOf(
        Channel(name = "Latina", url = "https://www.latina.pe/vivo/", category = "TV en vivo"),
        Channel(name = "Panamericana TV", url = "https://m.panamericana.pe/tvenvivo", category = "TV en vivo"),
        Channel(name = "ATV", url = "https://www.atv.pe/envivo-atv/", category = "TV en vivo"),
        Channel(name = "ATV Sur", url = "https://www.atv.pe/ENVIVO-ATVSUR/", category = "TV en vivo"),
        Channel(name = "Willax", url = "https://willax.pe/en-vivo", category = "TV en vivo"),
        Channel(name = "TV Perú Play", url = "https://www.tvperu.gob.pe/play", category = "TV en vivo")
    )
    val existing = loadChannels(context).toMutableList()
    val known = existing.map { it.url }.toSet()
    existing.addAll(starter.filterNot { it.url in known })
    saveChannels(context, existing)
    prefs.edit().putBoolean("official_channels_seeded", true).apply()
    return existing
}

private fun saveChannels(context: Context, channels: List<Channel>) {
    val array = JSONArray()
    channels.forEach { c -> array.put(JSONObject().apply {
        put("id", c.id); put("name", c.name); put("url", c.url); put("category", c.category)
    }) }
    context.getSharedPreferences("niqtv_library", Context.MODE_PRIVATE).edit().putString("items", array.toString()).apply()
}

private fun parseM3u(text: String): List<Channel> {
    val result = mutableListOf<Channel>()
    var pendingName: String? = null
    var pendingGroup: String? = null
    val tvgName = Regex("tvg-name=\"([^\"]*)\"")
    val groupTitle = Regex("group-title=\"([^\"]*)\"")
    text.lineSequence().forEach { raw ->
        val line = raw.trim()
        when {
            line.startsWith("#EXTINF", ignoreCase = true) -> {
                pendingName = line.substringAfterLast(",", "").trim().ifBlank {
                    tvgName.find(line)?.groupValues?.getOrNull(1).orEmpty()
                }
                pendingGroup = groupTitle.find(line)?.groupValues?.getOrNull(1)
            }
            line.startsWith("#EXTGRP:", ignoreCase = true) -> pendingGroup = line.substringAfter(":").trim()
            line.startsWith("#") || line.isBlank() -> Unit
            validMediaUrl(line) && !pendingName.isNullOrBlank() -> {
                val group = pendingGroup.orEmpty().lowercase()
                val category = when {
                    group.contains("sport") || group.contains("deport") -> "Deportes"
                    group.contains("movie") || group.contains("pelicula") || group.contains("cine") -> "Películas"
                    group.contains("series") -> "Series"
                    else -> "TV en vivo"
                }
                result.add(Channel(name = pendingName!!, url = line, category = category))
                pendingName = null
                pendingGroup = null
            }
        }
    }
    return result.distinctBy { it.url }
}

private fun validMediaUrl(value: String): Boolean {
    val uri = runCatching { Uri.parse(value.trim()) }.getOrNull() ?: return false
    return (uri.scheme == "https" || uri.scheme == "http") && !uri.host.isNullOrBlank()
}

@Composable
private fun NiqTVApp() {
    val context = LocalContext.current
    var page by remember { mutableStateOf("Inicio") }
    var playing by remember { mutableStateOf<Channel?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    val channels = remember { mutableStateListOf<Channel>().apply { addAll(seedOfficialChannels(context)) } }
    val pages = listOf("Inicio", "TV en vivo", "Deportes", "Películas", "Series")
    val playlistPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val playlistText = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("No se pudo leer el archivo")
                val imported = parseM3u(playlistText)
                val existingUrls = channels.map { it.url }.toSet()
                val newItems = imported.filterNot { it.url in existingUrls }
                channels.addAll(newItems)
                Toast.makeText(context, "Importados: ${newItems.size} elementos", Toast.LENGTH_LONG).show()
            }.onFailure {
                Toast.makeText(context, "No se pudo importar la lista M3U", Toast.LENGTH_LONG).show()
            }
        }
    }
    LaunchedEffect(channels.toList()) { saveChannels(context, channels.toList()) }
    BackHandler(enabled = playing != null) { playing = null }

    MaterialTheme(colorScheme = darkColorScheme(primary = Gold, background = Night, surface = Panel)) {
        Scaffold(containerColor = Night, bottomBar = {
            NavigationBar(containerColor = Panel) {
                val icons = listOf(Icons.Default.Home, Icons.Default.LiveTv, Icons.Default.SportsSoccer, Icons.Default.Movie, Icons.Default.Tv)
                pages.forEachIndexed { index, item ->
                    NavigationBarItem(selected = page == item, onClick = { page = item; playing = null; search = "" },
                        icon = { Icon(icons[index], contentDescription = item) }, label = { Text(item, fontSize = 9.sp) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = Gold, selectedTextColor = Gold,
                            indicatorColor = Color(0xFF38301A), unselectedIconColor = Soft, unselectedTextColor = Soft))
                }
            }
        }) { padding ->
            Column(Modifier.fillMaxSize().background(Night).padding(padding)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("NIQ", color = Gold, fontSize = 28.sp, fontWeight = FontWeight.Black)
                    Text("TV", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { playlistPicker.launch(arrayOf("audio/x-mpegurl", "application/vnd.apple.mpegurl", "text/plain", "application/octet-stream")) }) {
                        Icon(Icons.Default.PlaylistAdd, "Importar lista M3U", tint = Gold)
                    }
                    IconButton(onClick = { showAdd = true }) { Icon(Icons.Default.Add, "Agregar contenido", tint = Gold) }
                }
                if (playing != null) {
                    PlayerPage(channel = playing!!, onBack = { playing = null })
                } else if (page == "Inicio") {
                    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        item {
                            Text("TU ENTRETENIMIENTO", color = Soft, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("en un solo lugar", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(6.dp))
                            Box(Modifier.fillMaxWidth().height(155.dp).background(Brush.linearGradient(listOf(Color(0xFF594300), Panel, Night)), RoundedCornerShape(22.dp)).padding(20.dp)) {
                                Column(Modifier.align(Alignment.CenterStart)) {
                                    Text("BIENVENIDO A", color = Gold, fontWeight = FontWeight.Bold)
                                    Text("NiqTV", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Black)
                                    Text("Televisión • Deportes • Cine • Series", color = Soft, fontSize = 11.sp)
                                }
                            }
                        }
                        item { Text("Explorar categorías", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                        items(pages.drop(1)) { item ->
                            Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).clickable { page = item }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(item, color = Color.White, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.weight(1f)); Icon(Icons.Default.ChevronRight, null, tint = Gold)
                            }
                        }
                        item {
                            Text("Mi biblioteca: ${channels.size} elementos", color = Soft, fontSize = 13.sp)
                            Text("Puedes importar una lista M3U desde el icono de lista de la parte superior.", color = Soft, fontSize = 11.sp)
                            OutlinedButton(onClick = { showAdd = true }, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Agregar canal, película o serie")
                            }
                        }
                    }
                } else {
                    val visible = channels.filter { c ->
                        val categoryMatches = if (page == "TV en vivo") c.category == "TV en vivo" || c.category == "General" else c.category == page
                        categoryMatches && c.name.contains(search, ignoreCase = true)
                    }
                    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
                        Text(page, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(value = search, onValueChange = { search = it }, modifier = Modifier.fillMaxWidth(),
                            singleLine = true, placeholder = { Text("Buscar en ${page.lowercase()}") }, leadingIcon = { Icon(Icons.Default.Search, null) })
                        Spacer(Modifier.height(10.dp))
                        if (visible.isEmpty()) {
                            Text("Todavía no hay contenido en esta sección.", color = Soft)
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { showAdd = true }) { Text("Agregar contenido") }
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(visible, key = { it.id }) { c ->
                                    Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).clickable { playing = c }
                                        .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.PlayCircle, null, tint = Gold); Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(c.name, color = Color.White, fontWeight = FontWeight.Bold)
                                            Text(c.category, color = Soft, fontSize = 11.sp)
                                        }
                                        IconButton(onClick = { channels.removeAll { it.id == c.id } }) { Icon(Icons.Default.DeleteOutline, "Eliminar", tint = Soft) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (showAdd) AddChannelDialog(onClose = { showAdd = false }) { name, url, category ->
            channels.add(Channel(name = name, url = url, category = category)); showAdd = false
        }
    }
}

@Composable
private fun AddChannelDialog(onClose: () -> Unit, onSave: (String, String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("TV en vivo") }
    val valid = name.isNotBlank() && validMediaUrl(url)
    AlertDialog(onDismissRequest = onClose, containerColor = Panel,
        title = { Text("Agregar contenido", color = Color.White) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nombre") }, singleLine = true)
            OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Enlace HLS (.m3u8) o MP4") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
            Text("Categoría", color = Soft)
            categories.forEach { option -> FilterChip(selected = category == option, onClick = { category = option }, label = { Text(option) }) }
            Text("Agrega únicamente enlaces públicos o contenido que tengas autorización para reproducir.", color = Soft, fontSize = 11.sp)
            if (url.isNotBlank() && !validMediaUrl(url)) Text("El enlace debe comenzar con http:// o https:// y tener un dominio válido.", color = Color(0xFFFF8A80), fontSize = 11.sp)
        } },
        confirmButton = { TextButton(enabled = valid, onClick = { onSave(name.trim(), url.trim(), category) }) { Text("Guardar", color = Gold) } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancelar") } }
    )
}

private fun isDirectMediaUrl(url: String): Boolean {
    val path = Uri.parse(url).path.orEmpty().lowercase()
    return path.endsWith(".m3u8") || path.endsWith(".mp4") || path.endsWith(".mpd") || path.endsWith(".m4v")
}

@Composable
private fun PlayerPage(channel: Channel, onBack: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Volver", tint = Gold) }
            Text(channel.name, color = Color.White, fontWeight = FontWeight.Bold)
        }
        if (isDirectMediaUrl(channel.url)) {
            var playerError by remember(channel.url) { mutableStateOf<String?>(null) }
            val player = remember(channel.url) {
                ExoPlayer.Builder(context).build().apply {
                    addListener(object : Player.Listener {
                        override fun onPlayerError(error: PlaybackException) {
                            playerError = "No se pudo reproducir este enlace. Comprueba que siga activo y permita reproducción en aplicaciones."
                        }
                    })
                    setMediaItem(MediaItem.fromUri(Uri.parse(channel.url))); prepare(); playWhenReady = true
                }
            }
            DisposableEffect(player) { onDispose { player.release() } }
            AndroidView(factory = { ctx -> PlayerView(ctx).apply {
                this.player = player
                useController = true
                setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
            } }, update = { it.player = player },
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f))
            Spacer(Modifier.height(12.dp))
            if (playerError != null) Text(playerError!!, color = Color(0xFFFF8A80), fontSize = 13.sp)
            else Text("Reproductor integrado NiqTV.", color = Soft, fontSize = 12.sp)
        } else {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        webViewClient = WebViewClient()
                        loadUrl(channel.url)
                    }
                },
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
            Text("Señal oficial abierta en el visor integrado de NiqTV. La disponibilidad depende del canal.", color = Soft, fontSize = 12.sp)
        }
    }
}
