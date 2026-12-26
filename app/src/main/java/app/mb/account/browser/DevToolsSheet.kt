package app.mb.account.browser

import android.webkit.WebView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mb.account.data.Account
import app.mb.account.data.CookieParser
import app.mb.account.data.ParsedCookie
import app.mb.account.data.UrlResolver

/**
 * Built-in DevTools for the active tab: Console, Cookies, Info.
 * Cookies are fetched automatically from the account's isolated profile
 * (including HttpOnly, via the profile CookieManager) and parsed properly.
 */
@Composable
internal fun DevToolsSheet(
    account: Account,
    webView: WebView?,
    ui: TabUiState,
    consoleEntries: List<ConsoleEntry>,
    consoleVersion: Int,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }

    SheetContainer(title = "DevTools", onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth()) {
            SingleChoiceSegmentedButtonRow(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
            ) {
                listOf("Console", "Cookies", "Info").forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = tab == index,
                        onClick = { tab = index },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = 3),
                    ) { Text(label) }
                }
            }
            Spacer(Modifier.height(10.dp))
            when (tab) {
                0 -> ConsoleTab(
                    webView = webView,
                    entries = consoleEntries,
                    version = consoleVersion,
                )
                1 -> CookiesTab(account = account, webView = webView, url = ui.url)
                else -> InfoTab(account = account, webView = webView, ui = ui)
            }
        }
    }
}

@Composable
private fun ConsoleTab(
    webView: WebView?,
    entries: List<ConsoleEntry>,
    version: Int,
) {
    var input by remember { mutableStateOf("") }
    val results = remember { mutableStateListOf<String>() }
    val listState = rememberLazyListState()

    LaunchedEffect(entries.size, results.size, version) {
        val total = entries.size + results.size
        if (total > 0) listState.animateScrollToItem(total - 1)
    }

    Column(Modifier.fillMaxWidth()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .height(320.dp)
                .padding(horizontal = 20.dp),
        ) {
            items(entries) { entry ->
                val color = when (entry.level) {
                    "ERROR" -> MaterialTheme.colorScheme.error
                    "WARNING" -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Column(Modifier.padding(vertical = 4.dp)) {
                    Text(
                        entry.message,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (entry.source.isNotBlank()) {
                        Text(
                            "${UrlResolver.displayHost(entry.source)}:${entry.line} · ${entry.level}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = color,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            items(results) { result ->
                Text(
                    result,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            if (entries.isEmpty() && results.isEmpty()) {
                item {
                    Text(
                        "Console kosong",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Text(
                ">",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(8.dp))
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("JavaScript…", fontFamily = FontFamily.Monospace) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        val code = input.trim()
                        if (code.isNotEmpty()) {
                            results.add("> $code")
                            when (code.lowercase()) {
                                "help" -> results.add(
                                    "Perintah: help, clear, cookies, ua, " +
                                        "url, title, reload — atau JavaScript apa pun",
                                )
                                "clear" -> results.clear()
                                "cookies" -> results.add(
                                    "Buka tab Cookies di atas",
                                )
                                "ua" -> results.add(
                                    webView?.settings?.userAgentString ?: "-",
                                )
                                "url" -> results.add(webView?.url ?: "-")
                                "title" -> results.add(webView?.title ?: "-")
                                "reload" -> webView?.reload()
                                else -> webView?.evaluateJavascript(
                                    "(function(){try{var r=eval(" +
                                        org.json.JSONObject.quote(code) +
                                        ");return r===undefined?'undefined':" +
                                        "(typeof r==='object'?" +
                                        "JSON.stringify(r,null,2):String(r))}" +
                                        "catch(e){return 'Error: '+e.message}})()",
                                ) { value ->
                                    results.add(
                                        value
                                            ?.let {
                                                runCatching {
                                                    org.json.JSONArray("[$it]")
                                                        .optString(0, it)
                                                }.getOrDefault(it)
                                            }
                                            ?: "undefined",
                                    )
                                }
                            }
                            input = ""
                        }
                    },
                ),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun CookiesTab(account: Account, webView: WebView?, url: String) {
    val context = LocalContext.current
    var cookies by remember { mutableStateOf<List<ParsedCookie>>(emptyList()) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var newName by remember { mutableStateOf("") }
    var newValue by remember { mutableStateOf("") }

    // Auto-fetch cookies for the current page from the account profile.
    LaunchedEffect(url, refreshKey) {
        val header = runCatching {
            Profiles.cookieManager(account).getCookie(url)
        }.getOrNull()
        cookies = CookieParser.parse(header)
    }

    Column(Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    UrlResolver.displayHost(url),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${cookies.size} cookie",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { refreshKey++ }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Muat ulang cookie")
            }
            IconButton(
                onClick = { copyText(context, CookieParser.toHeader(cookies)) },
                enabled = cookies.isNotEmpty(),
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = "Salin semua")
            }
            TextButton(
                onClick = {
                    copyText(
                        context,
                        CookieParser.toJson(cookies, UrlResolver.displayHost(url)),
                    )
                },
                enabled = cookies.isNotEmpty(),
            ) { Text("JSON") }
        }

        if (cookies.isEmpty()) {
            Text(
                "Tidak ada cookie",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
            )
        } else {
            LazyColumn(
                Modifier
                    .fillMaxWidth()
                    .height(300.dp),
            ) {
                items(cookies, key = { it.name }) { cookie ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp)
                            .clickable { copyText(context, "${cookie.name}=${cookie.rawValue}") },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    cookie.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    cookie.value,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(
                                onClick = {
                                    val manager = Profiles.cookieManager(account)
                                    manager.setCookie(
                                        url,
                                        "${cookie.name}=; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/",
                                    )
                                    manager.flush()
                                    refreshKey++
                                },
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "Hapus cookie",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Set a cookie manually.
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text("Nama") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = newValue,
                onValueChange = { newValue = it },
                label = { Text("Nilai") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1.4f),
            )
            Button(
                onClick = {
                    val manager = Profiles.cookieManager(account)
                    manager.setCookie(url, "${newName.trim()}=${newValue.trim()}; Path=/")
                    manager.flush()
                    newName = ""
                    newValue = ""
                    refreshKey++
                    webView?.reload()
                },
                enabled = newName.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
            ) { Text("Set") }
        }
    }
}

@Composable
private fun InfoTab(account: Account, webView: WebView?, ui: TabUiState) {
    var storageInfo by remember { mutableStateOf("…") }
    var domInfo by remember { mutableStateOf("…") }

    LaunchedEffect(ui.url) {
        webView?.evaluateJavascript(
            "(function(){try{return 'localStorage: '+localStorage.length+" +
                "' · sessionStorage: '+sessionStorage.length}catch(e){return '-'}})()",
        ) { value -> storageInfo = value?.trim('"') ?: "-" }
        webView?.evaluateJavascript(
            "(function(){try{return document.documentElement.outerHTML.length+' byte · '+" +
                "document.querySelectorAll('*').length+' elemen'}catch(e){return '-'}})()",
        ) { value -> domInfo = value?.trim('"') ?: "-" }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 6.dp),
    ) {
        InfoLine("Akun", account.name)
        InfoLine("URL", ui.url)
        InfoLine("Judul", ui.title.ifBlank { "-" })
        InfoLine("User Agent", webView?.settings?.userAgentString ?: "-")
        InfoLine("Storage", storageInfo)
        InfoLine("DOM", domInfo)
        InfoLine("Isolasi sesi", if (Profiles.supported) "Aktif" else "WebView lama")
        Spacer(Modifier.height(10.dp))
        TextButton(
            onClick = {
                webView?.evaluateJavascript(
                    "localStorage.clear();sessionStorage.clear();location.reload()",
                    null,
                )
            },
        ) {
            Icon(
                Icons.Filled.DeleteSweep,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text("Hapus storage situs ini", color = MaterialTheme.colorScheme.error)
        }
        Text(
            "Cookie HttpOnly ikut terbaca lewat profil akun.",
            style = MaterialTheme.typography.bodySmall,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp, bottom = 14.dp),
        )
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Column(Modifier.padding(vertical = 5.dp)) {
        Text(
            label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = FontFamily.Monospace,
        )
    }
}
