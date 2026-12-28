package app.mb.account.browser

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { Downloads.init(context) }
    val items by Downloads.items.collectAsState()
    var query by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    val visible = items.filter {
        query.isBlank() || it.fileName.contains(query, ignoreCase = true)
    }
    val active = items.count { it.status == DownloadStatus.RUNNING }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(
            initialValue = androidx.compose.material3.SheetValue.Hidden,
            enabledValues = setOf(
                androidx.compose.material3.SheetValue.Hidden,
                androidx.compose.material3.SheetValue.Expanded,
            ),
        ),
    ) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Download, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text(
                    "Unduhan",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (active > 0) {
                    Text(
                        "$active berjalan",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (items.isNotEmpty()) {
                    TextButton(onClick = { confirmClear = true }) {
                        Text("Bersihkan")
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Cari unduhan") },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            if (visible.isEmpty()) {
                Text(
                    "Belum ada unduhan",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            } else {
                LazyColumn(
                    Modifier.heightIn(max = 480.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(visible, key = { it.id }) { item ->
                        DownloadRow(item)
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Bersihkan daftar?") },
            text = { Text("File yang sudah terunduh tetap di Downloads.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        Downloads.clearFinished(context)
                        confirmClear = false
                    },
                ) { Text("Bersihkan") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text("Batal")
                }
            },
        )
    }
}

@Composable
private fun DownloadRow(item: DownloadItem) {
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = item.status == DownloadStatus.DONE) {
                if (!Downloads.open(context, item)) {
                    Toast.makeText(
                        context,
                        "Tidak ada aplikasi untuk membuka file ini",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            },
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.AutoMirrored.Filled.InsertDriveFile,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        item.fileName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        statusText(item),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (item.status == DownloadStatus.FAILED) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                when (item.status) {
                    DownloadStatus.RUNNING -> IconButton(
                        onClick = { Downloads.pause(item.id) },
                    ) {
                        Icon(Icons.Filled.Pause, contentDescription = "Jeda")
                    }
                    DownloadStatus.PAUSED -> IconButton(
                        onClick = { Downloads.resume(context, item) },
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "Lanjut")
                    }
                    DownloadStatus.FAILED,
                    DownloadStatus.CANCELLED -> IconButton(
                        onClick = { Downloads.resume(context, item) },
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Ulangi")
                    }
                    DownloadStatus.DONE -> IconButton(
                        onClick = { Downloads.share(context, item) },
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = "Bagikan")
                    }
                }
                if (item.status == DownloadStatus.RUNNING ||
                    item.status == DownloadStatus.PAUSED
                ) {
                    IconButton(onClick = { Downloads.cancel(context, item) }) {
                        Icon(Icons.Filled.Close, contentDescription = "Batalkan")
                    }
                } else {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Hapus")
                    }
                }
            }
            if (item.status == DownloadStatus.RUNNING ||
                item.status == DownloadStatus.PAUSED
            ) {
                Spacer(Modifier.height(10.dp))
                if (item.progress >= 0f) {
                    LinearProgressIndicator(
                        progress = { item.progress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Hapus unduhan?") },
            text = { Text(item.fileName) },
            confirmButton = {
                TextButton(
                    onClick = {
                        Downloads.remove(context, item, deleteFile = true)
                        confirmDelete = false
                    },
                ) { Text("Hapus file") }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            Downloads.remove(context, item, deleteFile = false)
                            confirmDelete = false
                        },
                    ) { Text("Dari daftar") }
                    TextButton(onClick = { confirmDelete = false }) {
                        Text("Batal")
                    }
                }
            },
        )
    }
}

private fun statusText(item: DownloadItem): String {
    val account = if (item.accountName.isNotBlank()) {
        " · ${item.accountName}"
    } else {
        ""
    }
    return when (item.status) {
        DownloadStatus.RUNNING -> {
            val percent = if (item.progress >= 0f) {
                "${(item.progress * 100).toInt()}% · "
            } else {
                ""
            }
            percent + formatBytes(item.downloadedBytes) +
                " / " + formatBytes(item.totalBytes) +
                if (item.speedBps > 0) {
                    " · ${formatBytes(item.speedBps)}/dtk"
                } else {
                    ""
                } + formatEta(item) + account
        }
        DownloadStatus.PAUSED ->
            "Terjeda · ${formatBytes(item.downloadedBytes)}" +
                " / ${formatBytes(item.totalBytes)}$account"
        DownloadStatus.DONE ->
            "Selesai · ${formatBytes(item.totalBytes)}$account"
        DownloadStatus.FAILED -> "Gagal · ${item.error}$account"
        DownloadStatus.CANCELLED -> "Dibatalkan$account"
    }
}
