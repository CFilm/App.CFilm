package com.cfilm.app.ui.utils

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import java.util.UUID

object SupportUserUtils {
    fun getSupportUserId(context: Context): String {
        val auth = FirebaseAuth.getInstance()
        val user = auth.currentUser
        if (user != null && !user.isAnonymous && !user.email.isNullOrBlank()) {
            return user.uid
        }

        if (user != null && user.isAnonymous) {
            return user.uid
        }

        val prefs = context.getSharedPreferences("cfilm_support_prefs", Context.MODE_PRIVATE)
        var localId = prefs.getString("local_guest_uid", null)
        if (localId.isNullOrBlank()) {
            localId = "guest_" + UUID.randomUUID().toString()
            prefs.edit().putString("local_guest_uid", localId).apply()
        }
        return localId
    }
}
