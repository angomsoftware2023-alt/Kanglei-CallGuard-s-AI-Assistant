package com.example

import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.service.CallControlHelper
import com.example.ui.screens.DialerScreen
import com.example.ui.theme.CallGuardTheme

/**
 * Exported Activity handling Intent.ACTION_DIAL (with and without tel: scheme) so CallGuard
 * qualifies for RoleManager.ROLE_DIALER on Android 10–16.
 */
class DialerActivity : ComponentActivity() {

    private var initialNumber by mutableStateOf("")
    private var isDefaultDialer by mutableStateOf(false)

    private val roleLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        isDefaultDialer = CallControlHelper.isDefaultDialer(this)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableLockScreenFlags()
        enableEdgeToEdge()
        parseDialIntent(intent)
        isDefaultDialer = CallControlHelper.isDefaultDialer(this)

        setContent {
            CallGuardTheme {
                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    topBar = {
                        TopAppBar(
                            title = { Text("Phone Dialer") },
                            navigationIcon = {
                                IconButton(onClick = { finish() }) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Back"
                                    )
                                }
                            }
                        )
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        DialerScreen(
                            initialNumber = initialNumber,
                            isDefaultDialer = isDefaultDialer,
                            onPlaceCall = { number ->
                                CallControlHelper.placeOutgoingCall(this@DialerActivity, number)
                            },
                            onRequestDefaultDialer = {
                                CallControlHelper.createRequestDialerRoleIntent(this@DialerActivity)?.let {
                                    roleLauncher.launch(it)
                                }
                            },
                            onOpenDefaultAppsSettings = {
                                roleLauncher.launch(CallControlHelper.createDefaultAppsSettingsIntent())
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseDialIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        isDefaultDialer = CallControlHelper.isDefaultDialer(this)
    }

    private fun parseDialIntent(intent: Intent?) {
        val data = intent?.data
        if (data != null && data.scheme.equals("tel", ignoreCase = true)) {
            initialNumber = data.schemeSpecificPart.orEmpty()
        }
    }

    @Suppress("DEPRECATION")
    private fun enableLockScreenFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }
}
