package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.ContactsContract
import android.provider.Settings
import android.telecom.TelecomManager
import android.telephony.PhoneNumberUtils
import androidx.core.content.ContextCompat
import com.example.data.CallDebugLogger

data class ContactLookupResult(
    val isSavedContact: Boolean,
    val displayName: String? = null,
    val note: String = ""
)

/**
 * Live Android OS readiness checks, contact matching, outgoing call placement via
 * TelecomManager.placeCall(), special-access settings intents, and speakerphone fallback.
 */
object CallControlHelper {
    private const val TAG = "CallControlHelper"

    fun isDefaultDialer(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java)
            rm?.isRoleHeld(RoleManager.ROLE_DIALER) == true
        } else {
            val tm = context.getSystemService(TelecomManager::class.java)
            tm?.defaultDialerPackage == context.packageName
        }
    }

    fun isCallScreeningRoleHeld(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java)
            rm?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
        } else {
            true
        }
    }

    fun hasPermission(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            permission
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasReadPhoneStatePermission(context: Context): Boolean =
        hasPermission(context, Manifest.permission.READ_PHONE_STATE)

    fun hasReadCallLogPermission(context: Context): Boolean =
        hasPermission(context, Manifest.permission.READ_CALL_LOG)

    fun hasCallPhonePermission(context: Context): Boolean =
        hasPermission(context, Manifest.permission.CALL_PHONE)

    fun hasAnswerCallsPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            hasPermission(context, Manifest.permission.ANSWER_PHONE_CALLS)
        } else {
            true
        }
    }

    fun hasMicPermission(context: Context): Boolean =
        hasPermission(context, Manifest.permission.RECORD_AUDIO)

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            hasPermission(context, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }
    }

    fun hasContactsPermission(context: Context): Boolean =
        hasPermission(context, Manifest.permission.READ_CONTACTS)

    fun canUseFullScreenIntent(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm?.canUseFullScreenIntent() == true
        } else {
            true
        }
    }

    fun canDrawOverlays(context: Context): Boolean {
        return Settings.canDrawOverlays(context)
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(PowerManager::class.java) ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun createRequestDialerRoleIntent(context: Context): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_DIALER)) {
                rm.createRequestRoleIntent(RoleManager.ROLE_DIALER)
            } else {
                null
            }
        } else {
            @Suppress("DEPRECATION")
            Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
                putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, context.packageName)
            }
        }
    }

    fun createRequestScreeningRoleIntent(context: Context): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
                rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
            } else {
                null
            }
        } else {
            null
        }
    }

    fun createFullScreenIntentSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(
                Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                Uri.fromParts("package", context.packageName, null)
            )
        } else {
            createAppInfoIntent(context)
        }
    }

    fun createOverlaySettingsIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.fromParts("package", context.packageName, null)
        )
    }

    @SuppressLint("BatteryLife")
    fun createBatteryOptimizationIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.fromParts("package", context.packageName, null)
        )
    }

    fun createAppInfoIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        )
    }

    fun createDefaultAppsSettingsIntent(): Intent {
        return Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
    }

    /**
     * Safely looks up whether [rawNumber] belongs to a saved contact. Never throws on missing
     * READ_CONTACTS permission, private/empty caller ID, or database exceptions.
     */
    fun lookupContact(context: Context, rawNumber: String?): ContactLookupResult {
        val number = rawNumber?.trim().orEmpty()
        if (number.isEmpty() || number.equals("Private / Hidden Number", ignoreCase = true)) {
            return ContactLookupResult(isSavedContact = false, note = "empty/hidden number")
        }
        if (!hasContactsPermission(context)) {
            return ContactLookupResult(isSavedContact = false, note = "READ_CONTACTS not granted")
        }
        val normalizedLast10 = normalizeLastDigits(number, 10)
        return try {
            val lookupUri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(number)
            )
            val projection = arrayOf(
                ContactsContract.PhoneLookup._ID,
                ContactsContract.PhoneLookup.DISPLAY_NAME,
                ContactsContract.PhoneLookup.NUMBER
            )
            context.contentResolver.query(lookupUri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(ContactsContract.PhoneLookup.DISPLAY_NAME)
                    val displayName = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                    return ContactLookupResult(
                        isSavedContact = true,
                        displayName = displayName?.takeIf { it.isNotBlank() },
                        note = "matched via PhoneLookup"
                    )
                }
            }

            // Secondary comparison fallback for international formatting differences
            if (normalizedLast10.length >= 7) {
                context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    arrayOf(
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        ContactsContract.CommonDataKinds.Phone.NUMBER
                    ),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                    val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    while (cursor.moveToNext()) {
                        val saved = if (numIdx >= 0) cursor.getString(numIdx).orEmpty() else ""
                        val matches = try {
                            PhoneNumberUtils.compare(number, saved)
                        } catch (_: Exception) {
                            false
                        } || (normalizeLastDigits(saved, 10).let {
                            it.length >= 7 && it == normalizedLast10
                        })
                        if (matches) {
                            val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                            return ContactLookupResult(
                                isSavedContact = true,
                                displayName = name?.takeIf { it.isNotBlank() },
                                note = "matched via fallback compare"
                            )
                        }
                    }
                }
            }
            ContactLookupResult(isSavedContact = false, note = "not found in Contacts")
        } catch (se: SecurityException) {
            CallDebugLogger.error(context, TAG, "Contacts lookup SecurityException", se)
            ContactLookupResult(isSavedContact = false, note = "SecurityException")
        } catch (e: Exception) {
            CallDebugLogger.error(context, TAG, "Contacts lookup failed", e)
            ContactLookupResult(isSavedContact = false, note = "lookup error")
        }
    }

    fun normalizeLastDigits(raw: String, maxDigits: Int = 10): String {
        val digits = raw.filter { it.isDigit() }
        return if (digits.length > maxDigits) digits.takeLast(maxDigits) else digits
    }

    /**
     * Finds the device's built-in / pre-installed Phone dialer package handling ACTION_DIAL (tel:),
     * excluding this app so outgoing calls open the native Android Phone app.
     */
    fun findBuiltInDialerPackage(context: Context): String? {
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:"))
        val matches = context.packageManager.queryIntentActivities(intent, 0)
            .mapNotNull { it.activityInfo }
            .filter { it.packageName != context.packageName && it.exported }
        if (matches.isEmpty()) return null

        val preferredPackages = listOf(
            "com.google.android.dialer",
            "com.android.dialer",
            "com.samsung.android.dialer",
            "com.oneplus.dialer",
            "com.android.contacts",
            "com.android.phone"
        )
        preferredPackages.firstOrNull { pref -> matches.any { it.packageName == pref } }
            ?.let { return it }

        val systemApp = matches.firstOrNull { info ->
            val flags = info.applicationInfo?.flags ?: 0
            (flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
        }
        return (systemApp ?: matches.first()).packageName
    }

    /**
     * Opens Android's built-in Phone app with [rawNumber] pre-filled so the user makes outgoing
     * calls in the native dialer rather than inside Kanglei CallGuard.
     */
    fun openBuiltInDialer(context: Context, rawNumber: String): Boolean {
        val cleaned = rawNumber.trim()
        val uri = if (cleaned.isNotEmpty()) Uri.fromParts("tel", cleaned, null) else Uri.parse("tel:")
        val builtInPkg = findBuiltInDialerPackage(context)
        val dialIntent = Intent(Intent.ACTION_DIAL, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (!builtInPkg.isNullOrBlank()) {
                setPackage(builtInPkg)
            }
        }
        return try {
            context.startActivity(dialIntent)
            CallDebugLogger.info(
                context,
                TAG,
                "Handed outgoing call to built-in dialer (${builtInPkg ?: "system default"}) for ${CallDebugLogger.maskNumberLast4(cleaned)}"
            )
            true
        } catch (e: Exception) {
            CallDebugLogger.warn(context, TAG, "Direct built-in dialer launch failed, trying generic ACTION_DIAL: ${e.message}")
            try {
                val fallbackIntent = Intent(Intent.ACTION_DIAL, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallbackIntent)
                true
            } catch (ex: Exception) {
                CallDebugLogger.error(context, TAG, "Unable to open built-in Phone app", ex)
                false
            }
        }
    }

    /**
     * Places outgoing calls using Android's built-in Phone app instead of CallGuard's in-app UI.
     */
    fun placeOutgoingCall(context: Context, rawNumber: String): Boolean {
        val cleaned = rawNumber.trim()
        if (cleaned.isEmpty()) return false
        return openBuiltInDialer(context, cleaned)
    }

    /**
     * Ends an active call via ActiveCallManager (InCallService Call.disconnect/reject) first,
     * falling back to TelecomManager.endCall only when no InCallService Call is bound.
     */
    @Suppress("DEPRECATION")
    fun endActiveCall(context: Context): Boolean {
        if (ActiveCallManager.getCurrentCall() != null) {
            return ActiveCallManager.rejectOrDisconnect(context, reason = "CallControlHelper.endActiveCall")
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        if (!hasAnswerCallsPermission(context)) return false
        return try {
            val tm = context.getSystemService(TelecomManager::class.java) ?: return false
            val ended = tm.endCall()
            CallDebugLogger.info(context, TAG, "Fallback TelecomManager.endCall(): $ended")
            ended
        } catch (se: SecurityException) {
            CallDebugLogger.error(context, TAG, "Fallback endCall SecurityException", se)
            false
        } catch (e: Exception) {
            CallDebugLogger.error(context, TAG, "Fallback endCall failed", e)
            false
        }
    }

    @Suppress("DEPRECATION")
    fun setSpeakerphoneEnabled(context: Context, enabled: Boolean) {
        try {
            val audioManager = context.getSystemService(AudioManager::class.java) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (enabled) {
                    val speakerDevice = audioManager.availableCommunicationDevices
                        .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    if (speakerDevice != null) {
                        val ok = audioManager.setCommunicationDevice(speakerDevice)
                        CallDebugLogger.info(context, TAG, "setCommunicationDevice(SPEAKER)=$ok")
                    }
                } else {
                    audioManager.clearCommunicationDevice()
                    CallDebugLogger.info(context, TAG, "clearCommunicationDevice()")
                }
            } else {
                audioManager.isSpeakerphoneOn = enabled
                CallDebugLogger.info(context, TAG, "isSpeakerphoneOn=$enabled")
            }
        } catch (e: Exception) {
            CallDebugLogger.error(context, TAG, "Speakerphone routing failed", e)
        }
    }
}
