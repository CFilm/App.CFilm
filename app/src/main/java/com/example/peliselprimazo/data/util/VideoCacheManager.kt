package com.cfilm.app.data.util

import android.content.Context
import android.util.Log

object VideoCacheManager {
    fun clearVideoCache(context: Context) {
        try {
            val cacheDir = context.cacheDir
            cacheDir.listFiles()?.forEach { file ->
                if (file.name.contains("exo", ignoreCase = true) || file.name.contains("video", ignoreCase = true)) {
                    file.deleteRecursively()
                }
            }
        } catch (e: Exception) {
            Log.e("VideoCacheManager", "Error clearing video cache: ${e.message}")
        }
    }
}
