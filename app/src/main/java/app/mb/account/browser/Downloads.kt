package app.mb.account.browser

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import androidx.core.content.FileProvider
import app.mb.account.data.ignoreFailure
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

enum class DownloadStatus { RUNNING, PAUSED, DONE, FAILED, CANCELLED }

data class DownloadItem(
    val id: String = UUID.randomUUID().toString(),
    val url: String,
    val fileName: String,
    val mimeType: String = "",
    val accountName: String = "",
    val totalBytes: Long = -1,
    val downloadedBytes: Long = 0,
    val status: DownloadStatus = DownloadStatus.RUNNING,
    val createdAt: Long = System.currentTimeMillis(),
    val localPath: String = "",
    val contentUri: String = "",
    val error: String = "",
    val speedBps: Long = 0,
) {
    val progress: Float
        get() = if (totalBytes > 0) {
            (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
        } else {
            -1f
        }
}

/**
 * In-app download manager, Chrome-class: pause/resume with HTTP Range,
 * progress + speed + ETA, retry, cancel, open/share/delete, persisted
 * across restarts. Completed files land in public Downloads/MB Account.
 * Cookies and User-Agent come from the account that started the download,
 * so logged-in downloads work per isolated profile.
 */
object Downloads {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _items = MutableStateFlow<List<DownloadItem>>(emptyList())
    val items: StateFlow<List<DownloadItem>> = _items
    private val jobs = mutableMapOf<String, Job>()
    private val controls = mutableMapOf<String, Boolean>() // paused flags
    @Volatile private var appContext: Context? = null
    @Volatile private var loaded = false

    fun init(context: Context) {
        appContext = context.applicationContext
        if (loaded) return
        loaded = true
        scope.launch {
            val saved = load(context)
            _items.value = saved.map {
                if (it.status == DownloadStatus.RUNNING) {
                    it.copy(status = DownloadStatus.PAUSED, speedBps = 0)
                } else {
                    it
                }
            }
        }
    }

    fun enqueue(
        context: Context,
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?,
        cookie: String?,
        accountName: String,
    ): DownloadItem {
        init(context)
        val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
        val item = DownloadItem(
            url = url,
            fileName = fileName,
            mimeType = mimeType.orEmpty(),
            accountName = accountName,
        )
        _items.value = listOf(item) + _items.value
        start(item, userAgent, cookie)
        return item
    }

    private fun start(item: DownloadItem, userAgent: String?, cookie: String?) {
        val context = appContext ?: return
        controls[item.id] = false
        update(item.id) { it.copy(status = DownloadStatus.RUNNING, error = "") }
        jobs[item.id] = scope.launch {
            runCatching { transfer(context, item, userAgent, cookie) }
                .onFailure { error ->
                    if (controls[item.id] == true) {
                        update(item.id) {
                            it.copy(status = DownloadStatus.PAUSED, speedBps = 0)
                        }
                    } else {
                        update(item.id) {
                            it.copy(
                                status = DownloadStatus.FAILED,
                                speedBps = 0,
                                error = error.message ?: "Unduhan gagal",
                            )
                        }
                    }
                }
            persist()
        }
    }

    private fun transfer(
        context: Context,
        item: DownloadItem,
        userAgent: String?,
        cookie: String?,
    ) {
        val part = partFile(context, item)
        val existing = if (part.exists()) part.length() else 0L
        val connection = URL(item.url).openConnection() as HttpURLConnection
        connection.connectTimeout = 20_000
        connection.readTimeout = 60_000
        connection.instanceFollowRedirects = true
        userAgent?.let { connection.setRequestProperty("User-Agent", it) }
        cookie?.let { connection.setRequestProperty("Cookie", it) }
        if (existing > 0) {
            connection.setRequestProperty("Range", "bytes=$existing-")
        }
        val code = connection.responseCode
        val append = existing > 0 && code == HttpURLConnection.HTTP_PARTIAL
        require(code == HttpURLConnection.HTTP_OK || append) {
            "Server menjawab $code"
        }
        val total = when {
            append -> existing + connection.contentLengthLong
            connection.contentLengthLong > 0 -> connection.contentLengthLong
            else -> item.totalBytes
        }
        val mime = item.mimeType.ifBlank {
            connection.contentType?.substringBefore(';')?.trim().orEmpty()
        }
        update(item.id) { it.copy(totalBytes = total, mimeType = mime) }

        var downloaded = if (append) existing else 0L
        var lastTime = System.currentTimeMillis()
        var lastBytes = downloaded
        connection.inputStream.use { input ->
            FileOutputStream(part, append).use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    if (controls[item.id] == true) {
                        output.flush()
                        update(item.id) {
                            it.copy(
                                status = DownloadStatus.PAUSED,
                                downloadedBytes = downloaded,
                                speedBps = 0,
                            )
                        }
                        return
                    }
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    downloaded += read
                    val now = System.currentTimeMillis()
                    if (now - lastTime >= 500) {
                        val speed = (downloaded - lastBytes) * 1000 /
                            (now - lastTime).coerceAtLeast(1)
                        update(item.id) {
                            it.copy(downloadedBytes = downloaded, speedBps = speed)
                        }
                        lastTime = now
                        lastBytes = downloaded
                    }
                }
            }
        }
        if (total > 0 && part.length() != total) {
            error("Unduhan tidak lengkap")
        }
        val published = publish(context, part, item.fileName, mime)
        part.delete()
        update(item.id) {
            it.copy(
                status = DownloadStatus.DONE,
                downloadedBytes = downloaded,
                totalBytes = if (total > 0) total else downloaded,
                speedBps = 0,
                contentUri = published.first,
                localPath = published.second,
            )
        }
    }

    /** Copy the finished file into public Downloads/MB Account. */
    private fun publish(
        context: Context,
        part: File,
        fileName: String,
        mimeType: String,
    ): Pair<String, String> {
        val mime = mimeType.ifBlank {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(
                fileName.substringAfterLast('.', "").lowercase(),
            ) ?: "application/octet-stream"
        }
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(
                    MediaStore.Downloads.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/MB Account",
                )
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                values,
            ) ?: error("Tidak bisa menyimpan ke Downloads")
            context.contentResolver.openOutputStream(uri)?.use { output ->
                part.inputStream().use { it.copyTo(output) }
            } ?: error("Tidak bisa menulis file")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
            return uri.toString() to ""
        }
        @Suppress("DEPRECATION")
        val dir = File(
            Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS,
            ),
            "MB Account",
        ).apply { mkdirs() }
        var target = File(dir, fileName)
        var suffix = 1
        while (target.exists()) {
            val base = fileName.substringBeforeLast('.')
            val ext = fileName.substringAfterLast('.', "")
            target = File(dir, "$base ($suffix)" + if (ext.isEmpty()) "" else ".$ext")
            suffix++
        }
        part.copyTo(target)
        return "" to target.absolutePath
    }

    fun pause(id: String) {
        controls[id] = true
    }

    fun resume(context: Context, item: DownloadItem, cookie: String? = null) {
        init(context)
        start(item, null, cookie)
    }

    fun cancel(context: Context, item: DownloadItem) {
        controls[item.id] = true
        jobs[item.id]?.cancel()
        partFile(context, item).delete()
        update(item.id) {
            it.copy(status = DownloadStatus.CANCELLED, speedBps = 0)
        }
        scope.launch { persist() }
    }

    fun remove(context: Context, item: DownloadItem, deleteFile: Boolean) {
        cancel(context, item)
        if (deleteFile) {
            if (item.contentUri.isNotBlank()) {
                ignoreFailure {
                    context.contentResolver.delete(Uri.parse(item.contentUri), null, null)
                }
            }
            if (item.localPath.isNotBlank()) File(item.localPath).delete()
        }
        _items.value = _items.value.filterNot { it.id == item.id }
        scope.launch { persist() }
    }

    fun clearFinished(context: Context) {
        _items.value
            .filter {
                it.status == DownloadStatus.DONE ||
                    it.status == DownloadStatus.CANCELLED ||
                    it.status == DownloadStatus.FAILED
            }
            .forEach { partFile(context, it).delete() }
        _items.value = _items.value.filter {
            it.status == DownloadStatus.RUNNING ||
                it.status == DownloadStatus.PAUSED
        }
        scope.launch { persist() }
    }

    fun open(context: Context, item: DownloadItem): Boolean {
        val uri = when {
            item.contentUri.isNotBlank() -> Uri.parse(item.contentUri)
            item.localPath.isNotBlank() -> FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                File(item.localPath),
            )
            else -> return false
        }
        val mime = item.mimeType.ifBlank { "*/*" }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    fun share(context: Context, item: DownloadItem): Boolean {
        val uri = when {
            item.contentUri.isNotBlank() -> Uri.parse(item.contentUri)
            item.localPath.isNotBlank() -> FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                File(item.localPath),
            )
            else -> return false
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = item.mimeType.ifBlank { "*/*" }
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(
                Intent.createChooser(intent, item.fileName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.isSuccess
    }

    private fun partFile(context: Context, item: DownloadItem): File {
        val dir = File(context.cacheDir, "downloads").apply { mkdirs() }
        return File(dir, item.id + ".part")
    }

    private fun update(id: String, transform: (DownloadItem) -> DownloadItem) {
        _items.value = _items.value.map { if (it.id == id) transform(it) else it }
    }

    private fun storeFile(context: Context) = File(context.filesDir, "downloads.json")

    private fun persist() {
        val context = appContext ?: return
        ignoreFailure {
            val array = JSONArray()
            _items.value.forEach { item ->
                array.put(
                    JSONObject()
                        .put("id", item.id)
                        .put("url", item.url)
                        .put("fileName", item.fileName)
                        .put("mimeType", item.mimeType)
                        .put("accountName", item.accountName)
                        .put("totalBytes", item.totalBytes)
                        .put("downloadedBytes", item.downloadedBytes)
                        .put("status", item.status.name)
                        .put("createdAt", item.createdAt)
                        .put("localPath", item.localPath)
                        .put("contentUri", item.contentUri)
                        .put("error", item.error),
                )
            }
            storeFile(context).writeText(array.toString())
        }
    }

    private fun load(context: Context): List<DownloadItem> = runCatching {
        val file = storeFile(context)
        if (!file.exists()) return emptyList()
        val array = JSONArray(file.readText())
        List(array.length()) { index ->
            val json = array.getJSONObject(index)
            DownloadItem(
                id = json.optString("id"),
                url = json.optString("url"),
                fileName = json.optString("fileName"),
                mimeType = json.optString("mimeType"),
                accountName = json.optString("accountName"),
                totalBytes = json.optLong("totalBytes", -1),
                downloadedBytes = json.optLong("downloadedBytes"),
                status = runCatching {
                    DownloadStatus.valueOf(json.optString("status"))
                }.getOrDefault(DownloadStatus.PAUSED),
                createdAt = json.optLong("createdAt"),
                localPath = json.optString("localPath"),
                contentUri = json.optString("contentUri"),
                error = json.optString("error"),
            )
        }
    }.getOrDefault(emptyList())
}

fun formatBytes(bytes: Long): String = when {
    bytes < 0 -> "?"
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / 1048576.0)
    else -> "%.2f GB".format(bytes / 1073741824.0)
}

fun formatEta(item: DownloadItem): String {
    if (item.speedBps <= 0 || item.totalBytes <= 0) return ""
    val seconds = (item.totalBytes - item.downloadedBytes) / item.speedBps
    return when {
        seconds < 60 -> " · $seconds dtk lagi"
        seconds < 3600 -> " · ${seconds / 60} mnt lagi"
        else -> " · ${seconds / 3600} jam lagi"
    }
}
