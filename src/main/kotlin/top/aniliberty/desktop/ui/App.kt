package top.aniliberty.desktop.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.aniliberty.desktop.data.PlayerRequest
import top.aniliberty.desktop.data.Repository

private class NavItem(val title: String, val icon: ImageVector)

private val navItems = listOf(
    NavItem("Главная", Icons.Rounded.Home),
    NavItem("Каталог", Icons.Rounded.GridView),
    NavItem("Поиск", Icons.Rounded.Search),
    NavItem("Избранное", Icons.Rounded.Favorite),
    NavItem("Расписание", Icons.Rounded.Schedule),
    NavItem("Профиль", Icons.Rounded.Person),
)

@Composable
fun App(repo: Repository, toggleFullscreen: () -> Unit = {}) {
    var tab by remember { mutableStateOf(0) }
    var detailId by remember { mutableStateOf<Int?>(null) }
    var playerRequest by remember { mutableStateOf<PlayerRequest?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { repo.messages.collect { toast = it } }
    LaunchedEffect(toast) { if (toast != null) { delay(2600); toast = null } }

    fun play(id: Int, ordinal: Double) {
        scope.launch {
            runCatching { playerRequest = repo.playable(id, ordinal) }
                .onFailure { toast = repo.errorMessage(it) }
        }
    }

    Box(Modifier.fillMaxSize().background(BgColor)) {
        Row(Modifier.fillMaxSize()) {
            // Боковая навигация
            val appSettings by repo.settings.collectAsState()
            val sidebarExpanded = appSettings.sidebarExpanded
            val sidebarWidth by animateDpAsState(if (sidebarExpanded) 196.dp else 64.dp, label = "sidebar")
            Column(Modifier.width(sidebarWidth).fillMaxHeight().background(SurfaceDark).padding(vertical = 18.dp, horizontal = 10.dp)) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                        repo.store.updateSettings { it.copy(sidebarExpanded = !it.sidebarExpanded) }
                    }.padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(BrandRed), contentAlignment = Alignment.Center) {
                        Text("A", color = androidx.compose.ui.graphics.Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = AppFont)
                    }
                    if (sidebarExpanded) {
                        Text("AniLiberty", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, fontFamily = AppFont, modifier = Modifier.padding(start = 10.dp))
                        Spacer(Modifier.weight(1f))
                        Icon(Icons.Rounded.ChevronLeft, null, tint = TextDim, modifier = Modifier.size(16.dp))
                    }
                }
                navItems.forEachIndexed { index, item ->
                    val selected = detailId == null && tab == index
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp)
                            .clip(ButtonShape)
                            .background(if (selected) BrandRed else androidx.compose.ui.graphics.Color.Transparent)
                            .clickable { tab = index; detailId = null }
                            .padding(horizontal = if (sidebarExpanded) 12.dp else 0.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = if (sidebarExpanded) Arrangement.Start else Arrangement.Center
                    ) {
                        Icon(item.icon, null, tint = if (selected) androidx.compose.ui.graphics.Color.White else TextDim, modifier = Modifier.size(19.dp))
                        if (sidebarExpanded) Text(item.title.uppercase(), color = if (selected) androidx.compose.ui.graphics.Color.White else TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = AppFont, letterSpacing = 0.7.sp, modifier = Modifier.padding(start = 11.dp))
                    }
                }
            }

            Box(Modifier.weight(1f).fillMaxHeight()) {
                val openDetail: (Int) -> Unit = { detailId = it }
                when {
                    detailId != null -> DetailScreen(repo, detailId!!, openDetail = { detailId = it }, play = ::play, onBack = { detailId = null })
                    tab == 0 -> HomeScreen(repo, openDetail, ::play)
                    tab == 1 -> CatalogScreen(repo, openDetail)
                    tab == 2 -> SearchScreen(repo, openDetail)
                    tab == 3 -> LibraryScreen(repo, openDetail)
                    tab == 4 -> ScheduleScreen(repo, openDetail)
                    tab == 5 -> ProfileScreen(repo, openDetail)
                }

                toast?.let { message ->
                    Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp).clip(RoundedCornerShape(11.dp)).background(SurfaceHigh).padding(horizontal = 18.dp, vertical = 10.dp)) {
                        Text(message, color = TextPrimary, fontSize = 12.sp, fontFamily = AppFont)
                    }
                }
            }
        }

        // Плеер — поверх всего окна
        playerRequest?.let { request ->
            PlayerScreen(
                repo = repo,
                request = request,
                onClose = { playerRequest = null },
                onPrev = {
                    val eps = repo.episodes(request.releaseId)
                    val i = eps.indexOfFirst { it.ordinal == request.episode.ordinal }
                    if (i > 0) play(request.releaseId, eps[i - 1].ordinal)
                },
                onNext = {
                    val eps = repo.episodes(request.releaseId)
                    val i = eps.indexOfFirst { it.ordinal == request.episode.ordinal }
                    if (i in 0 until eps.size - 1) play(request.releaseId, eps[i + 1].ordinal)
                },
                toggleFullscreen = toggleFullscreen,
            )
        }
    }
}
