package com.example.peliselprimazo.shared.services

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

actual class PlatformAdManager {
    actual val isRewardedVideoReady: StateFlow<Boolean> = MutableStateFlow(true)
    actual val isVip: StateFlow<Boolean> = MutableStateFlow(false)

    actual fun initialize() {
        // Stub / SDK nativo para iOS/macOS
    }

    actual fun showRewardedVideo(onReward: () -> Unit, onError: () -> Unit) {
        onReward()
    }
}
