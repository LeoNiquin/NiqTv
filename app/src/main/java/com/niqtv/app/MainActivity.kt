package com.niqtv.app

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

private val Night = Color(0xFF101114)
private val Panel = Color(0xFF1B1D22)
private val Gold = Color(0xFFFFC400)
private val Soft = Color(0xFFB9BDC7)

private data class Channel(val name: String, val url: String, val category: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NiqTVApp() }
    }
}

@Composable
private fun NiqTVApp() {
    var page by remember { mutableStateOf("Inicio") }
    var playing by remember { mutableStateOf<Channel?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    val channels = remember { mutableStateListOf<Channel>() }
    val pages = listOf("Inicio", "TV en vivo", "Deportes", "Películas", "Series")
    MaterialTheme(colorScheme = darkColorScheme(primary = Gold, background = Night, surface = Panel)) {
        Scaffold(containerColor = Night, bottomBar = {
            NavigationBar(containerColor = Panel) {
                val icons = listOf(Icons.Default.Home, Icons.Default.LiveTv, Icons.Default.SportsSoccer, Icons.Default.Movie, Icons.Default.Tv)
                pages.forEachIndexed { index, item ->
                    NavigationBarItem(selected = page == item, onClick = { page = item; playing = null },
                        icon = { Icon(icons[index], item) }, label = { Text(item, fontSize = 9.sp) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = Gold, selectedTextColor = Gold,
                            indicatorColor = Color(0xFF38301A), unselectedIconColor = Soft, unselectedTextColor = Soft))
                }
            }
        }) { padding ->
            Column(Modifier.fillMaxSize().background(Night).padding(padding)) {
                Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("NIQ", color = Gold, fontSize = 28.sp, fontWeight = FontWeight.Black)
                    Text("TV", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { showAdd = true }) { Icon(Icons.Default.Add, "Agregar enlace", tint = Gold) }
                }
                if (playing != null) {
                    PlayerPage(channel = playing!!, onBack = { playing = null })
                } else when (page) {
                    "Inicio" -> Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
                        Text("TU ENTRETENIMIENTO", color = Soft, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("en un solo lugar", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(18.dp))
                        Box(Modifier.fillMaxWidth().height(160.dp).background(
                            androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF594300), Panel, Night)),
                            RoundedCornerShape(22.dp)).padding(20.dp)) {
                            Column(Modifier.align(Alignment.CenterStart)) {
                                Text("BIENVENIDO A", color = Gold, fontWeight = FontWeight.Bold)
                                Text("NiqTV", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Black)
                                Text("Televisión • Deportes • Cine • Series", color = Soft, fontSize = 11.sp)
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        Text("Explorar categorías", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        pages.drop(1).forEach { item ->
                            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).background(Panel, RoundedCornerShape(14.dp))
                                .clickable { page = item }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(item, color = Color.White, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.weight(1f)); Icon(Icons.Default.ChevronRight, null, tint = Gold)
                            }
                        }
                        OutlinedButton(onClick = { showAdd = true }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Agregar canal o enlace autorizado")
                        }
                    }
                    "TV en vivo", "Deportes" -> {
                        val visible = channels.filter { if (page == "Deportes") it.category == "Deportes" else it.category != "Deportes" }
                        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
                            Text(page, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(12.dp))
                            if (visible.isEmpty()) {
                                Text("Aún no agregaste canales en esta sección.", color = Soft)
                                Button(onClick = { showAdd = true }) { Text("Agregar primer canal") }
                            } else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(visible) { channel ->
                                    Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp))
                                        .clickable { playing = channel }.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.PlayCircle, null, tint = Gold)
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(channel.name, color = Color.White, fontWeight = FontWeight.Bold)
                                            Text(channel.category, color = Soft, fontSize = 11.sp)
                                        }
                                        Icon(Icons.Default.ChevronRight, null, tint = Soft)
                                    }
                                }
                            }
                        }
                    }
                    else -> Column(Modifier.fillMaxSize().padding(20.dp)) {
                        Text(page, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        Text("Catálogo en preparación. Aquí conectaremos películas y series con contenido autorizado.", color = Soft, lineHeight = 22.sp)
                    }
                }
            }
        }
        if (showAdd) AddChannelDialog(onClose = { showAdd = false }) { name, url, category ->
            channels.add(Channel(name, url, category)); showAdd = false
        }
    }
}

@Composable
private fun AddChannelDialog(onClose: () -> Unit, onSave: (String, String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("TV en vivo") }
    AlertDialog(onDismissRequest = onClose, containerColor = Panel,
        title = { Text("Agregar contenido", color = Color.White) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true)
            OutlinedTextField(url, { url = it }, label = { Text("URL HLS (.m3u8) o MP4") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
            Text("Categoría", color = Soft)
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf("TV en vivo", "Deportes", "General").forEach { option ->
                    FilterChip(selected = category == option, onClick = { category = option }, label = { Text(option) })
                }
            }
            Text("Usa solo enlaces públicos o que tengas permiso de distribuir.", color = Soft, fontSize = 11.sp)
        } },
        confirmButton = { TextButton(enabled = name.isNotBlank() && (url.startsWith("https://") || url.startsWith("http://")),
            onClick = { onSave(name.trim(), url.trim(), category) }) { Text("Guardar", color = Gold) } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancelar") } })
}

@Composable
private fun PlayerPage(channel: Channel, onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val player = remember(channel.url) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.parse(channel.url)))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Volver", tint = Gold) }
            Text(channel.name, color = Color.White, fontWeight = FontWeight.Bold)
        }
        AndroidView(factory = { ctx -> PlayerView(ctx).apply { this.player = player; useController = true } },
            update = { it.player = player }, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        Spacer(Modifier.height(12.dp))
        Text("Reproductor integrado NiqTV. Si no reproduce, revisa que el enlace esté activo y sea compatible.", color = Soft, fontSize = 12.sp)
    }
}
