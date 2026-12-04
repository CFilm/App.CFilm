package com.example.peliselprimazo.data

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.util.Log
import com.example.peliselprimazo.BuildConfig
import com.example.peliselprimazo.domain.model.ContentType
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.ironsource.mediationsdk.IronSource
import com.ironsource.mediationsdk.logger.IronSourceError
import com.ironsource.mediationsdk.sdk.LevelPlayRewardedVideoListener
import com.ironsource.mediationsdk.adunit.adapter.utility.AdInfo
import com.ironsource.mediationsdk.model.Placement
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.*
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AdsManager @Inject constructor() {
    private val tag = "AdsManager"

    private val _isRewardedVideoReady = MutableStateFlow(false)
    val isRewardedVideoReady = _isRewardedVideoReady.asStateFlow()

    private val _isVip = MutableStateFlow(false)
    val isVip = _isVip.asStateFlow()

    private var vipDocListenerRegistration: ListenerRegistration? = null
    private var vipQueryListenerRegistration: ListenerRegistration? = null

    var isAdCurrentlyShowing = false
        private set

    private var onRewardCallback: (() -> Unit)? = null

    fun init(activity: Activity) {
        val appKey = BuildConfig.IRONSOURCE_APP_KEY.ifEmpty { 
            Log.w(tag, "⚠️ ADVERTENCIA: IRONSOURCE_APP_KEY está vacío en secrets.properties. Usando llave de prueba.")
            "2852f0ccd" 
        }
        
        val prefs = activity.getSharedPreferences("ads_prefs", Context.MODE_PRIVATE)
        var userId = prefs.getString("user_id_ads", null)
        if (userId == null) {
            userId = "user_" + UUID.randomUUID().toString().replace("-", "").take(8)
            prefs.edit().putString("user_id_ads", userId).apply()
        }
        
        IronSource.setUserId(userId)
        IronSource.setConsent(true)
        IronSource.shouldTrackNetworkState(activity, true)

        IronSource.setLevelPlayRewardedVideoListener(object : LevelPlayRewardedVideoListener {
            override fun onAdAvailable(adInfo: AdInfo) {
                Log.d(tag, "Subasta terminada: Ganó ${adInfo.adNetwork}")
                _isRewardedVideoReady.value = true
            }
            override fun onAdUnavailable() { 
                _isRewardedVideoReady.value = false 
            }
            override fun onAdOpened(adInfo: AdInfo) {
                isAdCurrentlyShowing = true
            }
            override fun onAdClosed(adInfo: AdInfo) {
                isAdCurrentlyShowing = false
                onRewardCallback = null
            }
            override fun onAdRewarded(placement: Placement, adInfo: AdInfo) {
                isAdCurrentlyShowing = false
                onRewardCallback?.invoke()
                onRewardCallback = null
            }
            override fun onAdShowFailed(error: IronSourceError, adInfo: AdInfo) {
                isAdCurrentlyShowing = false
                onRewardCallback?.invoke()
                onRewardCallback = null
            }
            override fun onAdClicked(placement: Placement, adInfo: AdInfo) {}
        })

        IronSource.init(activity, appKey, IronSource.AD_UNIT.REWARDED_VIDEO)

        // Escuchar cambios de estado de autenticación (Login/Registro/Logout) para actualizar VIP de inmediato en vivo
        FirebaseAuth.getInstance().addAuthStateListener { auth ->
            val user = auth.currentUser
            val email = user?.email?.trim() ?: ""
            val uid = user?.uid ?: ""
            refreshVipStatusForEmail(activity.applicationContext, email, uid)
        }

        // Bucle periódico en primer plano (cada 8 segundos) para verificar estatus VIP en vivo sin cerrar la app
        CoroutineScope(Dispatchers.IO).launch {
            while (isActive) {
                delay(8000)
                try {
                    val user = FirebaseAuth.getInstance().currentUser
                    val email = user?.email?.trim() ?: ""
                    val uid = user?.uid ?: ""
                    if (email.isNotBlank() || uid.isNotBlank()) {
                        refreshVipStatusForEmail(activity.applicationContext, email, uid)
                    }
                } catch (e: Exception) {
                    Log.e(tag, "Error en comprobación periódica VIP: ${e.message}")
                }
            }
        }

        // Escuchar en tiempo real cambios de estatus VIP para el usuario actual
        startRealtimeVipListener(activity)

        // Configurar propiedad de usuario (Mobile vs Android TV) para Firebase Analytics
        try {
            val firebaseAnalytics = FirebaseAnalytics.getInstance(activity)
            val uiModeManager = activity.getSystemService(Context.UI_MODE_SERVICE) as? android.app.UiModeManager
            val isTv = uiModeManager?.currentModeType == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION
            val deviceType = if (isTv) "android_tv" else "mobile"
            firebaseAnalytics.setUserProperty("device_type", deviceType)

            // Registrar Listener de Ingresos por Impresión (LevelPlay / IronSource)
            IronSource.addImpressionDataListener(object : com.ironsource.mediationsdk.impressionData.ImpressionDataListener {
                override fun onImpressionSuccess(impressionData: com.ironsource.mediationsdk.impressionData.ImpressionData?) {
                    val revenue = impressionData?.revenue ?: return
                    if (revenue <= 0.0) return

                    val params = Bundle().apply {
                        putString(FirebaseAnalytics.Param.AD_PLATFORM, "LevelPlay")
                        putString(FirebaseAnalytics.Param.AD_SOURCE, impressionData.adNetwork ?: "unknown")
                        putString(FirebaseAnalytics.Param.AD_FORMAT, impressionData.adFormat ?: "unknown")
                        putString(FirebaseAnalytics.Param.AD_UNIT_NAME, impressionData.instanceName ?: "default")
                        putString(FirebaseAnalytics.Param.CURRENCY, "USD")
                        putDouble(FirebaseAnalytics.Param.VALUE, revenue)
                    }

                    firebaseAnalytics.logEvent(FirebaseAnalytics.Event.AD_IMPRESSION, params)
                    Log.d(tag, "Ad Impression recorded: source=${impressionData.adNetwork}, revenue=$revenue")
                }
            })
        } catch (e: Exception) {
            Log.e(tag, "Error setting up LevelPlay impression listener: ${e.message}", e)
        }
    }

    fun startRealtimeVipListener(context: Context) {
        val user = FirebaseAuth.getInstance().currentUser
        val prefs = context.getSharedPreferences("cfilm_local_user_storage", Context.MODE_PRIVATE)
        val cachedEmail = prefs.getString("cached_vip_email", "")?.trim() ?: ""
        val email = (user?.email?.trim() ?: "").ifBlank { cachedEmail }
        val uid = user?.uid ?: ""
        refreshVipStatusForEmail(context, email, uid)
    }

    fun refreshVipStatusForEmail(context: Context, rawEmail: String, uid: String = "") {
        vipDocListenerRegistration?.remove()
        vipDocListenerRegistration = null
        vipQueryListenerRegistration?.remove()
        vipQueryListenerRegistration = null

        val prefs1 = context.getSharedPreferences("cfilm_local_user_storage", Context.MODE_PRIVATE)
        val prefs2 = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

        val cachedEmail = prefs1.getString("cached_vip_email", "")?.trim() ?: ""
        val cleanEmail = rawEmail.trim().lowercase().ifBlank { cachedEmail.lowercase() }

        Log.d(tag, "🔍 Verificando Estatus VIP en Firestore para: '$cleanEmail' (Original: '$rawEmail', UID: '$uid')")

        if (cleanEmail.isBlank() && uid.isBlank()) {
            _isVip.value = false
            prefs1.edit().putBoolean("is_user_vip", false).putLong("vip_expires_at", 0L).apply()
            prefs2.edit().putBoolean("is_user_vip", false).putLong("vip_expires_at", 0L).apply()
            return
        }

        val isAdmin = cleanEmail == "alejandropalma058@gmail.com" || cleanEmail == "soporte.cfilm@gmail.com"
        if (isAdmin) {
            _isVip.value = true
            prefs1.edit().putString("cached_vip_email", cleanEmail).putBoolean("is_user_vip", true).putLong("vip_expires_at", System.currentTimeMillis() + 315360000000L).apply()
            prefs2.edit().putString("cached_vip_email", cleanEmail).putBoolean("is_user_vip", true).putLong("vip_expires_at", System.currentTimeMillis() + 315360000000L).apply()
            return
        }

        // 1. Consulta directa inmediata (.get()) para activación instantánea
        if (cleanEmail.isNotBlank()) {
            FirebaseFirestore.getInstance().collection("vip_users").document(cleanEmail).get()
                .addOnSuccessListener { doc ->
                    if (doc != null && doc.exists()) {
                        Log.d(tag, "✅ Consulta directa por Document ID encontró VIP para: $cleanEmail")
                        processVipDocument(context, cleanEmail, doc)
                    } else {
                        // Búsqueda por campo `email` si usaron ID automático
                        FirebaseFirestore.getInstance().collection("vip_users").whereEqualTo("email", cleanEmail).get()
                            .addOnSuccessListener { querySnap ->
                                if (querySnap != null && !querySnap.isEmpty) {
                                    Log.d(tag, "✅ Consulta directa por campo `email` encontró VIP para: $cleanEmail")
                                    processVipDocument(context, cleanEmail, querySnap.documents.first())
                                } else if (rawEmail.isNotBlank() && rawEmail != cleanEmail) {
                                    FirebaseFirestore.getInstance().collection("vip_users").whereEqualTo("email", rawEmail).get()
                                        .addOnSuccessListener { rawSnap ->
                                            if (rawSnap != null && !rawSnap.isEmpty) {
                                                Log.d(tag, "✅ Consulta directa por `email` (raw) encontró VIP para: $rawEmail")
                                                processVipDocument(context, cleanEmail, rawSnap.documents.first())
                                            }
                                        }
                                }
                            }
                    }
                }
                .addOnFailureListener { e ->
                    Log.e(tag, "⚠️ Error de permisos o red en GET VIP para $cleanEmail: ${e.message}", e)
                }
        }

        // 2. Listener en Tiempo Real para cambios continuos en la base de datos
        val docRef = if (cleanEmail.isNotBlank()) {
            FirebaseFirestore.getInstance().collection("vip_users").document(cleanEmail)
        } else {
            FirebaseFirestore.getInstance().collection("vip_users").document(uid)
        }

        vipDocListenerRegistration = docRef.addSnapshotListener { snapshot, error ->
            if (error != null) {
                Log.e(tag, "⚠️ Error en listener Firestore VIP para $cleanEmail: ${error.message} (Verificar pestaña 'Reglas' en Firebase Console)", error)
            }
            if (error == null && snapshot != null && snapshot.exists()) {
                Log.d(tag, "⚡ Evento en tiempo real actualiza VIP para $cleanEmail")
                processVipDocument(context, cleanEmail, snapshot)
            } else {
                if (cleanEmail.isNotBlank()) {
                    listenVipByQuery(context, cleanEmail, rawEmail)
                } else {
                    applyNonVipState(context, prefs1, prefs2)
                }
            }
        }
    }

    private fun listenVipByQuery(context: Context, cleanEmail: String, rawEmail: String) {
        if (vipQueryListenerRegistration != null) return

        vipQueryListenerRegistration = FirebaseFirestore.getInstance()
            .collection("vip_users")
            .whereEqualTo("email", cleanEmail)
            .addSnapshotListener { querySnapshot, error ->
                if (error != null) {
                    Log.e(tag, "⚠️ Error de permisos en listener de consulta VIP para $cleanEmail: ${error.message}", error)
                }
                if (error == null && querySnapshot != null && !querySnapshot.isEmpty) {
                    val doc = querySnapshot.documents.firstOrNull()
                    processVipDocument(context, cleanEmail, doc)
                } else {
                    if (rawEmail.isNotBlank() && rawEmail != cleanEmail) {
                        FirebaseFirestore.getInstance()
                            .collection("vip_users")
                            .whereEqualTo("email", rawEmail)
                            .get()
                            .addOnSuccessListener { rawSnap ->
                                if (rawSnap != null && !rawSnap.isEmpty) {
                                    processVipDocument(context, cleanEmail, rawSnap.documents.first())
                                } else {
                                    applyNonVipState(context, context.getSharedPreferences("cfilm_local_user_storage", Context.MODE_PRIVATE), context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE))
                                }
                            }
                    } else {
                        applyNonVipState(context, context.getSharedPreferences("cfilm_local_user_storage", Context.MODE_PRIVATE), context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE))
                    }
                }
            }
    }

    private fun processVipDocument(context: Context, email: String, snapshotDoc: DocumentSnapshot?) {
        if (snapshotDoc == null || !snapshotDoc.exists()) return

        val prefs1 = context.getSharedPreferences("cfilm_local_user_storage", Context.MODE_PRIVATE)
        val prefs2 = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

        val wasVip = prefs1.getBoolean("is_user_vip", false)
        val now = System.currentTimeMillis()
        val twoDaysMs = 2 * 24 * 60 * 60 * 1000L

        val rawExpires = snapshotDoc.get("expiresAt")
            ?: snapshotDoc.get("expires")
            ?: snapshotDoc.get("expirationDate")
            ?: snapshotDoc.get("fechaExpiracion")

        val expiresAt = when (rawExpires) {
            is com.google.firebase.Timestamp -> rawExpires.toDate().time
            is Number -> rawExpires.toLong()
            is String -> {
                try { rawExpires.toLong() } catch (_: Exception) { 0L }
            }
            else -> 0L
        }

        val active = if (expiresAt > 0L) expiresAt > now else true

        prefs1.edit()
            .putString("cached_vip_email", email)
            .putBoolean("is_user_vip", active)
            .putLong("vip_expires_at", if (active && expiresAt > 0L) expiresAt else if (active) now + 315360000000L else 0L)
            .apply()

        prefs2.edit()
            .putString("cached_vip_email", email)
            .putBoolean("is_user_vip", active)
            .putLong("vip_expires_at", if (active && expiresAt > 0L) expiresAt else if (active) now + 315360000000L else 0L)
            .apply()

        _isVip.value = active
        Log.d(tag, "⭐ Estatus VIP activado exitosamente en vivo para $email (expiresAt=$expiresAt)")

        if (!wasVip && active) {
            showVipNotification(
                context = context,
                title = "🎉 ¡Tu Suscripción VIP ha sido activada!",
                message = "Disfruta de todo el contenido sin anuncios, descargas directas y solicita cualquier película, serie o anime que quieras en el chat.",
                notificationId = 777
            )
        } else if (active && expiresAt > 0L && (expiresAt - now) in 1..twoDaysMs) {
            val lastWarn = prefs1.getLong("vip_warned_at", 0L)
            if (now - lastWarn > 24 * 60 * 60 * 1000L) {
                prefs1.edit().putLong("vip_warned_at", now).apply()
                showVipNotification(
                    context = context,
                    title = "⚠️ Tu suscripción VIP está a punto de vencer",
                    message = "Renueva hoy mismo tu plan en el chat de soporte para seguir disfrutando sin anuncios y con descargas directas.",
                    notificationId = 778
                )
            }
        }
    }

    private fun applyNonVipState(context: Context, prefs1: android.content.SharedPreferences, prefs2: android.content.SharedPreferences) {
        val wasVip = prefs1.getBoolean("is_user_vip", false)
        prefs1.edit().putBoolean("is_user_vip", false).putLong("vip_expires_at", 0L).apply()
        prefs2.edit().putBoolean("is_user_vip", false).putLong("vip_expires_at", 0L).apply()
        _isVip.value = false

        if (wasVip) {
            showVipNotification(
                context = context,
                title = "⌛ Tu suscripción VIP ha finalizado",
                message = "Tu cuenta ha vuelto al plan gratuito. Contacta a soporte en el chat para renovar tu acceso VIP.",
                notificationId = 779
            )
        }
    }

    private fun showVipNotification(context: Context, title: String, message: String, notificationId: Int) {
        try {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            val channelId = "vip_activation_channel"

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                val channel = android.app.NotificationChannel(
                    channelId,
                    "Suscripción CFilm VIP",
                    android.app.NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notificaciones del ciclo de vida VIP"
                    enableVibration(true)
                }
                notificationManager.createNotificationChannel(channel)
            }

            val intent = android.content.Intent(context, com.example.peliselprimazo.MainActivity::class.java).apply {
                flags = android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP
            }

            val pendingIntent = android.app.PendingIntent.getActivity(
                context,
                notificationId,
                intent,
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
            )

            val appLogo = android.graphics.BitmapFactory.decodeResource(context.resources, com.example.peliselprimazo.R.mipmap.ic_launcher)

            val builder = androidx.core.app.NotificationCompat.Builder(context, channelId)
                .setSmallIcon(com.example.peliselprimazo.R.drawable.ic_notification)
                .setLargeIcon(appLogo)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(androidx.core.app.NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setDefaults(androidx.core.app.NotificationCompat.DEFAULT_ALL)

            notificationManager.notify(notificationId, builder.build())
        } catch (e: Exception) {
            Log.e(tag, "Error showing VIP notification: ${e.message}")
        }
    }

    fun showRewardedVideo(activity: Activity, placementName: String? = null, onReward: () -> Unit) {
        val uiModeManager = activity.getSystemService(Context.UI_MODE_SERVICE) as? android.app.UiModeManager
        val isTv = uiModeManager?.currentModeType == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION ||
                 activity.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)

        if (isTv) {
            Log.d(tag, "📺 Dispositivo de TV detectado: Omitiendo anuncio táctil de red publicitaria móvil para evitar bloqueos de D-Pad.")
            onReward()
            return
        }

        val auth = FirebaseAuth.getInstance()
        val user = auth.currentUser
        val email = user?.email?.trim()?.lowercase() ?: ""

        val isAdmin = email == "alejandropalma058@gmail.com" || email == "soporte.cfilm@gmail.com"

        val prefs1 = activity.getSharedPreferences("cfilm_local_user_storage", Context.MODE_PRIVATE)
        val prefs2 = activity.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

        val cachedVip1 = prefs1.getBoolean("is_user_vip", false)
        val vipExpires1 = prefs1.getLong("vip_expires_at", 0L)
        val isLocallyVip1 = cachedVip1 && (vipExpires1 == 0L || vipExpires1 > System.currentTimeMillis())

        val cachedVip2 = prefs2.getBoolean("is_user_vip", false)
        val vipExpires2 = prefs2.getLong("vip_expires_at", 0L)
        val isLocallyVip2 = cachedVip2 && (vipExpires2 == 0L || vipExpires2 > System.currentTimeMillis())

        if (isAdmin || isLocallyVip1 || isLocallyVip2 || _isVip.value) {
            Log.d(tag, "⭐ Usuario VIP o Admin detectado ($email): Omitiendo anuncios automáticamente.")
            onReward()
            return
        }

        this.onRewardCallback = onReward
        Log.d(tag, "🎬 Solicitando anuncio recompensado. Placement exacto: '${placementName ?: "Default (Rewarded_Android)"}'")
        
        if (IronSource.isRewardedVideoAvailable()) {
            Log.d(tag, "✅ Anuncio disponible. Mostrando placement: '${placementName ?: "Default"}'")
            isAdCurrentlyShowing = true
            if (!placementName.isNullOrBlank()) {
                IronSource.showRewardedVideo(placementName)
            } else {
                IronSource.showRewardedVideo()
            }
        } else {
            Log.d(tag, "⚠️ Anuncio no disponible de inmediato para placement: '${placementName ?: "Default"}'. Intentando cargar...")
            try {
                android.widget.Toast.makeText(activity, "Cargando anuncio publicitario...", android.widget.Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {}

            IronSource.loadRewardedVideo()

            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                kotlinx.coroutines.delay(1800)
                if (IronSource.isRewardedVideoAvailable()) {
                    Log.d(tag, "✅ Anuncio disponible tras reintento. Mostrando placement: '${placementName ?: "Default"}'")
                    isAdCurrentlyShowing = true
                    if (!placementName.isNullOrBlank()) {
                        IronSource.showRewardedVideo(placementName)
                    } else {
                        IronSource.showRewardedVideo()
                    }
                } else {
                    Log.w(tag, "❌ Anuncio no disponible tras reintento para placement: '${placementName ?: "Default"}'.")
                    onReward()
                }
            }
        }
    }

    private var rotationCounter = 0

    fun showRewardedVideoForContent(activity: Activity, contentType: ContentType?, onReward: () -> Unit) {
        val placementName = when (contentType) {
            ContentType.MOVIE -> null
            ContentType.TV, ContentType.ANIME -> {
                rotationCounter++
                if (rotationCounter % 2 == 0) "Anime_CFilm" else "Series_CFilm"
            }
            else -> null
        }
        showRewardedVideo(activity, placementName, onReward)
    }

    fun getPlayerAdUrl(): String? = null
    fun launchTestSuite(activity: Activity) = IronSource.launchTestSuite(activity)
    fun onResume(activity: Activity) = IronSource.onResume(activity)
    fun onPause(activity: Activity) = IronSource.onPause(activity)
}
