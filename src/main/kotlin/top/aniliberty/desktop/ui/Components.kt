package top.aniliberty.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
fun SectionHeader(title: String, modifier: Modifier = Modifier, subtitle: String? = null) {
    Row(modifier.fillMaxWidth().padding(top = 18.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold, fontFamily = AppFont)
        if (subtitle != null) Text(subtitle, color = TextDim, fontSize = 12.sp, fontFamily = AppFont, modifier = Modifier.padding(start = 10.dp))
    }
}

fun releaseMeta(r: Release): String = listOfNotNull(
    r.year?.toString(),
    r.type?.value,
    r.ageRating.label.takeIf { it.isNotBlank() },
    r.shikimori?.rating?.let { "★ ${"%.1f".format(it)}" }
).joinToString(" · ")

/** Постер-карточка для сеток. */
@Composable
fun ReleaseCard(release: Release, onClick: () -> Unit, modifier: Modifier = Modifier, badge: String? = null) {
    Column(modifier.width(150.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().height(232.dp)) {
            PosterImage(imageUrl(release.poster), Modifier.fillMaxSize())
            if (badge != null) Box(Modifier.align(Alignment.TopStart).padding(8.dp).clip(RoundedCornerShape(7.dp)).background(BrandRed).padding(horizontal = 7.dp, vertical = 3.dp)) {
                Text(badge, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = AppFont)
            }
        }
        Text(release.name.main, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = AppFont, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 15.sp, modifier = Modifier.padding(top = 7.dp))
        Text(releaseMeta(release), color = TextSecondary, fontWeight = FontWeight.Medium, fontSize = 11.sp, fontFamily = AppFont, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
    }
}

/** Строка-список: постер сбоку, текст справа (как в «Избранном» на телефоне). */
@Composable
fun ReleaseRow(release: Release, onClick: () -> Unit, modifier: Modifier = Modifier, tail: @Composable (() -> Unit)? = null, subtitle: String? = null) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(6.dp), verticalAlignment = Alignment.Top) {
        PosterImage(imageUrl(release.poster), Modifier.size(84.dp, 124.dp), corner = 10.dp)
        Column(Modifier.weight(1f).padding(start = 12.dp, top = 2.dp)) {
            Text(release.name.main, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold, fontFamily = AppFont, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 17.sp)
            Text(releaseMeta(release), color = TextSecondary, fontWeight = FontWeight.Medium, fontSize = 11.sp, fontFamily = AppFont, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            if (subtitle != null) Text(subtitle, color = BrandRed, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, fontFamily = AppFont, maxLines = 1, modifier = Modifier.padding(top = 5.dp))
            else release.description?.let {
                Text(it, color = TextDim, fontSize = 11.sp, fontFamily = AppFont, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 14.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
        if (tail != null) Box(Modifier.padding(start = 8.dp, top = 2.dp)) { tail() }
    }
}

@Composable
fun Chip(text: String, selected: Boolean = false, onClick: (() -> Unit)? = null) {
    Box(
        Modifier.clip(ButtonShape)
            .background(if (selected) BrandRed else SurfaceHigh)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 13.dp, vertical = 8.dp)
    ) {
        Text(text.uppercase(), color = if (selected) Color.White else TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = AppFont, letterSpacing = 0.7.sp)
    }
}

/** Кнопки в стиле AniLibrix: плоские, скругление 5dp, ЗАГЛАВНЫЕ, жирные. */
val ButtonShape = RoundedCornerShape(5.dp)

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.height(42.dp).clip(ButtonShape)
            .background(if (enabled) BrandRed else BrandRed.copy(alpha = .35f))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text.uppercase(), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = AppFont, letterSpacing = 0.8.sp)
    }
}

@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.height(42.dp).clip(ButtonShape)
            .background(if (enabled) SurfaceHigh else SurfaceHigh.copy(alpha = .5f))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text.uppercase(), color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = AppFont, letterSpacing = 0.8.sp)
    }
}

@Composable
fun StatTile(value: String, label: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Column(modifier.clip(shape).background(GlassFill).border(1.dp, GlassBorder, shape).padding(horizontal = 16.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold, fontFamily = AppFont)
        Text(label, color = TextDim, fontSize = 10.sp, fontFamily = AppFont, modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
        Text(text, color = TextDim, fontSize = 13.sp, fontFamily = AppFont)
    }
}

@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
        Text("Загружаем…", color = TextDim, fontSize = 13.sp, fontFamily = AppFont)
    }
}

@Composable
fun Avatar(name: String, modifier: Modifier = Modifier) {
    Box(modifier.clip(CircleShape).background(SurfaceHigh), contentAlignment = Alignment.Center) {
        Text(name.take(1).uppercase(), color = BrandRed, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = AppFont)
    }
}
