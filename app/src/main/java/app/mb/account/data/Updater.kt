package app.mb.account.data

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import app.mb.account.BuildConfig
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class UpdateInfo(
    val version: String,
    val tag: String,
    val notes: String,
    val apkUrl: String,
    val apkName: String,
    val apkSize: Long,
    val htmlUrl: String,
)

data class DeveloperProfile(
    val login: String,
    val name: String,
    val bio: String,
    val avatarUrl: String,
    val htmlUrl: String,
    val followers: Int,
    val following: Int,
    val publicRepos: Int,
    val location: String,
    val blog: String,
)

/**
 * In-app auto update, synced with GitHub Releases in realtime.
 *
 * The app checks the latest release while it is open (on launch and
 * periodically), shows the update inside the app, downloads the APK that
 * matches the device ABI with progress, and hands it to the system
 * installer. No need to leave the app or refresh anything manually;
 * Android still asks the user to confirm the actual install.
 */
sealed interface UpdateCheck {
    data class Available(val info: UpdateInfo) : UpdateCheck
    data object UpToDate : UpdateCheck
    data class Failed(val reason: String) : UpdateCheck
}

object Updater {

    private const val REPO = "XbibzOfficial777/MB-Account"
    private const val API = "https://api.github.com"

    suspend fun checkForUpdate(): UpdateCheck = withContext(Dispatchers.IO) {
        // Primary: GitHub API (rich metadata + changelog).
        val apiResult = runCatching { checkViaApi() }
        apiResult.getOrNull()?.let { return@withContext it }
        // Fallback: releases/latest redirect (no API rate limit).
        val fallback = runCatching { checkViaRedirect() }
        fallback.getOrNull()?.let { return@withContext it }
        UpdateCheck.Failed(
            apiResult.exceptionOrNull()?.message
                ?: fallback.exceptionOrNull()?.message
                ?: "Tidak bisa menghubungi GitHub",
        )
    }

    private fun checkViaApi(): UpdateCheck {
        val json = JSONObject(get("$API/repos/$REPO/releases/latest"))
        val tag = json.optString("tag_name")
        val version = tag.removePrefix("v")
        if (version.isBlank()) throw IllegalStateException("Respons GitHub kosong")
        if (!isNewer(version, BuildConfig.VERSION_NAME)) return UpdateCheck.UpToDate
        val assets = json.optJSONArray("assets")
            ?: throw IllegalStateException("Rilis tanpa file")
        val abis = Build.SUPPORTED_ABIS.toList()
        val apkAssets = (0 until assets.length())
            .map { assets.getJSONObject(it) }
            .filter { it.optString("name").endsWith(".apk") }
        val universal = apkAssets.firstOrNull {
            it.optString("name").contains("universal")
        }
        val chosen = abis.firstNotNullOfOrNull { abi ->
            apkAssets.firstOrNull { it.optString("name").contains(abi) }
        }
        val asset = chosen ?: universal
            ?: throw IllegalStateException("APK tidak ditemukan di rilis")
        return UpdateCheck.Available(
            UpdateInfo(
                version = version,
                tag = tag,
                notes = json.optString("body"),
                apkUrl = asset.optString("browser_download_url"),
                apkName = asset.optString("name"),
                apkSize = asset.optLong("size"),
                htmlUrl = json.optString("html_url"),
            ),
        )
    }

    private fun checkViaRedirect(): UpdateCheck {
        val connection = URL("https://github.com/$REPO/releases/latest")
            .openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 15_000
        connection.readTimeout = 20_000
        connection.setRequestProperty("User-Agent", "MB-Account-Updater")
        val location = connection.getHeaderField("Location")
            ?: throw IllegalStateException("Redirect rilis tidak ditemukan")
        val tag = location.substringAfterLast("/tag/").substringBefore('?')
        val version = tag.removePrefix("v")
        if (version.isBlank() || version == location) {
            throw IllegalStateException("Versi rilis tidak terbaca")
        }
        if (!isNewer(version, BuildConfig.VERSION_NAME)) return UpdateCheck.UpToDate
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "universal"
        val apkName = "MB-Account-v$version-$abi.apk"
        val notes = runCatching {
            get("https://raw.githubusercontent.com/$REPO/main/CHANGELOG.md")
                .substringAfter("## [$version]", "")
                .substringBefore("\n## [")
                .trim()
        }.getOrDefault("")
        return UpdateCheck.Available(
            UpdateInfo(
                version = version,
                tag = tag,
                notes = notes,
                apkUrl = "https://github.com/$REPO/releases/download/$tag/$apkName",
                apkName = apkName,
                apkSize = 0L,
                htmlUrl = location,
            ),
        )
    }

    suspend fun download(
        context: Context,
        info: UpdateInfo,
        onProgress: (Float) -> Unit,
    ): File? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "shared/updates").apply { mkdirs() }
            val file = File(dir, info.apkName)
            val connection = URL(info.apkUrl).openConnection() as HttpURLConnection
            connection.connectTimeout = 20_000
            connection.readTimeout = 60_000
            connection.setRequestProperty("User-Agent", "MB-Account-Updater")
            connection.instanceFollowRedirects = true
            val total = if (info.apkSize > 0) info.apkSize else connection.contentLengthLong
            connection.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (total > 0) {
                            withContext(Dispatchers.Main) {
                                onProgress(downloaded.toFloat() / total.toFloat())
                            }
                        }
                    }
                }
            }
            if (total > 0 && file.length() != total) {
                file.delete()
                return@runCatching null
            }
            file
        }.getOrNull()
    }

    fun install(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    suspend fun fetchDeveloper(): DeveloperProfile? = withContext(Dispatchers.IO) {
        runCatching {
            val json = JSONObject(get("$API/users/XbibzOfficial777"))
            DeveloperProfile(
                login = json.optString("login"),
                name = json.optString("name"),
                bio = json.optString("bio"),
                avatarUrl = json.optString("avatar_url"),
                htmlUrl = json.optString("html_url"),
                followers = json.optInt("followers"),
                following = json.optInt("following"),
                publicRepos = json.optInt("public_repos"),
                location = json.optString("location"),
                blog = json.optString("blog"),
            )
        }.getOrNull()
    }

    private fun get(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 20_000
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", "MB-Account")
        return connection.inputStream.bufferedReader().use { it.readText() }
    }

    private fun isNewer(candidate: String, current: String): Boolean {
        val a = candidate.split('.').map { it.toIntOrNull() ?: 0 }
        val b = current.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
