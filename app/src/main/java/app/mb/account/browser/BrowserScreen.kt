package app.mb.account.browser

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import app.mb.account.data.ignoreFailure
import app.mb.account.data.Account
import app.mb.account.data.AppState
import app.mb.account.data.Store
import app.mb.account.data.TabItem
import app.mb.account.data.UrlResolver
import app.mb.account.ui.AccountAvatar

@Composable
fun BrowserScreen(
    account: Account,
    state: AppState,
    store: Store,
    dark: Boolean,
    onExit: () -> Unit,
    onSwitchAccount: (Account) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as Activity
    val settings = state.settings

    val darkState = rememberUpdatedState(dark)
    val session = remember(account.id) {
        SessionRegistry.get(
            account = account,
            store = store,
            settingsProvider = { store.state.value.settings },
            darkProvider = { darkState.value },
        )
    }

    val tabs: SnapshotStateList<TabItem> = remember(account.id) {
        val existing = state.tabs.filter { it.accountId == account.id }
        mutableStateListOf<TabItem>().apply {
            if (existing.isEmpty()) {
                add(TabItem(accountId = account.id, url = account.startUrl))
            } else {
                addAll(existing)
            }
        }
    }
    var activeTabId by remember(account.id) {
        mutableStateOf(
            state.activeTabByAccount[account.id]
                ?.takeIf { id -> tabs.any { it.id == id } }
                ?: tabs.first().id,
        )
    }
    val uiStates = remember(account.id) { mutableStateMapOf<String, TabUiState>() }
    val activeTab = tabs.firstOrNull { it.id == activeTabId }
        ?: tabs.firstOrNull()
        ?: TabItem(accountId = account.id, url = account.startUrl)

    LaunchedEffect(tabs.size) {
        if (tabs.isEmpty()) {
            val tab = TabItem(accountId = account.id, url = account.startUrl)
            tabs.add(tab)
            activeTabId = tab.id
        }
    }
    val ui = uiStates[activeTab.id]
        ?: session.entry(activeTab.id)?.state
        ?: TabUiState(url = activeTab.url, title = activeTab.title)

    var editing by remember { mutableStateOf(false) }
    var omnibox by remember { mutableStateOf(TextFieldValue("")) }
    var showTabs by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showLibrary by remember { mutableStateOf<Int?>(null) } // 0 bookmark, 1 history
    var showSwitcher by remember { mutableStateOf(false) }
    var showDevTools by remember { mutableStateOf(false) }
    var confirmClearData by remember { mutableStateOf(false) }
    var consoleVersion by remember { mutableIntStateOf(0) }
    var pullDistance by remember { mutableFloatStateOf(0f) }
    val pullGesture = remember { PullRefreshGesture() }
    var dialogRequest by remember { mutableStateOf<WebRequest?>(null) }
    var fullscreenView by remember { mutableStateOf<View?>(null) }
    var fullscreenCallback by remember {
        mutableStateOf<WebChromeClient.CustomViewCallback?>(null)
    }
    var contextLink by remember { mutableStateOf<Pair<String, Boolean>?>(null) } // url, isImage

    var findOpen by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var findIndex by remember { mutableIntStateOf(0) }
    var findCount by remember { mutableIntStateOf(0) }

    // -- Launchers for web-initiated requests --------------------------------

    var pendingFileCallback by remember {
        mutableStateOf<android.webkit.ValueCallback<Array<Uri>>?>(null)
    }
    val fileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        pendingFileCallback?.onReceiveValue(
            if (uris.isEmpty()) null else uris.toTypedArray(),
        )
        pendingFileCallback = null
    }

    var pendingPermission by remember { mutableStateOf<PermissionRequest?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val request = pendingPermission
        pendingPermission = null
        if (request != null) {
            if (result.values.all { it }) {
                request.grant(request.resources)
            } else {
                request.deny()
            }
        }
    }

    var pendingGeolocation by remember { mutableStateOf<WebRequest.Geolocation?>(null) }
    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val pending = pendingGeolocation
        pendingGeolocation = null
        if (pending != null) {
            val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
            pending.callback.invoke(pending.origin, granted, false)
        }
    }

    // -- Session wiring -------------------------------------------------------

    fun persistTabs() {
        store.setTabs(account.id, tabs.toList(), activeTabId)
    }

    fun openTab(url: String, activate: Boolean = true): TabItem {
        val tab = TabItem(accountId = account.id, url = url)
        tabs.add(tab)
        if (activate) activeTabId = tab.id
        persistTabs()
        return tab
    }

    fun closeTab(tabId: String) {
        session.destroyTab(tabId)
        uiStates.remove(tabId)
        val index = tabs.indexOfFirst { it.id == tabId }
        if (index < 0) return
        tabs.removeAt(index)
        if (tabs.isEmpty()) {
            persistTabs()
            exitBrowser(account, store, session, onExit)
            return
        }
        if (activeTabId == tabId) {
            activeTabId = tabs[minOf(index, tabs.lastIndex)].id
        }
        persistTabs()
    }

    DisposableEffect(account.id) {
        session.onUiState = { tabId, tabState -> uiStates[tabId] = tabState }
        session.onTabMeta = { updated ->
            val index = tabs.indexOfFirst { it.id == updated.id }
            if (index >= 0 && tabs[index] != updated) tabs[index] = updated
        }
        session.onPopupTab = { tab ->
            if (tabs.none { it.id == tab.id }) tabs.add(tab)
            activeTabId = tab.id
            persistTabs()
        }
        session.onCloseTab = { tabId -> closeTab(tabId) }
        session.onConsole = { if (showDevTools) consoleVersion++ }
        session.onPullTouch = { webView, event ->
            // Pull-to-refresh only at the true top of the page.
            // canScrollVertically(-1) is the correct check: a WebView
            // scrolls internally, so scrollY stays 0 deep in a page
            // and the old check refreshed on any downward drag.
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    val canScrollUp = webView.canScrollVertically(-1)
                    pullGesture.onDown(
                        event.rawX,
                        event.rawY,
                        canScrollUp = canScrollUp,
                        probeInnerScroll = !canScrollUp,
                    )
                    pullDistance = 0f
                    if (!canScrollUp) {
                        // Inner scroll containers (div overflow) are
                        // invisible to canScrollVertically. Ask the
                        // page whether the element under the finger
                        // can still scroll up; until it answers the
                        // drag is not consumed, so inner scrolling
                        // stays seamless.
                        @Suppress("DEPRECATION")
                        val scale = webView.scale.takeIf { it > 0f } ?: 1f
                        val cssX = event.x / scale
                        val cssY = event.y / scale
                        webView.evaluateJavascript(
                            "(function(){try{" +
                                "var se=document.scrollingElement;" +
                                "if(se&&se.scrollTop>0)return '1';" +
                                "var el=document.elementFromPoint($cssX,$cssY);" +
                                "while(el){if(el.scrollTop>0&&" +
                                "el.scrollHeight>el.clientHeight)return '1';" +
                                "el=el.parentElement}" +
                                "return '0'}catch(e){return '0'}})()",
                        ) { result ->
                            pullGesture.onProbeResult(result == "\"1\"")
                            pullDistance = pullGesture.pullDistance
                        }
                    }
                    false
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    if (event.pointerCount > 1) {
                        pullGesture.cancel()
                        pullDistance = 0f
                        false
                    } else {
                        val consumed = pullGesture.onMove(
                            event.rawX,
                            event.rawY,
                            canScrollUp = webView.canScrollVertically(-1),
                        )
                        pullDistance = pullGesture.pullDistance
                        consumed
                    }
                }
                android.view.MotionEvent.ACTION_POINTER_DOWN -> {
                    pullGesture.cancel()
                    pullDistance = 0f
                    false
                }
                android.view.MotionEvent.ACTION_UP -> {
                    val shouldRefresh = pullGesture.onUp()
                    pullDistance = 0f
                    if (shouldRefresh) webView.reload()
                    shouldRefresh
                }
                android.view.MotionEvent.ACTION_CANCEL -> {
                    pullGesture.cancel()
                    pullDistance = 0f
                    false
                }
                else -> false
            }
        }
        session.onFullscreen = { view, callback ->
            fullscreenView = view
            fullscreenCallback = callback
        }
        session.onRequest = { request ->
            when (request) {
                is WebRequest.FileChooser -> {
                    pendingFileCallback = request.callback
                    val types = request.params.acceptTypes
                        .filter { it.isNotBlank() }
                        .ifEmpty { listOf("*/*") }
                        .toTypedArray()
                    runCatching { fileLauncher.launch(types) }
                        .onFailure {
                            request.callback.onReceiveValue(null)
                            pendingFileCallback = null
                        }
                }
                is WebRequest.Permission -> {
                    val needed = request.request.resources.flatMap { resource ->
                        when (resource) {
                            PermissionRequest.RESOURCE_VIDEO_CAPTURE ->
                                listOf(Manifest.permission.CAMERA)
                            PermissionRequest.RESOURCE_AUDIO_CAPTURE ->
                                listOf(Manifest.permission.RECORD_AUDIO)
                            else -> emptyList()
                        }
                    }.distinct().filter {
                        ContextCompat.checkSelfPermission(context, it) !=
                            PackageManager.PERMISSION_GRANTED
                    }
                    if (needed.isEmpty()) {
                        request.request.grant(request.request.resources)
                    } else {
                        pendingPermission = request.request
                        permissionLauncher.launch(needed.toTypedArray())
                    }
                }
                else -> dialogRequest = request
            }
        }
        onDispose {
            session.onUiState = null
            session.onTabMeta = null
            session.onPopupTab = null
            session.onCloseTab = null
            session.onConsole = null
            session.onPullTouch = null
            session.onFullscreen = null
            session.onRequest = null
            persistTabs()
            Profiles.flushCookies(account)
        }
    }

    LaunchedEffect(account.id) {
        store.touchAccount(account.id, activeTab.url, activeTab.title)
        persistTabs()
    }

    // Re-apply browser settings live when they change.
    LaunchedEffect(settings, dark) {
        session.applySettingsToAll()
    }

    fun activeWebView(): WebView? = session.entry(activeTab.id)?.webView

    fun loadInput(input: String) {
        val url = UrlResolver.resolve(input, settings.searchEngine)
        editing = false
        activeWebView()?.loadUrl(url)
            ?: session.obtain(activity, activeTab).webView.loadUrl(url)
    }

    LaunchedEffect(fullscreenView) {
        activity.requestedOrientation = if (fullscreenView != null) {
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    BackHandler {
        when {
            fullscreenView != null -> {
                fullscreenCallback?.onCustomViewHidden()
                fullscreenView = null
                fullscreenCallback = null
            }
            editing -> editing = false
            findOpen -> {
                findOpen = false
                activeWebView()?.clearMatches()
            }
            ui.canBack -> activeWebView()?.goBack()
            else -> exitBrowser(account, store, session, onExit)
        }
    }

    val bookmarked = state.bookmarks.any {
        it.accountId == account.id && it.url == ui.url
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(Modifier.fillMaxSize()) {
            // Omnibox
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
            ) {
                Column(
                    Modifier
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    if (editing) {
                        OmniboxEditor(
                            value = omnibox,
                            onValueChange = { omnibox = it },
                            onSubmit = { loadInput(omnibox.text) },
                            onCancel = { editing = false },
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AccountAvatar(
                                name = account.name,
                                colorIndex = account.colorIndex,
                                size = 36.dp,
                                modifier = Modifier.clickable { showSwitcher = true },
                            )
                            Spacer(Modifier.width(10.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        omnibox = TextFieldValue(
                                            text = ui.url,
                                            selection = androidx.compose.ui.text.TextRange(
                                                0,
                                                ui.url.length,
                                            ),
                                        )
                                        editing = true
                                    },
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(
                                        horizontal = 14.dp,
                                        vertical = 10.dp,
                                    ),
                                ) {
                                    Icon(
                                        if (ui.url.startsWith("https://")) {
                                            Icons.Filled.Lock
                                        } else {
                                            Icons.Filled.Language
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            UrlResolver.displayHost(ui.url),
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (ui.title.isNotBlank()) {
                                            Text(
                                                ui.title,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                            IconButton(
                                onClick = {
                                    val added = store.toggleBookmark(
                                        account.id,
                                        ui.url,
                                        ui.title,
                                    )
                                    Toast.makeText(
                                        context,
                                        if (added) "Bookmark ditambah" else "Bookmark dihapus",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                },
                            ) {
                                Icon(
                                    if (bookmarked) {
                                        Icons.Filled.Bookmark
                                    } else {
                                        Icons.Filled.BookmarkBorder
                                    },
                                    contentDescription = "Bookmark",
                                    tint = if (bookmarked) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Progress
            AnimatedVisibility(
                visible = ui.loading,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                LinearProgressIndicator(
                    progress = { ui.progress.coerceIn(0, 100) / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.Transparent,
                )
            }

            // Suggestions while editing
            if (editing) {
                Suggestions(
                    query = omnibox.text,
                    state = state,
                    accountId = account.id,
                    onPick = { url -> loadInput(url) },
                )
            }

            // Web content, with pull-to-refresh like Chrome/Brave.
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                key(activeTab.id) {
                AndroidView(
                    factory = { ctx ->
                        val entry = session.obtain(ctx as Activity, activeTab)
                        entry.webView.apply {
                            (parent as? ViewGroup)?.removeView(this)
                            setOnLongClickListener { view ->
                                val hit = (view as WebView).hitTestResult
                                val extra = hit.extra
                                when (hit.type) {
                                    WebView.HitTestResult.SRC_ANCHOR_TYPE,
                                    WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE,
                                    -> {
                                        if (!extra.isNullOrBlank()) {
                                            contextLink = extra to false
                                            true
                                        } else {
                                            false
                                        }
                                    }
                                    WebView.HitTestResult.IMAGE_TYPE -> {
                                        if (!extra.isNullOrBlank()) {
                                            contextLink = extra to true
                                            true
                                        } else {
                                            false
                                        }
                                    }
                                    else -> false
                                }
                            }
                        }
                    },
                    update = { webView ->
                        // Keep the find listener bound to the visible tab.
                        webView.setFindListener { activeMatch, total, _ ->
                            findIndex = if (total == 0) 0 else activeMatch + 1
                            findCount = total
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                }

                if (ui.error != null && !ui.loading) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                        ) {
                            Icon(
                                Icons.Filled.Language,
                                contentDescription = null,
                                modifier = Modifier.size(52.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(16.dp))
                            Text(
                                "Halaman tidak termuat",
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                ui.error.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(18.dp))
                            Button(
                                onClick = { activeWebView()?.reload() },
                                shape = RoundedCornerShape(16.dp),
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Muat ulang")
                            }
                        }
                    }
                }

                // Long-press link / image menu
                contextLink?.let { (link, isImage) ->
                    Box(Modifier.fillMaxSize()) {
                        DropdownMenu(
                            expanded = true,
                            onDismissRequest = { contextLink = null },
                            modifier = Modifier.align(Alignment.Center),
                        ) {
                            Text(
                                link,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Buka") },
                                onClick = {
                                    contextLink = null
                                    activeWebView()?.loadUrl(link)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Buka di tab baru") },
                                onClick = {
                                    contextLink = null
                                    openTab(link)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Salin tautan") },
                                onClick = {
                                    contextLink = null
                                    copyText(context, link)
                                },
                            )
                            if (isImage) {
                                DropdownMenuItem(
                                    text = { Text("Unduh gambar") },
                                    onClick = {
                                        contextLink = null
                                        downloadUrl(context, account, link)
                                    },
                                )
                            }
                        }
                    }
                }

                if (pullDistance > 0f || ui.loading) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                            .graphicsLayer {
                                translationY = pullDistance * 0.45f
                                alpha = if (ui.loading) 1f
                                else (pullDistance / 170f).coerceIn(0f, 1f)
                            },
                    ) {
                        CircularProgressIndicator(
                            progress = {
                                if (ui.loading) ui.progress / 100f
                                else (pullDistance / 170f).coerceIn(0f, 1f)
                            },
                            modifier = Modifier
                                .padding(9.dp)
                                .size(22.dp),
                            strokeWidth = 3.dp,
                        )
                    }
                }
            }

            // Find in page
            AnimatedVisibility(
                visible = findOpen,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
            ) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .imePadding()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        OutlinedTextField(
                            value = findQuery,
                            onValueChange = { query ->
                                findQuery = query
                                if (query.isBlank()) {
                                    activeWebView()?.clearMatches()
                                    findCount = 0
                                    findIndex = 0
                                } else {
                                    activeWebView()?.findAllAsync(query)
                                }
                            },
                            placeholder = { Text("Cari di halaman") },
                            singleLine = true,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "$findIndex/$findCount",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        IconButton(
                            onClick = { activeWebView()?.findNext(false) },
                            enabled = findCount > 0,
                        ) {
                            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Sebelumnya")
                        }
                        IconButton(
                            onClick = { activeWebView()?.findNext(true) },
                            enabled = findCount > 0,
                        ) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Berikutnya")
                        }
                        IconButton(
                            onClick = {
                                findOpen = false
                                activeWebView()?.clearMatches()
                            },
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Tutup")
                        }
                    }
                }
            }

            // Bottom toolbar
            Surface(color = MaterialTheme.colorScheme.surface) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    IconButton(
                        onClick = { activeWebView()?.goBack() },
                        enabled = ui.canBack,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali",
                        )
                    }
                    IconButton(
                        onClick = { activeWebView()?.goForward() },
                        enabled = ui.canForward,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Maju",
                        )
                    }
                    IconButton(
                        onClick = { activeWebView()?.loadUrl(account.startUrl) },
                    ) {
                        Icon(Icons.Filled.Home, contentDescription = "Beranda")
                    }
                    IconButton(
                        onClick = {
                            if (ui.loading) {
                                activeWebView()?.stopLoading()
                            } else {
                                activeWebView()?.reload()
                            }
                        },
                    ) {
                        Icon(
                            if (ui.loading) Icons.Filled.Close else Icons.Filled.Refresh,
                            contentDescription = if (ui.loading) "Berhenti" else "Muat ulang",
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    // Tab count
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showTabs = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                tabs.size.toString(),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Menu")
                    }
                }
            }
        }

        // Fullscreen video: attach to the window decor view (the
        // documented pattern) so the custom view truly fills the
        // screen in landscape instead of being measured by Compose.
        fullscreenView?.let { view ->
            DisposableEffect(view) {
                val decor = activity.window.decorView as ViewGroup
                (view.parent as? ViewGroup)?.removeView(view)
                view.layoutParams = android.widget.FrameLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                )
                view.setBackgroundColor(android.graphics.Color.BLACK)
                view.keepScreenOn = true
                decor.addView(view)
                val controller = androidx.core.view.WindowCompat
                    .getInsetsController(activity.window, decor)
                controller.hide(
                    androidx.core.view.WindowInsetsCompat.Type.systemBars(),
                )
                controller.systemBarsBehavior =
                    androidx.core.view.WindowInsetsControllerCompat
                        .BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                onDispose {
                    decor.removeView(view)
                    controller.show(
                        androidx.core.view.WindowInsetsCompat.Type.systemBars(),
                    )
                }
            }
        }
    }

    // -- Sheets & dialogs -----------------------------------------------------

    if (showTabs) {
        TabsSheet(
            tabs = tabs,
            activeTabId = activeTab.id,
            uiStates = uiStates,
            session = session,
            onDismiss = { showTabs = false },
            onSelect = { tab ->
                activeTabId = tab.id
                showTabs = false
                persistTabs()
            },
            onClose = { tab -> closeTab(tab.id) },
            onNewTab = {
                openTab(settings.homepage)
                showTabs = false
            },
            onCloseAll = {
                showTabs = false
                tabs.map { it.id }.forEach { session.destroyTab(it) }
                tabs.clear()
                persistTabs()
                exitBrowser(account, store, session, onExit)
            },
        )
    }

    if (showMenu) {
        BrowserMenuSheet(
            account = account,
            ui = ui,
            desktop = session.isDesktop(activeTab.id),
            adBlock = settings.adBlock,
            onAdBlock = { enabled ->
                store.updateSettings { it.copy(adBlock = enabled) }
                AdBlocker.enabled = enabled
                activeWebView()?.reload()
            },
            onDismiss = { showMenu = false },
            onNewTab = {
                showMenu = false
                openTab(settings.homepage)
            },
            onBookmarks = {
                showMenu = false
                showLibrary = 0
            },
            onHistory = {
                showMenu = false
                showLibrary = 1
            },
            onFind = {
                showMenu = false
                findOpen = true
            },
            onDesktop = { enabled ->
                session.setDesktop(activeTab.id, enabled)
            },
            onShare = {
                showMenu = false
                shareText(context, ui.title.ifBlank { ui.url }, ui.url)
            },
            onCopyLink = {
                showMenu = false
                copyText(context, ui.url)
            },
            onOpenExternal = {
                showMenu = false
                openExternalBrowser(context, ui.url)
            },
            onDownloads = {
                showMenu = false
                ignoreFailure {
                    context.startActivity(
                        Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS),
                    )
                }
            },
            onClearCache = {
                showMenu = false
                Profiles.clearCache(context, account, session.liveWebViews())
                Toast.makeText(context, "Cache dibersihkan", Toast.LENGTH_SHORT).show()
            },
            onClearData = {
                showMenu = false
                confirmClearData = true
            },
            onSwitchAccount = {
                showMenu = false
                showSwitcher = true
            },
            onSettings = {
                showMenu = false
                onOpenSettings()
            },
            onDevTools = {
                showMenu = false
                showDevTools = true
            },
            onCloseAccount = {
                showMenu = false
                exitBrowser(account, store, session, onExit)
            },
        )
    }

    showLibrary?.let { initialTab ->
        LibrarySheet(
            initialTab = initialTab,
            state = state,
            accountId = account.id,
            store = store,
            onDismiss = { showLibrary = null },
            onOpen = { url ->
                showLibrary = null
                activeWebView()?.loadUrl(url)
            },
            onOpenNewTab = { url ->
                showLibrary = null
                openTab(url)
            },
        )
    }

    if (showSwitcher) {
        AccountSwitcherSheet(
            accounts = state.accounts,
            currentId = account.id,
            onDismiss = { showSwitcher = false },
            onPick = { picked ->
                showSwitcher = false
                if (picked.id != account.id) onSwitchAccount(picked)
            },
        )
    }

    if (showDevTools) {
        DevToolsSheet(
            account = account,
            webView = activeWebView(),
            ui = ui,
            consoleEntries = session.entry(activeTab.id)?.console?.toList().orEmpty(),
            consoleVersion = consoleVersion,
            onDismiss = { showDevTools = false },
        )
    }

    if (confirmClearData) {
        AlertDialog(
            onDismissRequest = { confirmClearData = false },
            title = { Text("Hapus data akun?") },
            text = {
                Text(
                    "Cookie dan storage dihapus. Akun akan logout." +
                        if (Profiles.supported) {
                            ""
                        } else {
                            "\n\nIsolasi sesi tidak didukung WebView ini: " +
                                "semua akun berbagi cookie & storage, jadi " +
                                "cookie bersama tidak ikut terhapus."
                        },
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmClearData = false
                        val wiped = Profiles.clearData(
                            context, account, session.liveWebViews(),
                        )
                        Toast.makeText(
                            context,
                            if (wiped) {
                                "Data dihapus"
                            } else {
                                "Isolasi tidak didukung: cookie bersama tidak dihapus"
                            },
                            Toast.LENGTH_SHORT,
                        ).show()
                        activeWebView()?.loadUrl(account.startUrl)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) { Text("Hapus data") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearData = false }) { Text("Batal") }
            },
        )
    }

    dialogRequest?.let { request ->
        WebRequestDialog(
            request = request,
            onDismiss = { dialogRequest = null },
            onGeolocationAllow = { geo ->
                dialogRequest = null
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    geo.callback.invoke(geo.origin, true, false)
                } else {
                    pendingGeolocation = geo
                    locationLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                        ),
                    )
                }
            },
        )
    }
}

private fun exitBrowser(
    account: Account,
    store: Store,
    session: BrowserSession,
    onExit: () -> Unit,
) {
    Profiles.flushCookies(account)
    if (account.ephemeral) {
        val live = session.liveWebViews()
        // Wipe site data; the account entry itself stays for reuse.
        Profiles.clearData(
            session.liveWebViews().firstOrNull()?.context
                ?: return onExit(),
            account,
            live,
        )
    } else if (store.state.value.settings.clearCacheOnExit) {
        session.liveWebViews().forEach { ignoreFailure { it.clearCache(true) } }
    }
    onExit()
}

@Composable
private fun OmniboxEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    onSubmit: () -> Unit,
    onCancel: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text("Cari atau ketik alamat") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (value.text.isNotEmpty()) {
                    IconButton(
                        onClick = { onValueChange(TextFieldValue("")) },
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Bersihkan")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Go,
            ),
            keyboardActions = KeyboardActions(onGo = { onSubmit() }),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester),
        )
        TextButton(onClick = onCancel) { Text("Batal") }
    }
}

@Composable
private fun Suggestions(
    query: String,
    state: AppState,
    accountId: String,
    onPick: (String) -> Unit,
) {
    val text = query.trim()
    if (text.isEmpty()) return
    val matches = remember(text, state.bookmarks, state.history) {
        val fromBookmarks = state.bookmarks
            .filter { it.accountId == accountId }
            .filter {
                it.title.contains(text, ignoreCase = true) ||
                    it.url.contains(text, ignoreCase = true)
            }
            .map { Triple(it.title, it.url, true) }
        val fromHistory = state.history
            .filter { it.accountId == accountId }
            .filter {
                it.title.contains(text, ignoreCase = true) ||
                    it.url.contains(text, ignoreCase = true)
            }
            .sortedByDescending { it.visitedAt }
            .map { Triple(it.title, it.url, false) }
        (fromBookmarks + fromHistory)
            .distinctBy { it.second }
            .take(6)
    }
    Surface(color = MaterialTheme.colorScheme.surface) {
        LazyColumn(Modifier.fillMaxWidth()) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPick(text) }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                ) {
                    Icon(
                        if (UrlResolver.isUrl(text)) Icons.Filled.Language else Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            items(matches, key = { it.second }) { (title, url, isBookmark) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPick(url) }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                ) {
                    Icon(
                        if (isBookmark) Icons.Filled.Bookmark else Icons.Filled.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            title.ifBlank { UrlResolver.displayHost(url) },
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            UrlResolver.displayHost(url),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

internal fun copyText(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("MB Account", text))
    Toast.makeText(context, "Disalin", Toast.LENGTH_SHORT).show()
}

internal fun shareText(context: Context, title: String, url: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, url)
    }
    ignoreFailure {
        context.startActivity(Intent.createChooser(intent, null))
    }
}

internal fun openExternalBrowser(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure {
        Toast.makeText(context, "Tidak ada browser lain", Toast.LENGTH_SHORT).show()
    }
}

internal fun downloadUrl(context: Context, account: Account, url: String) {
    ignoreFailure {
        val fileName = android.webkit.URLUtil.guessFileName(url, null, null)
        val request = android.app.DownloadManager.Request(Uri.parse(url))
            .setTitle(fileName)
            .setNotificationVisibility(
                android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED,
            )
            .setDestinationInExternalPublicDir(
                android.os.Environment.DIRECTORY_DOWNLOADS,
                fileName,
            )
        Profiles.cookieManager(account).getCookie(url)?.let {
            request.addRequestHeader("Cookie", it)
        }
        val manager =
            context.getSystemService(Context.DOWNLOAD_SERVICE) as android.app.DownloadManager
        manager.enqueue(request)
        Toast.makeText(context, fileName, Toast.LENGTH_SHORT).show()
    }
}
