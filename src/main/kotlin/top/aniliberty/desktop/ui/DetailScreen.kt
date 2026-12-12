package top.aniliberty.desktop.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.aniliberty.desktop.data.*

@Composable
fun DetailScreen(repo: Repository, releaseId: Int, openDetail: (Int) -> Unit, play: (Int, Double) -> Unit, onBack: () -> Unit) {
    val details by repo.details.collectAsState()
    val releases by repo.releases.collectAsState()
    val library by repo.library.collectAsState()
    LaunchedEffect(releaseId) { runCatching { repo.ensureDetail(releaseId) } }

    val release = details[releaseId] ?: releases[releaseId]
    if (release == null) { EmptyState("Загружаем карточку…"); return }

    val episodes = Rules.releasedEpisodes(details[releaseId])
    val parts = Franchise.parts(releases.values + details.values, release)
    val favorite = releaseId in library.collections["favorite"].orEmpty()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.clip(ButtonShape).background(SurfaceHigh).clickable(onClick = onBack).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.ArrowBack, null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                Text("Назад".uppercase(), color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, letterSpacing = 0.7.sp, modifier = Modifier.padding(start = 7.dp))
            }
        }

        Row(Modifier.fillMaxWidth().padding(top = 14.dp)) {
            PosterImage(imageUrl(release.poster), Modifier.size(252.dp, 356.dp))
            Column(Modifier.weight(1f).padding(start = 24.dp)) {
                Text(release.name.main, color = TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = 29.sp)
                Text(releaseMeta(release), color = TextSecondary, fontSize = 13.sp, fontFamily = Manrope, modifier = Modifier.padding(top = 8.dp))
                if (release.genres.isNotEmpty()) {
                    Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        release.genres.forEach { Chip(it.name) }
                    }
                }
                val voices = Rules.voiceActors(release)
                if (voices.isNotEmpty()) Text("Озвучка: " + voices.take(4).joinToString(", "), color = TextDim, fontSize = 11.sp, fontFamily = Manrope, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
                release.description?.let {
                    Text(it, color = TextSecondary, fontSize = 12.sp, fontFamily = Manrope, lineHeight = 17.sp, maxLines = 8, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 12.dp))
                }
                Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    val firstUnwatched = episodes.firstOrNull { !repo.isWatched(releaseId, it.ordinal) } ?: episodes.firstOrNull()
                    PrimaryButton("Смотреть") { firstUnwatched?.let { play(releaseId, it.ordinal) } }
                    Row(Modifier.height(42.dp).clip(ButtonShape).background(if (favorite) BrandRed else SurfaceHigh)
                        .clickable { repo.toggleFavorite(releaseId) }.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text((if (favorite) "В избранном" else "В избранное").uppercase(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, letterSpacing = 0.7.sp, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }

        if (parts.size > 1) {
            SectionHeader("Части франшизы", subtitle = "${parts.size} тайтлов")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                parts.forEach { p ->
                    Box(Modifier.background(if (p.id == releaseId) BrandRed.copy(alpha = .12f) else Color.Transparent, RoundedCornerShape(12.dp))) {
                        ReleaseCard(p, { openDetail(p.id) })
                    }
                }
            }
        }

        SectionHeader("Серии", subtitle = if (episodes.isNotEmpty()) "${episodes.size} вышло" else null)
        if (episodes.isEmpty()) {
            if (details[releaseId]?.episodes == null) LoadingState() else EmptyState("Серии пока не вышли")
        } else {
            LazyVerticalGrid(GridCells.Adaptive(260.dp), modifier = Modifier.heightIn(max = 520.dp), contentPadding = PaddingValues(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(episodes) { ep ->
                    val watched = repo.isWatched(releaseId, ep.ordinal)
                    Row(Modifier.fillMaxWidth().clip(ButtonShape).background(if (watched) BrandRed.copy(alpha = .12f) else SurfaceHigh).clickable { play(releaseId, ep.ordinal) }.padding(horizontal = 10.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.height(32.dp).clip(ButtonShape).background(BrandRed).padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
                            Text("Серия ${ep.number}".uppercase(), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = Manrope, letterSpacing = 0.6.sp)
                        }
                        Column(Modifier.weight(1f).padding(start = 11.dp)) {
                            Text(ep.name ?: "Серия ${ep.number}", color = TextPrimary, fontSize = 12.sp, fontFamily = Manrope, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            ep.duration?.let { Text(formatTime(it), color = TextDim, fontSize = 10.sp, fontFamily = Manrope, modifier = Modifier.padding(top = 2.dp)) }
                        }
                        if (watched) Icon(Icons.Rounded.CheckCircle, null, tint = BrandRed, modifier = Modifier.size(17.dp))
                        else Icon(Icons.Rounded.PlayArrow, null, tint = TextDim, modifier = Modifier.size(17.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}
