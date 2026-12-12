package top.aniliberty.desktop.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jetbrains.skia.Image
import java.util.concurrent.ConcurrentHashMap

/** Простая загрузка постеров: OkHttp + Skia, с кэшем в памяти. */
object Images {
    private val client = OkHttpClient.Builder().build()
    private val cache = ConcurrentHashMap<String, ImageBitmap>()

    suspend fun get(url: String): ImageBitmap? = cache[url] ?: withContext(Dispatchers.IO) {
        runCatching {
            val bytes = client.newCall(Request.Builder().url(url).build()).execute().use { it.body!!.bytes() }
            Image.makeFromEncoded(bytes).toComposeImageBitmap().also { cache[url] = it }
        }.getOrNull()
    }
}

@Composable
fun PosterImage(url: String?, modifier: Modifier = Modifier, corner: Dp = 12.dp) {
    var bitmap by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) { if (url != null) bitmap = Images.get(url) }
    Box(modifier.clip(RoundedCornerShape(corner)).background(SurfaceHigh)) {
        bitmap?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}
