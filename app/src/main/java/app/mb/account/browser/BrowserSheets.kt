package app.mb.account.browser

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.mb.account.data.Account
import app.mb.account.data.AppState
import app.mb.account.data.Store
import app.mb.account.data.TabItem
import app.mb.account.data.UrlResolver
import app.mb.account.ui.AccountAvatar
import app.mb.account.ui.relativeTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SheetContainer(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
internal fun TabsSheet(
    tabs: List<TabItem>,
    activeTabId: String,
    uiStates: Map<String, TabUiState>,
    session: BrowserSession,
    onDismiss: () -> Unit,
    onSelect: (TabItem) -> Unit,
    onClose: (TabItem) -> Unit,
    onNewTab: () -> Unit,
    onCloseAll: () -> Unit,
) {
    SheetContainer(title = "Tab · ${tabs.size}", onDismiss = onDismiss) {
        LazyColumn(Modifier.fillMaxWidth()) {
            items(tabs, key = { it.id }) { tab ->
                val ui = uiStates[tab.id]
                val title = ui?.title?.ifBlank { null } ?: tab.title
                val url = ui?.url?.ifBlank { null } ?: tab.url
                val active = tab.id == activeTabId
                Surface(
                    color = if (active) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        Color.Transparent
                    },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 3.dp)
                        .clickable { onSelect(tab) },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                    ) {
                        Favicon(session.entry(tab.id)?.favicon)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                title.ifBlank { UrlResolver.displayHost(url) },
                                style = MaterialTheme.typography.titleMedium,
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
                        IconButton(onClick = { onClose(tab) }) {
                            Icon(Icons.Filled.Close, contentDescription = "Tutup tab")
                        }
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(onClick = onNewTab) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Tab baru")
                    }
                    TextButton(onClick = onCloseAll) {
                        Icon(
                            Icons.Filled.DeleteSweep,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Tutup semua", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun Favicon(bitmap: Bitmap?) {
    if (bitmap != null && !bitmap.isRecycled) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(7.dp)),
        )
    } else {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Language,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun BrowserMenuSheet(
    account: Account,
    ui: TabUiState,
    desktop: Boolean,
    adBlock: Boolean,
    onAdBlock: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onNewTab: () -> Unit,
    onBookmarks: () -> Unit,
    onHistory: () -> Unit,
    onFind: () -> Unit,
    onDesktop: (Boolean) -> Unit,
    onShare: () -> Unit,
    onCopyLink: () -> Unit,
    onOpenExternal: () -> Unit,
    onDownloads: () -> Unit,
    onClearCache: () -> Unit,
    onClearData: () -> Unit,
    onSwitchAccount: () -> Unit,
    onSettings: () -> Unit,
    onDevTools: () -> Unit,
    onCloseAccount: () -> Unit,
) {
    SheetContainer(title = account.name, onDismiss = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            MenuRow(Icons.Filled.Add, "Tab baru", onClick = onNewTab)
            MenuRow(Icons.Filled.Bookmark, "Bookmark", onClick = onBookmarks)
            MenuRow(Icons.Filled.History, "Riwayat", onClick = onHistory)
            MenuRow(Icons.Filled.FindInPage, "Cari di halaman", onClick = onFind)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onDesktop(!desktop) }
                    .padding(horizontal = 24.dp, vertical = 10.dp),
            ) {
                Icon(
                    Icons.Filled.DesktopWindows,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(16.dp))
                Text(
                    "Mode desktop",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = desktop, onCheckedChange = onDesktop)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onAdBlock(!adBlock) }
                    .padding(horizontal = 24.dp, vertical = 10.dp),
            ) {
                Icon(
                    Icons.Filled.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(16.dp))
                Text(
                    "Adblock",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = adBlock, onCheckedChange = onAdBlock)
            }
            HorizontalDivider(Modifier.padding(horizontal = 24.dp, vertical = 6.dp))
            MenuRow(Icons.Filled.Share, "Bagikan", onClick = onShare)
            MenuRow(Icons.Filled.ContentCopy, "Salin tautan", onClick = onCopyLink)
            MenuRow(
                Icons.AutoMirrored.Filled.OpenInNew,
                "Buka di browser lain",
                onClick = onOpenExternal,
            )
            MenuRow(Icons.Filled.Download, "Unduhan", onClick = onDownloads)
            HorizontalDivider(Modifier.padding(horizontal = 24.dp, vertical = 6.dp))
            MenuRow(Icons.Filled.CleaningServices, "Bersihkan cache", onClick = onClearCache)
            MenuRow(Icons.Filled.RestartAlt, "Hapus data akun", onClick = onClearData)
            MenuRow(Icons.Filled.People, "Ganti akun", onClick = onSwitchAccount)
            MenuRow(Icons.Filled.Code, "DevTools", onClick = onDevTools)
            MenuRow(Icons.Filled.Settings, "Pengaturan", onClick = onSettings)
            MenuRow(
                Icons.Filled.Close,
                "Tutup akun",
                color = MaterialTheme.colorScheme.error,
                onClick = onCloseAccount,
            )
        }
    }
}

@Composable
private fun MenuRow(
    icon: ImageVector,
    label: String,
    color: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 13.dp),
    ) {
        Icon(icon, contentDescription = null, tint = color)
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = color)
    }
}

@Composable
internal fun LibrarySheet(
    initialTab: Int,
    state: AppState,
    accountId: String,
    store: Store,
    onDismiss: () -> Unit,
    onOpen: (String) -> Unit,
    onOpenNewTab: (String) -> Unit,
) {
    var tab by remember { mutableIntStateOf(initialTab) }
    var query by remember { mutableStateOf("") }
    SheetContainer(
        title = if (tab == 0) "Bookmark" else "Riwayat",
        onDismiss = onDismiss,
    ) {
        Column(Modifier.fillMaxWidth()) {
            SingleChoiceSegmentedButtonRow(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
            ) {
                SegmentedButton(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = { Icon(Icons.Filled.Bookmark, contentDescription = null) },
                ) { Text("Bookmark") }
                SegmentedButton(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = { Icon(Icons.Filled.History, contentDescription = null) },
                ) { Text("Riwayat") }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Cari") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
            )
            Spacer(Modifier.height(8.dp))

            if (tab == 0) {
                val bookmarks = state.bookmarks
                    .filter { it.accountId == accountId }
                    .filter {
                        query.isBlank() ||
                            it.title.contains(query, ignoreCase = true) ||
                            it.url.contains(query, ignoreCase = true)
                    }
                    .sortedByDescending { it.createdAt }
                if (bookmarks.isEmpty()) {
                    EmptyLibrary("Belum ada bookmark")
                } else {
                    LazyColumn(Modifier.fillMaxWidth()) {
                        items(bookmarks, key = { it.id }) { bookmark ->
                            LibraryRow(
                                title = bookmark.title,
                                url = bookmark.url,
                                meta = relativeTime(bookmark.createdAt),
                                onClick = { onOpen(bookmark.url) },
                                onNewTab = { onOpenNewTab(bookmark.url) },
                                onDelete = { store.removeBookmark(bookmark.id) },
                            )
                        }
                    }
                }
            } else {
                val history = state.history
                    .filter { it.accountId == accountId }
                    .filter {
                        query.isBlank() ||
                            it.title.contains(query, ignoreCase = true) ||
                            it.url.contains(query, ignoreCase = true)
                    }
                    .sortedByDescending { it.visitedAt }
                if (history.isEmpty()) {
                    EmptyLibrary("Belum ada riwayat")
                } else {
                    LazyColumn(Modifier.fillMaxWidth()) {
                        items(history, key = { it.id }) { item ->
                            LibraryRow(
                                title = item.title.ifBlank { UrlResolver.displayHost(item.url) },
                                url = item.url,
                                meta = relativeTime(item.visitedAt),
                                onClick = { onOpen(item.url) },
                                onNewTab = { onOpenNewTab(item.url) },
                                onDelete = { store.removeHistory(item.id) },
                            )
                        }
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                TextButton(onClick = { store.clearHistory(accountId) }) {
                                    Icon(
                                        Icons.Filled.DeleteSweep,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "Hapus riwayat",
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLibrary(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 44.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LibraryRow(
    title: String,
    url: String,
    meta: String,
    onClick: () -> Unit,
    onNewTab: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 24.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                UrlResolver.displayHost(url).firstOrNull()?.uppercase() ?: "?",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOf(UrlResolver.displayHost(url), meta)
                    .filter { it.isNotBlank() }
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onNewTab) {
            Icon(
                Icons.Filled.Add,
                contentDescription = "Tab baru",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                Icons.Filled.Close,
                contentDescription = "Hapus",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun AccountSwitcherSheet(
    accounts: List<Account>,
    currentId: String,
    onDismiss: () -> Unit,
    onPick: (Account) -> Unit,
) {
    SheetContainer(title = "Ganti akun", onDismiss = onDismiss) {
        LazyColumn(Modifier.fillMaxWidth()) {
            items(accounts, key = { it.id }) { account ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPick(account) }
                        .padding(horizontal = 24.dp, vertical = 10.dp),
                ) {
                    AccountAvatar(account.name, account.colorIndex, size = 44.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            account.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            UrlResolver.displayHost(
                                account.lastUrl.ifBlank { account.startUrl },
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (account.id == currentId) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = "Aktif",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}
