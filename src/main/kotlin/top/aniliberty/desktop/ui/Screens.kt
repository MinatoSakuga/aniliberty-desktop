package top.aniliberty.desktop.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.aniliberty.desktop.data.*

@Composable
fun HomeScreen(repo: Repository, openDetail: (Int) -> Unit, play: (Int, Double) -> Unit) {
    val home by repo.home.collectAsState()
    val releases by repo.releases.collectAsState()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp)) {
        val heroItems = home.hero.mapNotNull { releases[it] }
        if (heroItems.isNotEmpty()) {
            HeroCarousel(heroItems, onWatch = { r ->
                val first = repo.episodes(r.id).firstOrNull()
                if (first != null) play(r.id, first.ordinal) else openDetail(r.id)
            }, onOpen = { openDetail(it) })
        } else if (home.loading) LoadingState()

        if (home.offline) Text("Нет соединения — показываем сохранённый каталог", color = TextDim, fontSize = 12.sp, fontFamily = AppFont, modifier = Modifier.padding(top = 10.dp))

        if (home.hero.size > 1) {
            SectionHeader("Рекомендуем")
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                home.hero.drop(1).mapNotNull { releases[it] }.forEach { r ->
                    ReleaseCard(r, { openDetail(r.id) }, Modifier.padding(end = 12.dp))
                }
            }
        }
        SectionHeader("Последние обновления")
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            home.latest.mapNotNull { releases[it] }.distinctBy { it.id }.forEach { r ->
                ReleaseCard(r, { openDetail(r.id) }, Modifier.padding(end = 12.dp), badge = r.latestEpisode?.let { "Серия ${it.number}" })
            }
        }
        if (home.schedule.isNotEmpty()) {
            SectionHeader("Расписание недели", subtitle = "новые серии")
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                home.schedule.forEach { item ->
                    ReleaseCard(item.release, { openDetail(item.release.id) }, Modifier.padding(end = 12.dp),
                        badge = when { item.complete -> "Сезон целиком"; item.published != null -> "Новая серия"; else -> "Серия ${item.next ?: "?"}" })
                }
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun HeroCarousel(items: List<Release>, onWatch: (Release) -> Unit, onOpen: (Int) -> Unit) {
    var index by remember { mutableStateOf(0) }
    val count = items.size
    LaunchedEffect(count) { while (true) { delay(7000); index = (index + 1) % count } }
    Box(Modifier.fillMaxWidth().padding(top = 20.dp).height(330.dp).clip(RoundedCornerShape(18.dp)).background(SurfaceDark)) {
        Crossfade(targetState = index, modifier = Modifier.matchParentSize(), animationSpec = tween(650)) { i ->
            HeroSlide(items[i], onWatch, onOpen)
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(count) { i ->
                Box(Modifier.height(7.dp).width(if (i == index) 20.dp else 7.dp).clip(RoundedCornerShape(4.dp))
                    .background(if (i == index) BrandRed else Color.White.copy(alpha = .45f))
                    .clickable { index = i })
            }
        }
    }
}

@Composable
private fun HeroSlide(release: Release, onWatch: (Release) -> Unit, onOpen: (Int) -> Unit) {
    Box(Modifier.fillMaxSize()) {
        val wide = release.wideArt
        if (wide != null) {
            PosterImage(wide, Modifier.matchParentSize(), corner = 0.dp)
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(Color(0xE6101113), Color(0x66101113), Color(0x22101113)))))
        } else {
            Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(300.dp)) {
                PosterImage(imageUrl(release.poster), Modifier.fillMaxSize(), corner = 0.dp)
            }
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(Color(0xFF101113), Color(0xCC101113), Color(0x33101113)))))
        }
        Column(Modifier.align(Alignment.CenterStart).padding(30.dp).widthIn(max = 640.dp)) {
            Text(release.name.main, color = OnImageColor, fontSize = 27.sp, fontWeight = FontWeight.Bold, fontFamily = AppFont, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 32.sp)
            Text(releaseMeta(release), color = Color(0xFFD2D3D8), fontSize = 13.sp, fontFamily = AppFont, modifier = Modifier.padding(top = 8.dp))
            release.description?.let {
                Text(it, color = Color(0xFFD2D3D8), fontSize = 12.sp, fontFamily = AppFont, maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = 16.sp, modifier = Modifier.padding(top = 10.dp).widthIn(max = 540.dp))
            }
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrimaryButton("Смотреть") { onWatch(release) }
                GhostButton("Подробнее") { onOpen(release.id) }
            }
        }
    }
}

@Composable
fun CatalogScreen(repo: Repository, openDetail: (Int) -> Unit) {
    val catalog by repo.catalog.collectAsState()
    val releases by repo.releases.collectAsState()
    val types = listOf("" to "Все", "TV" to "TV", "MOVIE" to "Фильмы", "OVA" to "OVA", "ONA" to "ONA", "SPECIAL" to "Спешлы")
    val sorts = listOf("FRESH_AT_DESC" to "Свежие", "YEAR_DESC" to "По году", "RATING_DESC" to "По рейтингу", "YEAR_ASC" to "Старые")

    LaunchedEffect(Unit) { if (catalog.ids.isEmpty()) repo.loadCatalog() }

    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Каталог", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = AppFont)
            Spacer(Modifier.weight(1f))
            var sortOpen by remember { mutableStateOf(false) }
            Box {
                GhostButton(sorts.firstOrNull { it.first == catalog.filter.sort }?.second ?: "Сортировка") { sortOpen = true }
                DropdownMenu(sortOpen, { sortOpen = false }) {
                    sorts.forEach { (key, title) -> DropdownMenuItem(text = { Text(title, fontFamily = AppFont) }, onClick = {
                        sortOpen = false; repo.loadCatalog(true, catalog.filter.copy(sort = key))
                    }) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            types.forEach { (key, title) -> Chip(title, catalog.filter.type == key) { repo.loadCatalog(true, catalog.filter.copy(type = key)) } }
            Spacer(Modifier.weight(1f))
            Chip("Онгоинги", catalog.filter.ongoing) { repo.loadCatalog(true, catalog.filter.copy(ongoing = !catalog.filter.ongoing)) }
        }

        if (catalog.loading && catalog.ids.isEmpty()) LoadingState()
        else if (catalog.ids.isEmpty()) EmptyState("Ничего не нашлось")
        else {
            LazyVerticalGrid(GridCells.Adaptive(150.dp), modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                items(catalog.ids.distinct()) { id ->
                    releases[id]?.let { ReleaseCard(it, { openDetail(id) }) }
                }
            }
            if (catalog.page < catalog.pages) Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.Center) {
                GhostButton(if (catalog.loading) "Загружаем…" else "Показать ещё") { if (!catalog.loading) repo.loadCatalog(false) }
            }
        }
    }
}

@Composable
fun SearchScreen(repo: Repository, openDetail: (Int) -> Unit) {
    val search by repo.search.collectAsState()
    val releases by repo.releases.collectAsState()
    var query by remember { mutableStateOf(search.query) }

    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Поиск", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = AppFont)
        }
        OutlinedTextField(query, { query = it; repo.search(it) }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            placeholder = { Text("Название тайтла…", fontFamily = AppFont, color = TextDim) },
            singleLine = true, shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = BrandRed, unfocusedBorderColor = GlassBorder, focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary, cursorColor = BrandRed))

        if (query.trim().length < 2) {
            EmptyState("Введите хотя бы две буквы — ищем по всем тайтлам, включая 18+")
        } else if (search.ids.isEmpty() && !search.loading) {
            EmptyState("Ничего не нашлось")
        } else {
            Text(if (search.remote) "Результаты на сайте" else "Совпадения в сохранённом каталоге", color = TextDim, fontSize = 11.sp, fontFamily = AppFont, modifier = Modifier.padding(top = 12.dp))
            LazyVerticalGrid(GridCells.Adaptive(150.dp), modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                items(search.ids.distinct()) { id -> releases[id]?.let { ReleaseCard(it, { openDetail(id) }) } }
            }
        }
    }
}

@Composable
fun LibraryScreen(repo: Repository, openDetail: (Int) -> Unit) {
    val library by repo.library.collectAsState()
    val releases by repo.releases.collectAsState()
    val settings by repo.settings.collectAsState()
    var tab by remember { mutableStateOf("favorite") }
    var asList by remember { mutableStateOf(false) }
    val tabs = listOf("favorite" to "Избранное") + Rules.collectionTabOrder(settings.tabOrder).map { key ->
        key to (CollectionKind.entries.firstOrNull { it.key == key }?.title ?: key)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Моя библиотека", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = AppFont)
            Spacer(Modifier.weight(1f))
            if (tab == "favorite") GhostButton(if (settings.favoritesNewestFirst) "Сначала новые" else "Сначала старые") {
                repo.store.updateSettings { it.copy(favoritesNewestFirst = !it.favoritesNewestFirst) }
            }
            Spacer(Modifier.width(8.dp))
            GhostButton(if (asList) "Плитками" else "Списком") { asList = !asList }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tabs.forEach { (key, title) -> Chip(title, tab == key) { tab = key } }
        }

        val ids = when (tab) {
            "favorite" -> Rules.displayFavorites(library.favoriteOrder.ifEmpty { library.collections["favorite"].orEmpty() }, settings.favoritesNewestFirst)
            else -> library.collections[tab].orEmpty()
        }
        if (ids.isEmpty()) {
            EmptyState(when (tab) {
                "favorite" -> "В избранном пока пусто — добавляйте тайтлы звёздочкой"
                else -> "В коллекции пока пусто"
            })
        } else if (asList) {
            LazyVerticalGrid(GridCells.Fixed(1), modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                items(ids.distinct()) { id -> releases[id]?.let { ReleaseRow(it, { openDetail(id) }) } }
            }
        } else {
            LazyVerticalGrid(GridCells.Adaptive(150.dp), modifier = Modifier.weight(1f), contentPadding = PaddingValues(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                items(ids.distinct()) { id -> releases[id]?.let { ReleaseCard(it, { openDetail(id) }) } }
            }
        }
    }
}

@Composable
fun ScheduleScreen(repo: Repository, openDetail: (Int) -> Unit) {
    val home by repo.home.collectAsState()
    val releases by repo.releases.collectAsState()
    val library by repo.library.collectAsState()
    val days = listOf("Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье")

    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 18.dp)) {
            Text("Расписание", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = AppFont)
        }
        if (home.schedule.isEmpty()) EmptyState("Расписание недели пока не загрузилось")
        else {
            val grouped = home.schedule.groupBy { it.release.publishDay?.value ?: 0 }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
                (1..7).plus(0).forEach { day ->
                    val items = grouped[day] ?: return@forEach
                    SectionHeader(if (day in 1..7) days[day - 1] else "Другое", subtitle = "${items.size} тайтл(ов)")
                    items.forEach { item ->
                        val r = item.release
                        val reminded = r.id in library.reminders
                        ReleaseRow(r, { openDetail(r.id) },
                            subtitle = when {
                                item.complete -> "Сезон вышел целиком"
                                item.published != null -> "Вышла ${item.published.number} серия"
                                else -> "Следующая серия: ${item.next ?: "скоро"}"
                            },
                            tail = {
                                val shape = RoundedCornerShape(9.dp)
                                Box(Modifier.clip(shape).background(if (reminded) BrandRed.copy(alpha = .18f) else GlassFill).clickable { repo.toggleReminder(r.id) }.padding(8.dp)) {
                                    Icon(if (reminded) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone, null, tint = if (reminded) BrandRed else TextDim, modifier = Modifier.size(18.dp))
                                }
                            })
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileScreen(repo: Repository, openDetail: (Int) -> Unit) {
    val auth by repo.auth.collectAsState()
    val library by repo.library.collectAsState()
    val releases by repo.releases.collectAsState()
    val settings by repo.settings.collectAsState()
    val sync by repo.sync.collectAsState()
    val scope = rememberCoroutineScope()
    var login by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 18.dp)) {
            Text("Профиль", color = TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, fontFamily = AppFont)
        }

        val profile = auth.profile
        val score = Rules.profileScore(library)
        val level = Rules.profileLevel(score)

        val shape = RoundedCornerShape(16.dp)
        Row(Modifier.fillMaxWidth().padding(top = 14.dp).clip(shape).background(GlassFill).border(1.dp, GlassBorder, shape).padding(22.dp), verticalAlignment = Alignment.CenterVertically) {
            if (profile?.avatar != null) PosterImage(imageUrl(profile.avatar), Modifier.size(84.dp), corner = 42.dp)
            else Avatar(profile?.displayName ?: "Г", Modifier.size(84.dp))
            Column(Modifier.padding(start = 18.dp)) {
                Text(profile?.displayName ?: "Гость", color = TextPrimary, fontSize = 21.sp, fontWeight = FontWeight.Bold, fontFamily = AppFont)
                Text(ProfileRules.levelTitle(level) + " · уровень $level", color = BrandRed, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = AppFont, modifier = Modifier.padding(top = 3.dp))
                Text(sync.label, color = TextDim, fontSize = 11.sp, fontFamily = AppFont, modifier = Modifier.padding(top = 4.dp))
                Box(Modifier.padding(top = 10.dp).width(260.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(SurfaceHigh)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(Rules.levelProgress(score)).clip(RoundedCornerShape(3.dp)).background(BrandRed))
                }
                Text("$score очков · до следующего уровня ${ProfileRules.scoreToNext(score)}", color = TextDim, fontSize = 10.sp, fontFamily = AppFont, modifier = Modifier.padding(top = 5.dp))
            }
            Spacer(Modifier.weight(1f))
            if (profile != null) GhostButton("Выйти") { repo.logout() }
        }

        val stats = ProfileRules.stats(library, false, settings.installedAt)
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("${settings.statTitles.coerceAtLeast(stats.uniqueTitles)}", "тайтлов", Modifier.weight(1f))
            StatTile("${settings.statOpened.coerceAtLeast(stats.opened)}", "серий открыто", Modifier.weight(1f))
            StatTile("${(settings.statMinutes / 60).coerceAtLeast(stats.hours.toLong())}", "часов", Modifier.weight(1f))
            StatTile("${stats.favorites}", "в избранном", Modifier.weight(1f))
            StatTile("${stats.streakDays}", "дней подряд", Modifier.weight(1f))
        }

        if (profile == null) {
            SectionHeader("Вход в аккаунт", subtitle = "пароль, код или ВКонтакте")
            Column(Modifier.fillMaxWidth(0.5f).clip(shape).background(GlassFill).border(1.dp, GlassBorder, shape).padding(20.dp)) {
                OutlinedTextField(login, { login = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("Логин или почта", fontFamily = AppFont, color = TextDim) }, singleLine = true, shape = RoundedCornerShape(10.dp), colors = authFieldColors())
                OutlinedTextField(password, { password = it }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), placeholder = { Text("Пароль", fontFamily = AppFont, color = TextDim) }, singleLine = true, shape = RoundedCornerShape(10.dp), colors = authFieldColors())
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    PrimaryButton(if (auth.busy) "Входим…" else "Войти", enabled = !auth.busy && login.isNotBlank()) {
                        scope.launch { runCatching { repo.login(login, password) } }
                    }
                    GhostButton("Войти через ВК") { repo.startVk { url -> runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI(url)) } } }
                }
                if (auth.error.isNotBlank()) Text(auth.error, color = BrandRed, fontSize = 12.sp, fontFamily = AppFont, modifier = Modifier.padding(top = 10.dp))
                Text("Аккаунт синхронизирует избранное, коллекции и прогресс просмотра.", color = TextDim, fontSize = 11.sp, fontFamily = AppFont, modifier = Modifier.padding(top = 10.dp))
            }
        }

        val recent = library.history.values.sortedByDescending { it.updatedAt }.take(6)
        if (recent.isNotEmpty()) {
            SectionHeader("Продолжить просмотр")
            recent.forEach { entry ->
                releases[entry.releaseId]?.let { r ->
                    ReleaseRow(r, { openDetail(r.id) }, subtitle = "Серия ${entry.ordinal.toInt()} · ${formatTime(entry.time)}")
                }
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun authFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = BrandRed, unfocusedBorderColor = GlassBorder,
    focusedTextColor = TextPrimary, unfocusedTextColor = TextPrimary, cursorColor = BrandRed
)
