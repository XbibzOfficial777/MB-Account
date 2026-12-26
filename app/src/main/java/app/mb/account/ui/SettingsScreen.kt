package app.mb.account.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.rememberSliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.mb.account.data.ignoreFailure
import app.mb.account.BuildConfig
import app.mb.account.R
import app.mb.account.browser.Profiles
import app.mb.account.browser.SessionRegistry
import app.mb.account.data.AppState
import app.mb.account.data.SearchEngine
import app.mb.account.data.Store
import app.mb.account.data.ThemeMode
import app.mb.account.data.UserAgentMode
import app.mb.account.data.DeveloperProfile
import app.mb.account.data.Extension
import app.mb.account.data.DownloadControl
import app.mb.account.data.DownloadResult
import app.mb.account.data.UpdateCheck
import app.mb.account.data.UpdateInfo
import app.mb.account.data.Updater
import app.mb.account.data.UrlResolver
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    state: AppState,
    store: Store,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val activity = context as Activity
    val settings = state.settings

    BackHandler { onBack() }

    var confirmClearData by remember { mutableStateOf(false) }
    var developer by remember { mutableStateOf<DeveloperProfile?>(null) }
    var avatar by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var manualUpdate by remember { mutableStateOf<UpdateInfo?>(null) }
    var editingExtension by remember { mutableStateOf<Extension?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val extensionImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val parsed = runCatching {
                    parseExtensionFile(context, uri)
                }.getOrNull()
                withContext(Dispatchers.Main) {
                    if (parsed != null &&
                        (parsed.code.isNotBlank() || parsed.css.isNotBlank())
                    ) {
                        store.updateSettings { current ->
                            current.copy(
                                extensions = current.extensions + parsed,
                            )
                        }
                        Toast.makeText(
                            context,
                            "Ekstensi ${parsed.name} terpasang",
                            Toast.LENGTH_SHORT,
                        ).show()
                    } else {
                        Toast.makeText(
                            context,
                            "Ekstensi tidak punya content script yang " +
                                "bisa dijalankan di WebView",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            }
        }
    }
    var checkingUpdate by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        // Realtime sync: refresh the developer profile while Settings
        // is open, retrying quickly until the API answers.
        while (true) {
            val fetched = Updater.fetchDeveloper()
            if (fetched != null) {
                developer = fetched
                fetched.avatarUrl.takeIf { it.isNotBlank() }?.let { url ->
                    withContext(Dispatchers.IO) {
                        runCatching {
                            val connection = java.net.URL(url)
                                .openConnection() as java.net.HttpURLConnection
                            connection.instanceFollowRedirects = true
                            connection.setRequestProperty(
                                "User-Agent",
                                "MB-Account",
                            )
                            connection.inputStream.use {
                                android.graphics.BitmapFactory.decodeStream(it)
                            }
                        }.getOrNull()
                    }?.let { avatar = it }
                }
            }
            val apiOk = (developer?.publicRepos ?: -1) >= 0
            kotlinx.coroutines.delay(if (apiOk) 5 * 60_000L else 30_000L)
        }
    }
    var homepageText by remember(settings.homepage) { mutableStateOf(settings.homepage) }
    var storageText by remember { mutableStateOf("…") }
    var zoom by remember(settings.textZoom) {
        mutableFloatStateOf(settings.textZoom.toFloat())
    }

    LaunchedEffect(state.accounts.size) {
        storageText = withContext(Dispatchers.IO) {
            val bytes = dirSize(context.cacheDir) + dirSize(context.filesDir)
            formatBytes(bytes)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { output ->
                    output.write(store.exportJson().toByteArray())
                }
                Toast.makeText(context, "Diekspor", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Ekspor gagal", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader()?.readText().orEmpty()
                val count = store.importJson(raw)
                Toast.makeText(
                    context,
                    if (count > 0) "$count akun diimpor" else "File tidak valid",
                    Toast.LENGTH_SHORT,
                ).show()
            }.onFailure {
                Toast.makeText(context, "Impor gagal", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(
        topBar = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 4.dp, end = 20.dp, top = 12.dp, bottom = 4.dp),
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                }
                Text("Pengaturan", style = MaterialTheme.typography.titleLarge)
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 40.dp),
        ) {
            SectionLabel("Tampilan", Modifier.padding(top = 14.dp, bottom = 10.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ThemeMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = settings.themeMode == mode,
                        onClick = { store.updateSettings { it.copy(themeMode = mode) } },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = ThemeMode.entries.size,
                        ),
                    ) {
                        Text(
                            when (mode) {
                                ThemeMode.SYSTEM -> "Sistem"
                                ThemeMode.LIGHT -> "Terang"
                                ThemeMode.DARK -> "Gelap"
                            },
                        )
                    }
                }
            }
            SwitchRow(
                title = "Warna dinamis",
                checked = settings.dynamicColor,
                onCheckedChange = { value ->
                    store.updateSettings { it.copy(dynamicColor = value) }
                },
            )

            SectionLabel("Pencarian", Modifier.padding(top = 22.dp, bottom = 6.dp))
            SearchEngine.entries.forEach { engine ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            store.updateSettings { it.copy(searchEngine = engine) }
                        }
                        .padding(vertical = 6.dp),
                ) {
                    RadioButton(
                        selected = settings.searchEngine == engine,
                        onClick = {
                            store.updateSettings { it.copy(searchEngine = engine) }
                        },
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(engine.label, style = MaterialTheme.typography.bodyLarge)
                    if (settings.searchEngine == engine) {
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = homepageText,
                onValueChange = { homepageText = it },
                label = { Text("Halaman awal tab baru") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                trailingIcon = {
                    if (homepageText != settings.homepage) {
                        TextButton(
                            onClick = {
                                val home = UrlResolver.normalizeHome(homepageText)
                                homepageText = home
                                store.updateSettings { it.copy(homepage = home) }
                            },
                        ) { Text("Simpan") }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            SectionLabel("Browser", Modifier.padding(top = 22.dp, bottom = 6.dp))
            SwitchRow("JavaScript", settings.javaScript) { value ->
                store.updateSettings { it.copy(javaScript = value) }
            }
            SwitchRow("Cookie", settings.cookies) { value ->
                store.updateSettings { it.copy(cookies = value) }
            }
            SwitchRow("Cookie pihak ketiga", settings.thirdPartyCookies) { value ->
                store.updateSettings { it.copy(thirdPartyCookies = value) }
            }
            SwitchRow("Mode desktop", settings.desktopDefault) { value ->
                store.updateSettings { it.copy(desktopDefault = value) }
            }
            Text(
                "User Agent",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
            )
            UserAgentMode.entries.forEach { mode ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            store.updateSettings { it.copy(userAgentMode = mode) }
                        }
                        .padding(vertical = 4.dp),
                ) {
                    RadioButton(
                        selected = settings.userAgentMode == mode,
                        onClick = {
                            store.updateSettings { it.copy(userAgentMode = mode) }
                        },
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(mode.label, style = MaterialTheme.typography.bodyLarge)
                    if (settings.userAgentMode == mode) {
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            if (settings.userAgentMode == UserAgentMode.CUSTOM) {
                var customUa by remember(settings.customUserAgent) {
                    mutableStateOf(settings.customUserAgent)
                }
                OutlinedTextField(
                    value = customUa,
                    onValueChange = { customUa = it },
                    label = { Text("User Agent custom") },
                    placeholder = { Text("Mozilla/5.0 ...") },
                    shape = RoundedCornerShape(16.dp),
                    trailingIcon = {
                        if (customUa != settings.customUserAgent) {
                            TextButton(
                                onClick = {
                                    store.updateSettings {
                                        it.copy(customUserAgent = customUa.trim())
                                    }
                                    Toast.makeText(
                                        context,
                                        "User Agent disimpan",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                },
                            ) { Text("Simpan") }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                )
            }
            SwitchRow("Gelapkan situs", settings.forceDarkWeb) { value ->
                store.updateSettings { it.copy(forceDarkWeb = value) }
            }
            SwitchRow(
                title = "Adblock",
                subtitle = "Filter uBlock Origin + EasyList",
                checked = settings.adBlock,
                onCheckedChange = { value ->
                    store.updateSettings { it.copy(adBlock = value) }
                },
            )
            if (settings.adBlock) {
                ActionRow("Perbarui filter adblock") {
                    Toast.makeText(context, "Mengunduh filter…", Toast.LENGTH_SHORT).show()
                    scope.launch {
                        val count = app.mb.account.browser.AdBlocker.refreshNow()
                        Toast.makeText(
                            context,
                            if (count > 0) "Filter diperbarui · $count aturan" else "Gagal mengunduh filter",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
            }
            SwitchRow(
                title = "Nonaktifkan Redirect ke App Secara Otomatis",
                subtitle = "Tautan Telegram, WhatsApp, dll tetap di dalam app",
                checked = settings.disableAutoAppRedirect,
                onCheckedChange = { value ->
                    store.updateSettings { it.copy(disableAutoAppRedirect = value) }
                },
            )
            Column(Modifier.padding(vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Ukuran teks",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "${zoom.toInt()}%",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val sliderState = rememberSliderState(
                    value = zoom,
                    steps = 14,
                    trackRange = 50f..200f,
                )
                Slider(
                    state = sliderState,
                    onValueChange = {
                        sliderState.value = it
                        zoom = it
                    },
                    onValueChangeFinished = {
                        store.updateSettings { it.copy(textZoom = zoom.toInt()) }
                    },
                )
            }

            SectionLabel("Keamanan", Modifier.padding(top = 22.dp, bottom = 6.dp))
            SwitchRow(
                title = "Kunci aplikasi",
                subtitle = "Sidik jari / PIN saat dibuka",
                checked = settings.appLock,
                onCheckedChange = { value ->
                    if (value && !AppLock.canLock(context)) {
                        Toast.makeText(
                            context,
                            "Aktifkan kunci layar dulu",
                            Toast.LENGTH_SHORT,
                        ).show()
                    } else if (!value && settings.appLock) {
                        AppLock.authenticate(activity) { ok ->
                            if (ok) store.updateSettings { it.copy(appLock = false) }
                        }
                    } else {
                        store.updateSettings { it.copy(appLock = value) }
                    }
                },
            )
            SwitchRow(
                title = "Proteksi layar",
                subtitle = "Blokir screenshot & rekaman",
                checked = settings.secureScreen,
                onCheckedChange = { value ->
                    store.updateSettings { it.copy(secureScreen = value) }
                },
            )
            SwitchRow(
                title = "Hapus cache saat keluar",
                checked = settings.clearCacheOnExit,
                onCheckedChange = { value ->
                    store.updateSettings { it.copy(clearCacheOnExit = value) }
                },
            )

            SectionLabel("Ekstensi", Modifier.padding(top = 22.dp, bottom = 6.dp))
            if (settings.extensions.isEmpty()) {
                Text(
                    "Belum ada ekstensi. Tambahkan JavaScript/CSS sendiri, " +
                        "dijalankan otomatis di halaman yang cocok.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
            settings.extensions.forEach { ext ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { editingExtension = ext }
                        .padding(vertical = 8.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            ext.name.ifBlank { "Ekstensi" },
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            ext.match,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = ext.enabled,
                        onCheckedChange = { enabled ->
                            store.updateSettings { current ->
                                current.copy(
                                    extensions = current.extensions.map {
                                        if (it.id == ext.id) {
                                            it.copy(enabled = enabled)
                                        } else {
                                            it
                                        }
                                    },
                                )
                            }
                        },
                    )
                }
            }
            ActionRow("Tambah ekstensi") {
                editingExtension = Extension(name = "Ekstensi baru")
            }
            ActionRow("Impor ekstensi (.js / Firefox .xpi)") {
                extensionImportLauncher.launch(
                    arrayOf("*/*"),
                )
            }

            SectionLabel("Update", Modifier.padding(top = 22.dp, bottom = 6.dp))
            SwitchRow(
                title = "Update otomatis",
                subtitle = "Cek rilis terbaru secara realtime di dalam app",
                checked = settings.autoUpdate,
                onCheckedChange = { value ->
                    store.updateSettings { it.copy(autoUpdate = value) }
                },
            )
            ActionRow(if (checkingUpdate) "Mengecek update…" else "Cek update sekarang") {
                if (!checkingUpdate) {
                    checkingUpdate = true
                    scope.launch {
                        when (val result = Updater.checkForUpdate()) {
                            is UpdateCheck.Available -> manualUpdate = result.info
                            UpdateCheck.UpToDate -> Toast.makeText(
                                context,
                                "Sudah versi terbaru (${BuildConfig.VERSION_NAME})",
                                Toast.LENGTH_SHORT,
                            ).show()
                            is UpdateCheck.Failed -> Toast.makeText(
                                context,
                                "Gagal cek update: ${result.reason}",
                                Toast.LENGTH_LONG,
                            ).show()
                        }
                        checkingUpdate = false
                    }
                }
            }

            SectionLabel("Data", Modifier.padding(top = 22.dp, bottom = 6.dp))
            InfoRow("Penyimpanan app", storageText)
            InfoRow("Akun", state.accounts.size.toString())
            ActionRow("Bersihkan cache semua akun") {
                state.accounts.forEach { account ->
                    Profiles.clearCache(
                        context,
                        account,
                        SessionRegistry.peek(account.id)?.liveWebViews().orEmpty(),
                    )
                }
                Toast.makeText(context, "Cache dibersihkan", Toast.LENGTH_SHORT).show()
            }
            ActionRow(
                "Hapus data semua akun",
                color = MaterialTheme.colorScheme.error,
            ) {
                confirmClearData = true
            }
            ActionRow("Ekspor akun") {
                exportLauncher.launch("mb-account.json")
            }
            ActionRow("Impor akun") {
                importLauncher.launch(arrayOf("application/json", "text/plain"))
            }

            SectionLabel("Tentang", Modifier.padding(top = 22.dp, bottom = 12.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(R.drawable.ic_launcher_foreground),
                            contentDescription = null,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(16.dp)),
                        )
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(
                                "MB Account",
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                "Versi ${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    DeveloperCard(developer = developer, avatar = avatar)
                    Spacer(Modifier.height(10.dp))
                    InfoRow("Developer", "Xbibz Official Technology ID")
                    InfoRow("Package", "app.mb.account")
                    val crashFile = java.io.File(context.filesDir, "last-crash.txt")
                    if (crashFile.exists()) {
                        ActionRow("Salin log crash terakhir") {
                            val clipboard = context.getSystemService(
                                android.content.ClipboardManager::class.java,
                            )
                            clipboard.setPrimaryClip(
                                android.content.ClipData.newPlainText(
                                    "MB Account crash",
                                    crashFile.readText(),
                                ),
                            )
                            Toast.makeText(
                                context,
                                "Log crash disalin",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                    InfoRow(
                        "Isolasi sesi",
                        if (Profiles.supported) "Aktif" else "WebView lama",
                    )
                    InfoRow("WebView", Profiles.webViewVersion(context))
                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                ignoreFailure {
                                    context.startActivity(
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse(
                                                "https://github.com/XbibzOfficial777/MB-Account",
                                            ),
                                        ),
                                    )
                                }
                            }
                            .padding(vertical = 8.dp),
                    ) {
                        Text(
                            "GitHub",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }

    editingExtension?.let { ext ->
        ExtensionEditorDialog(
            extension = ext,
            isNew = settings.extensions.none { it.id == ext.id },
            onDismiss = { editingExtension = null },
            onSave = { saved ->
                store.updateSettings { current ->
                    val exists = current.extensions.any { it.id == saved.id }
                    current.copy(
                        extensions = if (exists) {
                            current.extensions.map {
                                if (it.id == saved.id) saved else it
                            }
                        } else {
                            current.extensions + saved
                        },
                    )
                }
                editingExtension = null
            },
            onDelete = {
                store.updateSettings { current ->
                    current.copy(
                        extensions = current.extensions.filter { it.id != ext.id },
                    )
                }
                editingExtension = null
            },
        )
    }

    manualUpdate?.let { info ->
        UpdateDialog(
            info = info,
            onDismiss = { manualUpdate = null },
        )
    }

    if (confirmClearData) {
        AlertDialog(
            onDismissRequest = { confirmClearData = false },
            title = { Text("Hapus data semua akun?") },
            text = { Text("Semua akun akan logout. Daftar akun tetap ada.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmClearData = false
                        state.accounts.forEach { account ->
                            Profiles.clearData(
                                context,
                                account,
                                SessionRegistry.peek(account.id)?.liveWebViews().orEmpty(),
                            )
                        }
                        // No isolated profiles: per-account clearData
                        // deliberately skips the shared store, so wipe
                        // it once here — this action is all accounts.
                        if (!Profiles.supported) Profiles.clearSharedData()
                        Toast.makeText(context, "Data dihapus", Toast.LENGTH_SHORT).show()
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
}

@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    subtitle: String? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun ActionRow(
    label: String,
    color: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    Column {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = color,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 13.dp),
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

private fun dirSize(file: File?): Long {
    if (file == null || !file.exists()) return 0L
    if (file.isFile) return file.length()
    return file.listFiles()?.sumOf { dirSize(it) } ?: 0L
}

private fun formatBytes(bytes: Long): String {
    val kb = 1024.0
    val mb = kb * 1024
    val gb = mb * 1024
    return when {
        bytes >= gb -> "%.2f GB".format(bytes / gb)
        bytes >= mb -> "%.1f MB".format(bytes / mb)
        bytes >= kb -> "%.0f KB".format(bytes / kb)
        else -> "$bytes B"
    }
}


@Composable
private fun DeveloperCard(
    developer: DeveloperProfile?,
    avatar: android.graphics.Bitmap?,
) {
    val context = LocalContext.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                val url = developer?.htmlUrl
                    ?: "https://github.com/XbibzOfficial777"
                ignoreFailure {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }
            },
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (avatar != null) {
                    Image(
                        bitmap = avatar.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape),
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "X",
                            color = MaterialTheme.colorScheme.onPrimary,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        developer?.name?.ifBlank { null }
                            ?: "Xbibz Official Developer",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "@" + (developer?.login ?: "XbibzOfficial777"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "GitHub",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            developer?.bio?.takeIf { it.isNotBlank() }?.let { bio ->
                Spacer(Modifier.height(10.dp))
                Text(bio, style = MaterialTheme.typography.bodyMedium)
            }
            if (developer != null && developer.publicRepos >= 0) {
                Spacer(Modifier.height(12.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    ProfileStat(developer.publicRepos.toString(), "Repo")
                    ProfileStat(developer.followers.toString(), "Followers")
                    ProfileStat(developer.following.toString(), "Following")
                }
                val meta = listOf(developer.location, developer.blog)
                    .filter { it.isNotBlank() }
                if (meta.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        meta.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileStat(value: String, label: String) {
    Column {
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** In-app update prompt: download with progress, then system installer. */
@Composable
internal fun UpdateDialog(
    info: UpdateInfo,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var progress by remember { mutableFloatStateOf(-1f) }
    var failed by remember { mutableStateOf(false) }
    var paused by remember { mutableStateOf(false) }
    val control = remember { DownloadControl() }
    val readyFile = remember(info.version) {
        Updater.downloadedFile(context, info)
    }
    val partial = remember(info.version) {
        Updater.partialBytes(context, info)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update v${info.version}") },
        text = {
            Column {
                Text(
                    when {
                        readyFile != null ->
                            "Update sudah terunduh. Tinggal pasang."
                        partial > 0 && progress < 0f ->
                            "Unduhan terjeda. Lanjutkan dari " +
                                "${partial / 1024} KB."
                        else ->
                            "Versi baru tersedia. Unduh dan pasang " +
                                "langsung dari sini."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (info.notes.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        MarkdownText(info.notes)
                    }
                }
                if (progress >= 0f) {
                    Spacer(Modifier.height(16.dp))
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${(progress * 100).toInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (failed) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Unduhan gagal. Coba lagi.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            when {
                readyFile != null -> Button(
                    onClick = {
                        runCatching { Updater.install(context, readyFile) }
                            .onFailure { failed = true }
                        onDismiss()
                    },
                ) { Text("Pasang update") }

                progress >= 0f && !paused -> Button(
                    onClick = {
                        control.paused = true
                        paused = true
                    },
                ) { Text("Jeda") }

                else -> Button(
                    onClick = {
                        failed = false
                        paused = false
                        control.paused = false
                        if (progress < 0f) progress = 0f
                        scope.launch {
                            when (
                                val result = Updater.download(
                                    context,
                                    info,
                                    control,
                                ) { value -> progress = value }
                            ) {
                                is DownloadResult.Completed -> {
                                    progress = 1f
                                    runCatching {
                                        Updater.install(context, result.file)
                                    }.onFailure { failed = true }
                                    onDismiss()
                                }
                                DownloadResult.Paused -> paused = true
                                is DownloadResult.Failed -> {
                                    failed = true
                                    progress = -1f
                                }
                            }
                        }
                    },
                ) {
                    Text(
                        when {
                            paused -> "Lanjutkan"
                            partial > 0 -> "Lanjutkan unduhan"
                            else -> "Update sekarang"
                        },
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Nanti") }
        },
    )
}


@Composable
private fun ExtensionEditorDialog(
    extension: Extension,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (Extension) -> Unit,
    onDelete: () -> Unit,
) {
    var name by remember(extension.id) { mutableStateOf(extension.name) }
    var match by remember(extension.id) { mutableStateOf(extension.match) }
    var code by remember(extension.id) { mutableStateOf(extension.code) }
    var css by remember(extension.id) { mutableStateOf(extension.css) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Ekstensi baru" else "Edit ekstensi") },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = match,
                    onValueChange = { match = it },
                    label = { Text("Berlaku di host (* = semua)") },
                    placeholder = { Text("*.example.com") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("JavaScript") },
                    placeholder = { Text("document.body.style.background = '#000'") },
                    minLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = css,
                    onValueChange = { css = it },
                    label = { Text("CSS") },
                    placeholder = { Text(".iklan { display: none }") },
                    minLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!isNew) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onDelete) {
                        Text("Hapus ekstensi", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        extension.copy(
                            name = name.trim(),
                            match = match.trim().ifBlank { "*" },
                            code = code,
                            css = css,
                        ),
                    )
                },
                enabled = name.isNotBlank() && (code.isNotBlank() || css.isNotBlank()),
            ) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        },
    )
}


/**
 * Import a userscript (.js) or a Firefox extension (.xpi, a zip with
 * manifest.json). For .xpi we run its content_scripts (JS + CSS) as a
 * userscript; background pages and WebExtension APIs are not available
 * in WebView.
 */
private fun parseExtensionFile(
    context: android.content.Context,
    uri: android.net.Uri,
): Extension? {
    val bytes = context.contentResolver.openInputStream(uri)
        ?.readBytes() ?: return null
    val isZip = bytes.size > 4 &&
        bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
    if (!isZip) {
        return Extension(name = "Ekstensi", code = String(bytes))
    }
    val files = mutableMapOf<String, ByteArray>()
    java.util.zip.ZipInputStream(bytes.inputStream()).use { zip ->
        var entry = zip.nextEntry
        while (entry != null) {
            if (!entry.isDirectory) {
                files[entry.name] = zip.readBytes()
            }
            entry = zip.nextEntry
        }
    }
    val manifestBytes = files["manifest.json"] ?: return null
    val manifest = org.json.JSONObject(String(manifestBytes))
    val name = manifest.optString("name", "Ekstensi Firefox")
        .takeUnless { it.startsWith("__MSG_") } ?: "Ekstensi Firefox"
    val scripts = manifest.optJSONArray("content_scripts")
    val code = StringBuilder()
    val css = StringBuilder()
    var match = "*"
    if (scripts != null) {
        for (i in 0 until scripts.length()) {
            val item = scripts.optJSONObject(i) ?: continue
            val matches = item.optJSONArray("matches")
            if (matches != null && matches.length() > 0) {
                val pattern = matches.optString(0)
                match = pattern
                    .substringAfter("://", pattern)
                    .substringBefore("/")
                    .ifBlank { "*" }
            }
            val jsFiles = item.optJSONArray("js")
            if (jsFiles != null) {
                for (j in 0 until jsFiles.length()) {
                    files[jsFiles.optString(j).trimStart('/')]?.let {
                        code.append(String(it)).append("\n")
                    }
                }
            }
            val cssFiles = item.optJSONArray("css")
            if (cssFiles != null) {
                for (j in 0 until cssFiles.length()) {
                    files[cssFiles.optString(j).trimStart('/')]?.let {
                        css.append(String(it)).append("\n")
                    }
                }
            }
        }
    }
    return Extension(
        name = name,
        match = match,
        code = code.toString(),
        css = css.toString(),
    )
}
