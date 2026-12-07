package com.example.peliselprimazo.shared.services

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

actual class PlatformAdManager(private val context: Context) {
    private val _isRewardedVideoReady = MutableStateFlow(false)
    actual val isRewardedVideoReady: StateFlow<Boolean> = _isRewardedVideoReady.asStateFlow()

    private val _isVip = MutableStateFlow(false)
    actual val isVip: StateFlow<Boolean> = _isVip.asStateFlow()

    actual fun initialize() {
        // En Android se inicializa el SDK nativo de anuncios (IronSource/MyBid)
    }

    actual fun showRewardedVideo(onReward: () -> Unit, onError: () -> Unit) {
        onReward()
    }
}
