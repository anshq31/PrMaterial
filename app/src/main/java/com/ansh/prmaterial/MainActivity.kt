package com.ansh.prmaterial

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.ansh.prmaterial.notifications.NotificationCenter
import com.ansh.prmaterial.notifications.NotificationPoller
import com.ansh.prmaterial.ui.navigation.PushDestination
import dagger.hilt.android.AndroidEntryPoint
import com.ansh.prmaterial.ui.navigation.PrMaterialApp
import com.ansh.prmaterial.ui.theme.PrMaterialTheme
import com.google.firebase.auth.FirebaseAuth

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private var pushDestination by mutableStateOf<PushDestination?>(null)
    private val permissionRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    private val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        val userId = firebaseAuth.currentUser?.uid
        if (userId == null) {
            NotificationCenter.stop()
            NotificationPoller.cancel(this)
        } else {
            requestNotificationPermission()
            NotificationCenter.start(this, userId)
            NotificationPoller.schedule(this, userId)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pushDestination = readPushDestination(intent)
        enableEdgeToEdge()
        setContent {
            PrMaterialTheme {
                PrMaterialApp(pushDestination) { pushDestination = null }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        FirebaseAuth.getInstance().addAuthStateListener(authListener)
    }

    override fun onStop() {
        FirebaseAuth.getInstance().removeAuthStateListener(authListener)
        NotificationCenter.stop()
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pushDestination = readPushDestination(intent)
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        val preferences = getSharedPreferences("notification_permissions", MODE_PRIVATE)
        if (!preferences.getBoolean("requested", false)) {
            preferences.edit().putBoolean("requested", true).apply()
            permissionRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun readPushDestination(intent: Intent?): PushDestination? {
        val groupId = intent?.getStringExtra("push_group_id")?.takeIf(String::isNotBlank) ?: return null
        return PushDestination(
            groupId = groupId,
            type = intent.getStringExtra("push_type").orEmpty(),
            requestId = intent.getStringExtra("push_request_id")?.takeIf(String::isNotBlank)
        )
    }
}

