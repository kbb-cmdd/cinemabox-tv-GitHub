package tv.cinemabox.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import androidx.tv.material3.darkColorScheme
import coil.compose.SubcomposeAsyncImage
import kotlinx.coroutines.launch
import org.json.JSONArray

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = android.graphics.Color.rgb(8, 13, 22)
        window.navigationBarColor = android.graphics.Color.rgb(8, 13, 22)
        setContent { CinemaBoxTheme { CinemaBoxApp() } }
    }
}

private enum class AppPage {
    HOME, CATALOG, DOCUMENTARIES, ANIMATION, SEARCH,
    FAVORITES, LATER, HISTORY, SERVICES, SETTINGS, DETAILS
}

private data class NavEntry(val title: String, val symbol: String, val page: AppPage)

private val mainNavigation = listOf(
    NavEntry("Главная", "⌂", AppPage.HOME),
    NavEntry("Все фильмы", "▤", AppPage.CATALOG),
    NavEntry("Архив и хроника", "◫", AppPage.DOCUMENTARIES),
    NavEntry("Анимация", "✦", AppPage.ANIMATION),
    NavEntry("Поиск", "⌕", AppPage.SEARCH),
    NavEntry("Видеосервисы", "▷", AppPage.SERVICES)
)

private val SMARTTUBE_PACKAGES = listOf(
    "org.smarttube.stable",
    "org.smarttube.beta",
    "app.smarttube.fdroid"
)
private const val YOUTUBE_TV_PACKAGE = "com.google.android.youtube.tv"
private const val SMARTTUBE_OFFICIAL_URL = "https://smarttubeapp.github.io/"

private fun installedPackage(context: Context, packageName: String): Boolean =
    runCatching { context.packageManager.getPackageInfo(packageName, 0) }.isSuccess

private fun firstInstalledPackage(context: Context, packages: List<String>): String? =
    packages.firstOrNull { installedPackage(context, it) }

private fun launchPackage(context: Context, packageName: String): Boolean =
    runCatching {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: return@runCatching false
        context.startActivity(launchIntent)
        true
    }.getOrDefault(false)

private fun openWebPage(context: Context, url: String): Boolean =
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        true
    }.getOrDefault(false)

private val libraryNavigation = listOf(
    NavEntry("Избранное", "♡", AppPage.FAVORITES),
    NavEntry("Смотреть позже", "◷", AppPage.LATER),
    NavEntry("История", "↺", AppPage.HISTORY)
)

@Composable
private fun CinemaBoxTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF72BEFF),
            onPrimary = Color(0xFF061727),
            secondary = Color(0xFF8EC8F2),
            onSecondary = Color(0xFF071827),
            background = Color(0xFF080D16),
            onBackground = Color(0xFFF4F7FC),
            surface = Color(0xFF111B2A),
            onSurface = Color(0xFFF4F7FC),
            surfaceVariant = Color(0xFF1A2A3D),
            onSurfaceVariant = Color(0xFFB4C1D0)
        ),
        content = content
    )
}

@Composable
private fun CinemaBoxApp() {
    val context = LocalContext.current
    val catalog = remember { CatalogRepository() }
    val library = remember { LibraryStore(context) }
    val scope = rememberCoroutineScope()

    var page by remember { mutableStateOf(AppPage.HOME) }
    var pageBeforeDetails by remember { mutableStateOf(AppPage.HOME) }
    var selectedFilm by remember { mutableStateOf<Film?>(null) }

    var popular by remember { mutableStateOf(library.cachedCatalog(LibraryStore.CATALOG_POPULAR)) }
    var newest by remember { mutableStateOf(library.cachedCatalog(LibraryStore.CATALOG_NEWEST)) }
    var homeLoading by remember { mutableStateOf(popular.isEmpty() && newest.isEmpty()) }
    var homeError by remember { mutableStateOf<String?>(null) }
    var crashReport by remember { mutableStateOf(CrashReporter.readLastCrash(context)) }

    var listing by remember { mutableStateOf<List<Film>>(emptyList()) }
    var listingLoading by remember { mutableStateOf(false) }
    var listingError by remember { mutableStateOf<String?>(null) }

    var searchText by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<Film>>(emptyList()) }
    var searchLoading by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var searchEnglish by remember { mutableStateOf(false) }

    var libraryRevision by remember { mutableStateOf(0) }
    var playbackBusy by remember { mutableStateOf(false) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) libraryRevision++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun navigate(target: AppPage) {
        page = target
        selectedFilm = null
        playbackError = null
    }

    fun openDetails(film: Film) {
        pageBeforeDetails = page
        selectedFilm = film
        playbackError = null
        page = AppPage.DETAILS
    }

    fun runSearch() {
        val term = searchText.trim()
        if (term.isEmpty()) {
            searchError = "Введи название фильма."
            return
        }
        scope.launch {
            searchLoading = true
            searchError = null
            try {
                searchResults = catalog.search(term, "downloads desc", 50)
                if (searchResults.isEmpty()) searchError = "Ничего не найдено. Попробуй другое название."
            } catch (error: Exception) {
                searchError = error.message ?: "Не удалось выполнить поиск."
                searchResults = emptyList()
            } finally {
                searchLoading = false
            }
        }
    }

    fun playFilm(film: Film) {
        if (!film.hasOpenLicense) {
            playbackError = "Не удалось подтвердить лицензию этого видео. Воспроизведение остановлено."
            return
        }
        scope.launch {
            playbackBusy = true
            playbackError = null
            try {
                val media = catalog.resolvePlayableFile(film.id)
                library.addToHistory(film)
                val subtitleJson = JSONArray().apply {
                    media.subtitles.forEach { track ->
                        put(org.json.JSONObject().apply {
                            put("url", track.url)
                            put("language", track.language)
                            put("mimeType", track.mimeType)
                            put("label", track.label)
                        })
                    }
                }
                val intent = Intent(context, PlayerActivity::class.java).apply {
                    putExtra("title", film.title)
                    putExtra("url", media.url)
                    putExtra("film_id", film.id)
                    putExtra("subtitles_json", subtitleJson.toString())
                    putExtra("resume_ms", library.progress(film.id))
                }
                context.startActivity(intent)
                libraryRevision++
            } catch (error: Exception) {
                playbackError = error.message ?: "Не удалось подготовить видео."
            } finally {
                playbackBusy = false
            }
        }
    }

    suspend fun refreshHome() {
        homeLoading = popular.isEmpty() && newest.isEmpty()
        homeError = null
        var firstError: String? = null

        try {
            val freshPopular = catalog.popular(18)
            popular = freshPopular
            if (freshPopular.isNotEmpty()) {
                library.saveCatalog(LibraryStore.CATALOG_POPULAR, freshPopular)
            }
        } catch (error: Exception) {
            firstError = error.message ?: "Не удалось загрузить популярные фильмы."
        } finally {
            homeLoading = false
        }

        try {
            val freshNewest = catalog.newest(12)
            newest = freshNewest
            if (freshNewest.isNotEmpty()) {
                library.saveCatalog(LibraryStore.CATALOG_NEWEST, freshNewest)
            }
        } catch (error: Exception) {
            if (firstError == null) firstError = error.message ?: "Не удалось обновить новые фильмы."
        }

        if (popular.isEmpty() && newest.isEmpty()) {
            homeError = firstError ?: "Каталог пока недоступен. Проверь подключение и повтори попытку."
        }
    }

    LaunchedEffect(Unit) {
        refreshHome()
    }

    LaunchedEffect(page) {
        when (page) {
            AppPage.CATALOG, AppPage.DOCUMENTARIES, AppPage.ANIMATION -> {
                listingLoading = true
                listingError = null
                try {
                    listing = when (page) {
                        AppPage.DOCUMENTARIES -> catalog.documentaries()
                        AppPage.ANIMATION -> catalog.animation()
                        else -> catalog.popular(60)
                    }
                    if (listing.isEmpty()) listingError = "В этом разделе пока нет подходящих записей."
                } catch (error: Exception) {
                    listing = emptyList()
                    listingError = error.message ?: "Не удалось загрузить раздел."
                } finally {
                    listingLoading = false
                }
            }
            AppPage.FAVORITES -> listing = library.items(LibraryStore.FAVORITES)
            AppPage.LATER -> listing = library.items(LibraryStore.LATER)
            AppPage.HISTORY -> listing = library.items(LibraryStore.HISTORY)
            else -> Unit
        }
    }

    androidx.activity.compose.BackHandler(enabled = page != AppPage.HOME) {
        if (page == AppPage.DETAILS) {
            page = pageBeforeDetails
            selectedFilm = null
        } else {
            page = AppPage.HOME
            selectedFilm = null
        }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF080D16))
    ) {
        Sidebar(
            page = page,
            onNavigate = ::navigate,
            modifier = Modifier.width(226.dp).fillMaxHeight()
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(start = 30.dp, end = 34.dp, top = 22.dp, bottom = 18.dp)
        ) {
            Header(page = page)
            when (page) {
                AppPage.HOME -> HomeScreen(
                    popular = popular,
                    newest = newest,
                    continueWatching = remember(libraryRevision) { library.continueWatching() },
                    loading = homeLoading,
                    error = homeError,
                    onOpenFilm = ::openDetails,
                    onRetry = { scope.launch { refreshHome() } }
                )
                AppPage.CATALOG, AppPage.DOCUMENTARIES, AppPage.ANIMATION,
                AppPage.FAVORITES, AppPage.LATER, AppPage.HISTORY -> ListingScreen(
                    page = page,
                    films = listing,
                    loading = listingLoading,
                    error = listingError,
                    onOpenFilm = ::openDetails,
                    onRetry = {
                        scope.launch {
                            listingLoading = true
                            listingError = null
                            try {
                                listing = when (page) {
                                    AppPage.DOCUMENTARIES -> catalog.documentaries()
                                    AppPage.ANIMATION -> catalog.animation()
                                    AppPage.FAVORITES -> library.items(LibraryStore.FAVORITES)
                                    AppPage.LATER -> library.items(LibraryStore.LATER)
                                    AppPage.HISTORY -> library.items(LibraryStore.HISTORY)
                                    else -> catalog.popular(60)
                                }
                            } catch (failure: Exception) {
                                listingError = failure.message ?: "Не удалось обновить раздел."
                            } finally {
                                listingLoading = false
                            }
                        }
                    }
                )
                AppPage.SEARCH -> SearchScreen(
                    query = searchText,
                    onQueryChange = { searchText = it },
                    results = searchResults,
                    loading = searchLoading,
                    error = searchError,
                    englishKeyboard = searchEnglish,
                    onToggleKeyboard = { searchEnglish = !searchEnglish },
                    onSearch = ::runSearch,
                    onOpenFilm = ::openDetails
                )
                AppPage.SERVICES -> ServicesScreen(
                    smartTubeInstalled = firstInstalledPackage(context, SMARTTUBE_PACKAGES) != null,
                    youtubeInstalled = installedPackage(context, YOUTUBE_TV_PACKAGE),
                    onOpenSmartTube = {
                        val packageName = firstInstalledPackage(context, SMARTTUBE_PACKAGES)
                        if (packageName != null) {
                            if (!launchPackage(context, packageName)) {
                                Toast.makeText(context, "Не удалось открыть SmartTube.", Toast.LENGTH_LONG).show()
                            }
                        } else if (!openWebPage(context, SMARTTUBE_OFFICIAL_URL)) {
                            Toast.makeText(context, "Не удалось открыть официальный сайт SmartTube.", Toast.LENGTH_LONG).show()
                        }
                    },
                    onInstallSmartTube = {
                        if (!openWebPage(context, SMARTTUBE_OFFICIAL_URL)) {
                            Toast.makeText(context, "Не удалось открыть официальный сайт SmartTube.", Toast.LENGTH_LONG).show()
                        }
                    },
                    onOpenYouTube = {
                        if (!launchPackage(context, YOUTUBE_TV_PACKAGE)) {
                            if (!openWebPage(context, "https://www.youtube.com/tv")) {
                                Toast.makeText(context, "YouTube не установлен и браузер недоступен.", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                )
                AppPage.SETTINGS -> SettingsScreen(
                    onClearHistory = {
                        library.clearHistory()
                        libraryRevision++
                    },
                    crashReport = crashReport,
                    onCopyCrashReport = {
                        val report = crashReport ?: CrashReporter.readLastCrash(context)
                        if (report.isNullOrBlank()) {
                            Toast.makeText(context, "Сохранённых ошибок нет.", Toast.LENGTH_SHORT).show()
                        } else {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("CinemaBox crash log", report))
                            Toast.makeText(context, "Журнал сбоя скопирован.", Toast.LENGTH_LONG).show()
                        }
                    },
                    onClearCrashReport = {
                        CrashReporter.clearLastCrash(context)
                        crashReport = null
                    }
                )
                AppPage.DETAILS -> selectedFilm?.let { film ->
                    DetailsScreen(
                        film = film,
                        isFavorite = library.contains(LibraryStore.FAVORITES, film.id),
                        isLater = library.contains(LibraryStore.LATER, film.id),
                        playbackBusy = playbackBusy,
                        playbackError = playbackError,
                        onPlay = { playFilm(film) },
                        onToggleFavorite = {
                            library.toggle(LibraryStore.FAVORITES, film)
                            libraryRevision++
                        },
                        onToggleLater = {
                            library.toggle(LibraryStore.LATER, film)
                            libraryRevision++
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun Sidebar(page: AppPage, onNavigate: (AppPage) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(Color(0xFF0D1522))
            .padding(start = 18.dp, end = 14.dp, top = 28.dp, bottom = 20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(43.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF76C5FF), Color(0xFF318AE3))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text("C", color = Color(0xFF06192B), fontSize = 27.sp, fontWeight = FontWeight.Black)
            }
            Spacer(Modifier.width(11.dp))
            Column {
                Text("CINEMABOX", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Text("TV  /  CINEMA", fontSize = 10.sp, color = Color(0xFF72BEFF), fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(27.dp))
        mainNavigation.forEach { item ->
            NavigationItem(item, page == item.page, onNavigate)
        }
        Spacer(Modifier.height(22.dp))
        Text(
            "МОЯ БИБЛИОТЕКА",
            color = Color(0xFF74859B),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 13.dp, bottom = 9.dp)
        )
        libraryNavigation.forEach { item ->
            NavigationItem(item, page == item.page, onNavigate)
        }
        Spacer(Modifier.weight(1f))
        NavigationItem(
            NavEntry("Настройки", "⚙", AppPage.SETTINGS),
            page == AppPage.SETTINGS,
            onNavigate
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "КАТАЛОГ С ОТКРЫТОЙ ЛИЦЕНЗИЕЙ",
            color = Color(0xFF64758B),
            fontSize = 9.sp,
            lineHeight = 13.sp,
            modifier = Modifier.padding(start = 12.dp, end = 4.dp)
        )
    }
}

@Composable
private fun NavigationItem(
    item: NavEntry,
    selected: Boolean,
    onNavigate: (AppPage) -> Unit
) {
    Surface(
        onClick = { onNavigate(item.page) },
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(bottom = 4.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(2.dp, Color(0xFF72BEFF)),
                shape = RoundedCornerShape(10.dp)
            )
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.025f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(10.dp))
                .background(if (selected) Color(0xFF1A3048) else Color.Transparent)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                item.symbol,
                color = if (selected) Color(0xFF83C8FF) else Color(0xFF9EADBF),
                fontSize = 20.sp,
                modifier = Modifier.width(29.dp)
            )
            Text(
                item.title,
                color = if (selected) Color.White else Color(0xFFBCC8D6),
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun Header(page: AppPage) {
    val title = when (page) {
        AppPage.HOME -> "Главная"
        AppPage.CATALOG -> "Все фильмы"
        AppPage.DOCUMENTARIES -> "Документальные"
        AppPage.ANIMATION -> "Анимация"
        AppPage.SEARCH -> "Поиск"
        AppPage.SERVICES -> "Видеосервисы"
        AppPage.FAVORITES -> "Избранное"
        AppPage.LATER -> "Смотреть позже"
        AppPage.HISTORY -> "История"
        AppPage.SETTINGS -> "Настройки"
        AppPage.DETAILS -> "О фильме"
    }
    Row(
        modifier = Modifier.fillMaxWidth().height(56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(Modifier.weight(1f))
        Text(
            "CINEMABOX 2.0",
            fontSize = 10.sp,
            color = Color(0xFF72BEFF),
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun HomeScreen(
    popular: List<Film>,
    newest: List<Film>,
    continueWatching: List<Film>,
    loading: Boolean,
    error: String?,
    onOpenFilm: (Film) -> Unit,
    onRetry: () -> Unit
) {
    if (loading) {
        CenterMessage("Загружаем каталог…", "Получаем фильмы и постеры из открытого каталога.")
        return
    }
    if (popular.isEmpty() && newest.isEmpty()) {
        ErrorPanel(
            title = "Не удалось загрузить каталог",
            message = error ?: "Сейчас нет доступных записей.",
            action = "ПОВТОРИТЬ",
            onAction = onRetry
        )
        return
    }

    val featured = popular.firstOrNull() ?: newest.first()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 44.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "featured") {
            FeaturedBanner(film = featured, onClick = { onOpenFilm(featured) })
        }
        if (continueWatching.isNotEmpty()) {
            item(key = "continue") {
                MovieShelf("Продолжить просмотр", "Фильмы, которые ты уже открывал", continueWatching, onOpenFilm)
            }
        }
        if (popular.isNotEmpty()) {
            item(key = "popular") {
                MovieShelf("Популярное", "Сортировка по числу просмотров в архиве", popular, onOpenFilm)
            }
        }
        if (newest.isNotEmpty()) {
            item(key = "newest") {
                MovieShelf("Недавно добавлено", "Последние поступления в каталог", newest, onOpenFilm)
            }
        }
    }
}

@Composable
private fun FeaturedBanner(film: Film, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(292.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF1D4566), Color(0xFF14273B), Color(0xFF101724))
                )
            )
    ) {
        SubcomposeAsyncImage(
            model = film.posterUrl,
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(210.dp)
                .fillMaxHeight(),
            contentScale = ContentScale.Crop,
            loading = { PosterFallback() },
            error = { PosterFallback() }
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to Color(0xFF172F47),
                        0.56f to Color(0xF0142538),
                        1f to Color(0x55101825)
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth(0.72f)
                .padding(start = 28.dp, top = 24.dp, bottom = 24.dp, end = 10.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                "ВЫБОР CINEMABOX",
                color = Color(0xFF8BCCFF),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(11.dp))
            Text(
                film.title,
                color = Color.White,
                fontSize = 29.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Text(
                filmMeta(film),
                color = Color(0xFFB8C7D8),
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(10.dp))
            Text(
                film.description.ifBlank { "Фильм из каталога с открытой лицензией." },
                color = Color(0xFFE0E8F1),
                fontSize = 13.sp,
                lineHeight = 19.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(15.dp))
            Button(onClick = onClick) {
                Text("ОТКРЫТЬ ФИЛЬМ", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun MovieShelf(
    title: String,
    subtitle: String,
    films: List<Film>,
    onOpenFilm: (Film) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = Color(0xFF8FA0B4), fontSize = 11.sp)
        Spacer(Modifier.height(10.dp))
        LazyRow(
            modifier = Modifier.fillMaxWidth().focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(start = 3.dp, end = 14.dp, top = 4.dp, bottom = 9.dp)
        ) {
            items(films, key = { it.id }) { film ->
                FilmCard(film = film, onClick = { onOpenFilm(film) })
            }
        }
    }
}

@Composable
private fun FilmCard(film: Film, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.width(151.dp).height(250.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(11.dp)),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(2.dp, Color(0xFF80C8FF)),
                shape = RoundedCornerShape(11.dp)
            )
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.045f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF172437))
                .padding(7.dp)
        ) {
            SubcomposeAsyncImage(
                model = film.posterUrl,
                contentDescription = film.title,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(178.dp)
                    .clip(RoundedCornerShape(7.dp)),
                contentScale = ContentScale.Crop,
                loading = { PosterFallback() },
                error = { PosterFallback() }
            )
            Spacer(Modifier.height(7.dp))
            Text(
                film.title,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.weight(1f))
            Text(
                film.year.ifBlank { film.licenseLabel },
                color = Color(0xFF9BAEC2),
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PosterFallback() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF29425B), Color(0xFF142337))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Text("CB", color = Color(0xFF8DCBFF), fontSize = 25.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun ListingScreen(
    page: AppPage,
    films: List<Film>,
    loading: Boolean,
    error: String?,
    onOpenFilm: (Film) -> Unit,
    onRetry: () -> Unit
) {
    val title = when (page) {
        AppPage.DOCUMENTARIES -> "Архивные и образовательные фильмы"
        AppPage.ANIMATION -> "Анимация"
        AppPage.FAVORITES -> "Избранные фильмы"
        AppPage.LATER -> "Смотреть позже"
        AppPage.HISTORY -> "Недавно просмотренные"
        else -> "Каталог фильмов"
    }
    when {
        loading -> CenterMessage("Загружаем раздел…", "Обращаемся к каталогу.")
        error != null && films.isEmpty() -> ErrorPanel(title, error, "ПОВТОРИТЬ", onRetry)
        films.isEmpty() -> CenterMessage("Здесь пока пусто", "Выбери фильм в каталоге или попробуй другой раздел.")
        else -> {
            Text(
                films.size.toString() + " фильмов",
                color = Color(0xFF93A6BB),
                fontSize = 12.sp,
                modifier = Modifier.padding(bottom = 12.dp)
            )
            LazyVerticalGrid(
                columns = GridCells.Adaptive(151.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 4.dp, end = 8.dp, bottom = 40.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(films, key = { it.id }) { film ->
                    FilmCard(film = film, onClick = { onOpenFilm(film) })
                }
            }
        }
    }
}

@Composable
private fun SearchScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    results: List<Film>,
    loading: Boolean,
    error: String?,
    englishKeyboard: Boolean,
    onToggleKeyboard: () -> Unit,
    onSearch: () -> Unit,
    onOpenFilm: (Film) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Text("Поиск по названию фильма", color = Color(0xFFB4C2D2), fontSize = 15.sp)
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF172538))
                .border(1.dp, Color(0xFF3B5874), RoundedCornerShape(10.dp))
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                query.ifBlank { "Начни вводить название…" },
                color = if (query.isBlank()) Color(0xFF8295AA) else Color.White,
                fontSize = 18.sp,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Button(onClick = onSearch, enabled = query.isNotBlank() && !loading) {
                Text(if (loading) "ПОИСК…" else "НАЙТИ", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(10.dp))

        val keyRows = listOf("1234567890") + if (englishKeyboard) {
            listOf("QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM")
        } else {
            listOf("ЙЦУКЕНГШЩЗХ", "ФЫВАПРОЛДЖЭ", "ЯЧСМИТЬБЮ")
        }
        keyRows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                row.forEach { key ->
                    Button(
                        onClick = { onQueryChange(query + key) },
                        modifier = Modifier.weight(1f).height(39.dp)
                    ) {
                        Text(key.toString(), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth().focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Button(onClick = onToggleKeyboard, modifier = Modifier.weight(1f).height(42.dp)) {
                Text(if (englishKeyboard) "РУС" else "ENG", fontSize = 11.sp)
            }
            Button(onClick = { onQueryChange(query + " ") }, modifier = Modifier.weight(1.4f).height(42.dp)) {
                Text("ПРОБЕЛ", fontSize = 11.sp)
            }
            Button(onClick = { onQueryChange(query.dropLast(1)) }, modifier = Modifier.weight(1.3f).height(42.dp)) {
                Text("⌫ УДАЛИТЬ", fontSize = 11.sp)
            }
            Button(onClick = { onQueryChange("") }, modifier = Modifier.weight(1f).height(42.dp)) {
                Text("ОЧИСТИТЬ", fontSize = 11.sp)
            }
        }

        Spacer(Modifier.height(12.dp))
        when {
            loading -> Text("Ищем фильмы…", color = Color(0xFFB3C2D2), fontSize = 14.sp)
            error != null -> Text(error, color = Color(0xFFFFC18A), fontSize = 14.sp)
            results.isNotEmpty() -> {
                Text("Результаты поиска", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Spacer(Modifier.height(8.dp))
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(151.dp),
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 32.dp)
                ) {
                    items(results, key = { it.id }) { film ->
                        FilmCard(film, onClick = { onOpenFilm(film) })
                    }
                }
            }
            else -> Text(
                "Введи название и выбери «Найти».",
                color = Color(0xFF8295AA),
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun DetailsScreen(
    film: Film,
    isFavorite: Boolean,
    isLater: Boolean,
    playbackBusy: Boolean,
    playbackError: String?,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleLater: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxSize().padding(top = 16.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(28.dp)
    ) {
        SubcomposeAsyncImage(
            model = film.posterUrl,
            contentDescription = film.title,
            modifier = Modifier
                .width(220.dp)
                .height(322.dp)
                .clip(RoundedCornerShape(14.dp)),
            contentScale = ContentScale.Crop,
            loading = { PosterFallback() },
            error = { PosterFallback() }
        )
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.Top
        ) {
            Text("КАРТОЧКА ФИЛЬМА", color = Color(0xFF72BEFF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(11.dp))
            Text(
                film.title,
                color = Color.White,
                fontSize = 30.sp,
                lineHeight = 35.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(10.dp))
            Text(
                filmMeta(film),
                color = Color(0xFFACBDCF),
                fontSize = 13.sp
            )
            Spacer(Modifier.height(15.dp))
            Text(
                film.description.ifBlank { "Описание для этой записи не указано." },
                color = Color(0xFFDAE2EC),
                fontSize = 14.sp,
                lineHeight = 21.sp,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "ЛИЦЕНЗИЯ  " + film.licenseLabel,
                color = Color(0xFF8AD6B2),
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            )
            Text(
                film.licenseUrl,
                color = Color(0xFF91A6BB),
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth().focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Button(onClick = onPlay, enabled = film.hasOpenLicense && !playbackBusy) {
                    Text(if (playbackBusy) "ПОДГОТОВКА…" else "▶  СМОТРЕТЬ", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Button(onClick = onToggleFavorite) {
                    Text(if (isFavorite) "♥  В ИЗБРАННОМ" else "♡  ИЗБРАННОЕ", fontSize = 11.sp)
                }
                Button(onClick = onToggleLater) {
                    Text(if (isLater) "✓  ДОБАВЛЕНО" else "＋  ПОЗЖЕ", fontSize = 11.sp)
                }
            }
            if (!film.hasOpenLicense) {
                Spacer(Modifier.height(9.dp))
                Text("Лицензия не подтверждена — воспроизведение недоступно.", color = Color(0xFFFFC18A), fontSize = 12.sp)
            }
            if (playbackError != null) {
                Spacer(Modifier.height(9.dp))
                Text(playbackError, color = Color(0xFFFFB7A7), fontSize = 12.sp, maxLines = 3)
            }
        }
    }
}

@Composable
private fun ServicesScreen(
    smartTubeInstalled: Boolean,
    youtubeInstalled: Boolean,
    onOpenSmartTube: () -> Unit,
    onInstallSmartTube: () -> Unit,
    onOpenYouTube: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            "Видеоприложения, установленные на телевизоре, запускаются в своём родном интерфейсе.",
            color = Color(0xFFB4C2D2),
            fontSize = 14.sp
        )
        ServiceCard(
            title = "SmartTube",
            subtitle = "YouTube без рекламных блоков",
            description = "Сторонний клиент для Android TV. Поддерживает SponsorBlock для пропуска отмеченных рекламных интеграций внутри роликов. Для запуска требуется отдельная установка из официального источника.",
            status = if (smartTubeInstalled) "УСТАНОВЛЕН" else "НЕ УСТАНОВЛЕН",
            buttonText = if (smartTubeInstalled) "ОТКРЫТЬ SMARTTUBE" else "ОФИЦИАЛЬНАЯ УСТАНОВКА",
            onClick = if (smartTubeInstalled) onOpenSmartTube else onInstallSmartTube
        )
        ServiceCard(
            title = "YouTube",
            subtitle = "Официальное приложение Google",
            description = "Запуск штатного YouTube для Android TV. В обычном приложении реклама управляется самим YouTube; без неё — с активной подпиской Premium.",
            status = if (youtubeInstalled) "УСТАНОВЛЕН" else "НЕ УСТАНОВЛЕН",
            buttonText = "ОТКРЫТЬ YOUTUBE",
            onClick = onOpenYouTube
        )
        SettingsPanel(
            title = "ВАЖНО О SMARTTUBE",
            body = "Только официальный сайт или репозиторий разработчика",
            note = "Не скачивай APK с каталогов приложений и случайных сайтов. В 2025 году разработчик сообщил о компрометации среды и ключей подписи; позднее он объявил о переходе на новые ключи и проверке сборок. После установки оставь включённым Google Play Protect."
        )
    }
}

@Composable
private fun ServiceCard(
    title: String,
    subtitle: String,
    description: String,
    status: String,
    buttonText: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF142235))
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Color(0xFF72BEFF), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(description, color = Color(0xFFAFBDCD), fontSize = 12.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(6.dp))
            Text(status, color = if (status == "УСТАНОВЛЕН") Color(0xFF8AD6B2) else Color(0xFFFFC18A),
                fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(20.dp))
        Button(onClick = onClick) {
            Text(buttonText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SettingsScreen(
    onClearHistory: () -> Unit,
    crashReport: String?,
    onCopyCrashReport: () -> Unit,
    onClearCrashReport: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsPanel(
            title = "ИСТОЧНИК КАТАЛОГА",
            body = "Internet Archive",
            note = "Приложение загружает небольшие порции каталога и сохраняет последние успешные результаты на устройстве."
        )
        SettingsPanel(
            title = "ПРАВА НА КОНТЕНТ",
            body = "Проверка лицензии перед воспроизведением",
            note = "Приложение не извлекает скрытые видеоссылки сторонних сайтов и не обходит авторизацию, DRM или географические ограничения."
        )
        SettingsPanel(
            title = "УПРАВЛЕНИЕ ПУЛЬТОМ",
            body = "Стрелки — перемещение. OK — выбор. BACK — назад.",
            note = "Выбранная карточка подсвечивается и увеличивается. Плеер поддерживает перемотку и доступные аудио- и субтитровые дорожки."
        )
        SettingsPanel(
            title = "ЛОКАЛЬНАЯ БИБЛИОТЕКА",
            body = "Избранное, «Смотреть позже», история и позиция просмотра",
            note = "Эти данные хранятся на телевизоре. Учётная запись не требуется."
        )
        SettingsPanel(
            title = "ЖУРНАЛ СБОЕВ",
            body = if (crashReport.isNullOrBlank()) "Сохранённых аварийных журналов нет" else "Последнее аварийное завершение сохранено",
            note = crashReport?.take(360) ?: "Если приложение аварийно завершится, техническая информация сохранится локально и появится здесь после следующего запуска."
        )
        if (!crashReport.isNullOrBlank()) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onCopyCrashReport) { Text("СКОПИРОВАТЬ ЖУРНАЛ", fontSize = 11.sp) }
                Button(onClick = onClearCrashReport) { Text("УДАЛИТЬ ЖУРНАЛ", fontSize = 11.sp) }
            }
        }
        Button(onClick = onClearHistory) {
            Text("ОЧИСТИТЬ ИСТОРИЮ ПРОСМОТРА", fontSize = 11.sp)
        }
    }
}

@Composable
private fun SettingsPanel(title: String, body: String, note: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF142235))
            .padding(18.dp)
    ) {
        Text(title, color = Color(0xFF72BEFF), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(7.dp))
        Text(body, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(5.dp))
        Text(note, color = Color(0xFFAFBDCD), fontSize = 12.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun CenterMessage(title: String, description: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .width(520.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF142235))
                .padding(28.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(description, color = Color(0xFFAFBDCD), fontSize = 14.sp, lineHeight = 20.sp)
        }
    }
}

@Composable
private fun ErrorPanel(title: String, message: String, action: String, onAction: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .width(570.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF1A2635))
                .padding(28.dp)
        ) {
            Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(9.dp))
            Text(message, color = Color(0xFFFFC18A), fontSize = 14.sp, lineHeight = 20.sp)
            Spacer(Modifier.height(18.dp))
            Button(onClick = onAction) { Text(action, fontWeight = FontWeight.Bold) }
        }
    }
}

private fun filmMeta(film: Film): String {
    val values = listOfNotNull(
        film.year.takeIf { it.isNotBlank() },
        film.creator.takeIf { it.isNotBlank() },
        if (film.downloads > 0) String.format("%,d просмотров", film.downloads) else null
    )
    return values.joinToString("  •  ").ifBlank { film.licenseLabel }
}
