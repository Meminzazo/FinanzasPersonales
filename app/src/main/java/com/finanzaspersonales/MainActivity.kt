package com.finanzaspersonales
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
import androidx.compose.runtime.mutableStateOf
import com.finanzaspersonales.data.reminders.PaymentNotifications
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.finanzaspersonales.presentation.FinanceViewModel
import com.finanzaspersonales.presentation.FinanceScreen
import dagger.hilt.android.AndroidEntryPoint
internal fun shouldRequestNotificationsAtStartup(
 sdk: Int, checked: Boolean, granted: Boolean, needsRationale: Boolean
) = sdk >= 33 && !checked && !granted && !needsRationale

@AndroidEntryPoint class MainActivity: ComponentActivity() {
 private val vm: FinanceViewModel by viewModels()
 private val openPayments = mutableStateOf(false)
 private val requestNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
  if (granted) vm.refreshReminders()
 }

 private fun checkStartupPermission() {
  if (Build.VERSION.SDK_INT < 33) return
  val prefs = getPreferences(MODE_PRIVATE)
  val key = "notification_permission_checked"
  val checked = prefs.getBoolean(key, false)
  val permission = Manifest.permission.POST_NOTIFICATIONS
  val granted = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
  val request = shouldRequestNotificationsAtStartup(
   Build.VERSION.SDK_INT, checked, granted, shouldShowRequestPermissionRationale(permission)
  )
  // Later requests must come from an explicit action in the reminder settings.
  if (!checked) prefs.edit().putBoolean(key, true).apply()
  if (request) requestNotifications.launch(permission)
 }

 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  enableEdgeToEdge()
  if (savedInstanceState == null) openPayments.value = intent.action == PaymentNotifications.OPEN_PAYMENTS
  setContent { FinanceScreen(vm, openPayments.value) { openPayments.value = false } }
  if (savedInstanceState == null) checkStartupPermission()
 }
 override fun onNewIntent(intent: Intent) {
  super.onNewIntent(intent)
  if (intent.action == PaymentNotifications.OPEN_PAYMENTS) openPayments.value = true
 }
 override fun onResume() {
  super.onResume()
  vm.refreshReminders()
 }
}
