package com.cfilm.app.data

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UpdateManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    private var downloadId: Long = -1

    private val _downloadProgress = MutableStateFlow(0f)
    val downloadProgress = _downloadProgress.asStateFlow()

    private val _isDownloading = MutableStateFlow(false)
    val isDownloading = _isDownloading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    fun clearError() {
        _error.value = null
    }

    fun downloadAndInstall(url: String, fileName: String = "CFilm_Update.apk") {
        val file = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), fileName)
        if (file.exists()) {
            file.delete()
        }

        try {
            val request = DownloadManager.Request(Uri.parse(url))
                .setTitle("Actualización CFilm")
                .setDescription("Descargando e instalando nueva versión...")
                .addRequestHeader("User-Agent", "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
                .addRequestHeader("Accept", "*/*")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(true)

            downloadId = downloadManager.enqueue(request)
            _isDownloading.value = true
            _downloadProgress.value = 0f
            _error.value = null

            trackProgress(file, url)

            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
                    if (id == downloadId) {
                        checkDownloadStatus(file, url)
                        try {
                            context.unregisterReceiver(this)
                        } catch (_: Exception) {}
                    }
                }
            }

            val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(receiver, filter)
            }
        } catch (e: Exception) {
            Log.e("UpdateManager", "DownloadManager failed, using direct fallback: ${e.message}")
            downloadDirectlyWithFallback(url, file)
        }
    }

    private fun checkDownloadStatus(file: File, originalUrl: String) {
        val query = DownloadManager.Query().setFilterById(downloadId)
        val cursor = downloadManager.query(query)
        if (cursor != null && cursor.moveToFirst()) {
            val statusIndex = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
            val status = if (statusIndex != -1) cursor.getInt(statusIndex) else -1
            if (status == DownloadManager.STATUS_SUCCESSFUL) {
                _downloadProgress.value = 1f
                _isDownloading.value = false
                cursor.close()
                installApk(file)
                return
            } else if (status == DownloadManager.STATUS_FAILED) {
                cursor.close()
                Log.w("UpdateManager", "DownloadManager failed status, using direct fallback...")
                downloadDirectlyWithFallback(originalUrl, file)
                return
            }
        }
        cursor?.close()
        if (file.exists() && file.length() > 0) {
            _downloadProgress.value = 1f
            _isDownloading.value = false
            installApk(file)
        } else {
            downloadDirectlyWithFallback(originalUrl, file)
        }
    }

    private fun trackProgress(file: File, originalUrl: String) {
        CoroutineScope(Dispatchers.IO).launch {
            var attempts = 0
            while (_isDownloading.value && attempts < 100) {
                attempts++
                val query = DownloadManager.Query().setFilterById(downloadId)
                val cursor = downloadManager.query(query)
                if (cursor != null && cursor.moveToFirst()) {
                    val statusIndex = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                    val status = if (statusIndex != -1) cursor.getInt(statusIndex) else -1

                    if (status == DownloadManager.STATUS_SUCCESSFUL) {
                        _downloadProgress.value = 1f
                        _isDownloading.value = false
                        cursor.close()
                        withContext(Dispatchers.Main) { installApk(file) }
                        break
                    } else if (status == DownloadManager.STATUS_FAILED) {
                        cursor.close()
                        downloadDirectlyWithFallback(originalUrl, file)
                        break
                    }

                    val downloadedIndex = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                    val totalIndex = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                    
                    if (downloadedIndex != -1 && totalIndex != -1) {
                        val bytesDownloaded = cursor.getInt(downloadedIndex)
                        val bytesTotal = cursor.getInt(totalIndex)
                        
                        if (bytesTotal > 0) {
                            val progress = (bytesDownloaded.toFloat() / bytesTotal.toFloat()).coerceIn(0f, 1f)
                            _downloadProgress.value = progress
                        }
                    }
                }
                cursor?.close()
                delay(400)
            }
        }
    }

    private fun downloadDirectlyWithFallback(url: String, file: File) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                var currentUrl = url
                var connection: HttpURLConnection
                var redirects = 0

                while (true) {
                    val u = URL(currentUrl)
                    connection = u.openConnection() as HttpURLConnection
                    connection.instanceFollowRedirects = true
                    connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
                    connection.setRequestProperty("Accept", "*/*")
                    connection.connectTimeout = 15000
                    connection.readTimeout = 15000

                    val status = connection.responseCode
                    if (status == HttpURLConnection.HTTP_MOVED_TEMP ||
                        status == HttpURLConnection.HTTP_MOVED_PERM ||
                        status == 307 || status == 308) {
                        val newUrl = connection.getHeaderField("Location")
                        if (!newUrl.isNullOrBlank() && redirects < 5) {
                            currentUrl = newUrl
                            redirects++
                            continue
                        }
                    }
                    break
                }

                val totalLength = connection.contentLength
                val input = connection.inputStream
                val output = file.outputStream()

                val data = ByteArray(4096)
                var total: Long = 0
                var count: Int

                _isDownloading.value = true

                while (input.read(data).also { count = it } != -1) {
                    total += count.toLong()
                    if (totalLength > 0) {
                        _downloadProgress.value = (total.toFloat() / totalLength.toFloat()).coerceIn(0f, 1f)
                    }
                    output.write(data, 0, count)
                }

                output.flush()
                output.close()
                input.close()

                _downloadProgress.value = 1f
                _isDownloading.value = false
                _error.value = null

                withContext(Dispatchers.Main) {
                    installApk(file)
                }
            } catch (e: Exception) {
                Log.e("UpdateManager", "Fallback direct download error: ${e.message}", e)
                _isDownloading.value = false
                withContext(Dispatchers.Main) {
                    try {
                        val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        context.startActivity(browserIntent)
                    } catch (_: Exception) {
                        _error.value = "Error al descargar la actualización: ${e.message}"
                    }
                }
            }
        }
    }

    private var pendingInstallFile: File? = null

    fun checkAndInstallPending() {
        val file = pendingInstallFile ?: return
        if (file.exists()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (context.packageManager.canRequestPackageInstalls()) {
                    pendingInstallFile = null
                    installApk(file)
                }
            } else {
                pendingInstallFile = null
                installApk(file)
            }
        }
    }

    fun installApk(file: File) {
        if (!file.exists()) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!context.packageManager.canRequestPackageInstalls()) {
                pendingInstallFile = file
                val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                    data = Uri.parse("package:${context.packageName}")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
                return
            }
        }

        pendingInstallFile = null
        try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e("UpdateManager", "Error executing install intent: ${e.message}", e)
        }
    }
}
