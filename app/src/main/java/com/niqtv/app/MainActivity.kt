package com.niqtv.app

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

private val Night = Color(0xFF101114)
private val Panel = Color(0xFF1B1D22)
private val Gold = Color(0xFFFFC400)
private val Soft = Color(0xFFB9BDC7)

private data class MediaEntry(
    val id: String,
    val name: String,
    val url: String,
    val category: String,
    val description: String = ""
)

// Catálogo inicial: señales gratuitas publicadas como HLS por sus emisoras.
// El catálogo no incluye canales de pago ni señales reemitidas sin autorización.
private val builtInCatalog = listOf(
    MediaEntry("abc-news", "ABC News", "https://abcnews-streams.akamaized.net/hls/live/2023560/abcnewshudson1/master.m3u8", "TV en vivo", "Noticias en directo"),
    MediaEntry("cbs-news", "CBS News", "https://cbsnews.akamaized.net/hls/live/2020607/cbsnlineup_8/master.m3u8", "TV en vivo", "Noticias en directo"),
    MediaEntry("bloomberg", "Bloomberg", "https://bloomberg.com/media-manifest/streams/us.m3u8", "TV en vivo", "Economía y actualidad"),
    MediaEntry("nasa", "NASA TV", "https://ntv1.akamaized.net/hls/live/2014075/NASA-NTV1-HLS/master_2000.m3u8", "TV en vivo", "Ciencia y espacio"),
    MediaEntry("reuters", "Reuters TV", "https://reuters-reutersnow-1-eu.rakuten.wurl.tv/playlist.m3u8", "TV en vivo", "Noticias internacionales"),
    MediaEntry("bbb", "Big Buck Bunny", "https://download.blender.org/peach/bigbuckbunny_movies/BigBuckBunny_720p_h264.mov", "Películas", "Cortometraje de animación de licencia abierta"),
    MediaEntry("sintel", "Sintel", "https://download.blender.org/durian/movies/sintel-2048-stereo.mp4", "Películas", "Película de animación de licencia abierta"),
    MediaEntry("tears-steel", "Tears of Steel", "https://download.blender.org/mango/tears_of_steel/ToS-1080p.mp4", "Películas", "Película de ciencia ficción de licencia abierta")
)

// Biblioteca abierta: películas, series clásicas y canales publicados como contenido libre.
// La lista se consulta automáticamente; el usuario no tiene que importar nada.
private const val OPEN_LIBRARY_M3U = "https://archivewatch.org/feeds/archivewatch.m3u"

private fun parseOpenLibraryM3u(text: String): List<MediaEntry> {
    val result = mutableListOf<MediaEntry>()
    var name = ""
    var group = ""
    val groupRegex = Regex("group-title=\\\"([^\\\"]*)\\\"", RegexOption.IGNORE_CASE)
    text.lineSequence().forEach { raw ->
        val line = raw.trim()
        when {
            line.startsWith("#EXTINF", ignoreCase = true) -> {
                name = line.substringAfterLast(",", "").trim().ifBlank { "Contenido gratuito" }
                group = groupRegex.find(line)?.groupValues?.getOrNull(1).orEmpty().lowercase()
            }
            line.startsWith("#") || line.isBlank() -> Unit
            line.startsWith("https://") && name.isNotBlank() -> {
                val category = when {
                    group.contains("sport") || group.contains("deport") -> "Deportes"
                    group.contains("series") || group.contains("tv show") || group.contains("television") -> "Series"
                    group.contains("live") || group.contains("channel") -> "TV en vivo"
                    else -> "Películas"
                }
                result.add(MediaEntry("open-" + line.hashCode().toString(), name, line, category, "Biblioteca gratuita de dominio público o licencia abierta"))
                name = ""
                group = ""
            }
        }
    }
    return result.distinctBy { it.url }
}


class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NiqTVApp() }
    }
}

@Composable
private fun NiqTVApp() {
    var page by remember { mutableStateOf("Inicio") }
    var playing by remember { mutableStateOf<MediaEntry?>(null) }
    var search by remember { mutableStateOf("") }
    var remoteCatalog by remember { mutableStateOf<List<MediaEntry>>(emptyList()) }
    var catalogLoading by remember { mutableStateOf(true) }
    val catalog = remember(remoteCatalog) { (builtInCatalog + remoteCatalog).distinctBy { it.url } }
    LaunchedEffect(Unit) {
        remoteCatalog = withContext(Dispatchers.IO) {
            runCatching {
                val connection = URL(OPEN_LIBRARY_M3U).openConnection().apply {
                    connectTimeout = 8000
                    readTimeout = 12000
                    setRequestProperty("User-Agent", "NiqTV/1.0 (Android)")
                }
                connection.getInputStream().bufferedReader().use { reader ->
                    parseOpenLibraryM3u(reader.readText())
                }
            }.getOrDefault(emptyList())
        }
        catalogLoading = false
    }
    val pages = listOf("Inicio", "TV en vivo", "Deportes", "Películas", "Series")
    BackHandler(enabled = playing != null) { playing = null }

    MaterialTheme(colorScheme = darkColorScheme(primary = Gold, background = Night, surface = Panel)) {
        Scaffold(containerColor = Night, bottomBar = {
            NavigationBar(containerColor = Panel) {
                val icons = listOf(Icons.Default.Home, Icons.Default.LiveTv, Icons.Default.SportsSoccer, Icons.Default.Movie, Icons.Default.Tv)
                pages.forEachIndexed { index, item ->
                    NavigationBarItem(
                        selected = page == item,
                        onClick = { page = item; playing = null; search = "" },
                        icon = { Icon(icons[index], contentDescription = item) },
                        label = { Text(item, fontSize = 9.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Gold, selectedTextColor = Gold,
                            indicatorColor = Color(0xFF38301A),
                            unselectedIconColor = Soft, unselectedTextColor = Soft
                        )
                    )
                }
            }
        }) { padding ->
            Column(Modifier.fillMaxSize().background(Night).padding(padding)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("NIQ", color = Gold, fontSize = 28.sp, fontWeight = FontWeight.Black)
                    Text("TV", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.weight(1f))
                    Text("TODO EN UNO", color = Soft, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }

                if (playing != null) {
                    PlayerPage(entry = playing!!, onBack = { playing = null })
                } else if (page == "Inicio") {
                    LazyColumn(
                        Modifier.fillMaxSize().padding(horizontal = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Text("TU ENTRETENIMIENTO", color = Soft, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("en un solo lugar", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(6.dp))
                            Box(
                                Modifier.fillMaxWidth().height(155.dp)
                                    .background(Brush.linearGradient(listOf(Color(0xFF594300), Panel, Night)), RoundedCornerShape(22.dp))
                                    .padding(20.dp)
                            ) {
                                Column(Modifier.align(Alignment.CenterStart)) {
                                    Text("BIENVENIDO A", color = Gold, fontWeight = FontWeight.Bold)
                                    Text("NiqTV", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Black)
                                    Text("Canales • Deportes • Cine • Series", color = Soft, fontSize = 11.sp)
                                }
                            }
                        }
                        item { Text("Canales en vivo", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                        items(catalog.filter { it.category == "TV en vivo" }) { entry ->
                            MediaRow(entry) { playing = entry }
                        }
                        item { Text("Deportes", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                        val sports = catalog.filter { it.category == "Deportes" }
                        if (sports.isEmpty()) {
                            item {
                                Text(
                                    if (catalogLoading) "Buscando señales deportivas gratuitas..."
                                    else "Todavía no hay una señal deportiva gratuita con reproducción directa y derechos confirmados para esta región.",
                                    color = Soft,
                                    fontSize = 12.sp
                                )
                            }
                        } else {
                            items(sports) { entry -> MediaRow(entry) { playing = entry } }
                        }
                        item { Text("Películas", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                        items(catalog.filter { it.category == "Películas" }) { entry ->
                            MediaRow(entry) { playing = entry }
                        }
                        item { Text("Series", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                        val series = catalog.filter { it.category == "Series" }
                        if (series.isEmpty()) {
                            item {
                                Text(
                                    if (catalogLoading) "Cargando series gratuitas..."
                                    else "No hay series libres disponibles en este momento.",
                                    color = Soft,
                                    fontSize = 12.sp
                                )
                            }
                        } else {
                            items(series) { entry -> MediaRow(entry) { playing = entry } }
                        }
                    }
                } else {
                    val visible = catalog.filter { entry ->
                        val categoryMatches = when (page) {
                            "TV en vivo" -> entry.category == "TV en vivo"
                            "Películas" -> entry.category == "Películas"
                            "Deportes" -> entry.category == "Deportes"
                            "Series" -> entry.category == "Series"
                            else -> false
                        }
                        categoryMatches && entry.name.contains(search, ignoreCase = true)
                    }
                    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
                        Text(page, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            placeholder = { Text("Buscar en ${page.lowercase()}") },
                            leadingIcon = { Icon(Icons.Default.Search, null) }
                        )
                        Spacer(Modifier.height(10.dp))
                        if (visible.isEmpty()) {
                            Text(
                                if (catalogLoading) "Cargando catálogo gratuito..."
                                else if (page == "Deportes") "Aún no hay una señal deportiva gratuita con reproducción directa y derechos confirmados para esta región."
                                else if (page == "Series") "No hay episodios libres disponibles en este momento."
                                else "No hay contenido disponible en esta sección por ahora.",
                                color = Soft
                            )
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(visible, key = { it.id }) { entry -> MediaRow(entry) { playing = entry } }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaRow(entry: MediaEntry, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.PlayCircle, null, tint = Gold)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(entry.name, color = Color.White, fontWeight = FontWeight.Bold)
            Text(entry.description, color = Soft, fontSize = 11.sp)
        }
        Icon(Icons.Default.ChevronRight, null, tint = Gold)
    }
}

@Composable
private fun PlayerPage(entry: MediaEntry, onBack: () -> Unit) {
    val context = LocalContext.current
    var playerError by remember(entry.url) { mutableStateOf<String?>(null) }
    val player = remember(entry.url) {
        ExoPlayer.Builder(context).build().apply {
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    playerError = "Esta transmisión no está disponible ahora o el proveedor no permite reproducción integrada."
                }
            })
            setMediaItem(MediaItem.fromUri(Uri.parse(entry.url)))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Volver", tint = Gold) }
            Column {
                Text(entry.name, color = Color.White, fontWeight = FontWeight.Bold)
                Text(entry.category, color = Soft, fontSize = 11.sp)
            }
        }
        AndroidView(
            factory = { ctx -> PlayerView(ctx).apply {
                this.player = player
                useController = true
                setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
            } },
            update = { it.player = player },
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
        )
        Spacer(Modifier.height(12.dp))
        if (playerError != null) Text(playerError!!, color = Color(0xFFFF8A80), fontSize = 13.sp)
        else Text("Reproducción dentro de NiqTV.", color = Soft, fontSize = 12.sp)
    }
}
