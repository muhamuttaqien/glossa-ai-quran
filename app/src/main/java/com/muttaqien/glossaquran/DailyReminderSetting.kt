package com.muttaqien.glossaquran

import android.Manifest
import android.app.TimePickerDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun DailyReminderSetting(settings: AppPreferences) {
    val context = LocalContext.current
    val reminder = remember(context) { DailyReminder(context.applicationContext) }
    val ui = LocalUi.current
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    var enabled by remember { mutableStateOf(reminder.enabled) }
    var minute by remember { mutableIntStateOf(reminder.minute) }
    var blocked by rememberSaveable { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var testing by remember { mutableStateOf(false) }

    fun enableIfAllowed() {
        blocked = !reminder.allowed()
        if (!blocked) {
            reminder.configure(true, minute)
            enabled = true
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) enableIfAllowed() else blocked = true
    }
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(focused, enabled, ui) {
        if (focused && enabled) {
            reminder.prepareChannel(ui(R.string.daily_ayah))
            blocked = !reminder.allowed()
        }
    }
    val notificationSettings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        // Returning from channel settings must not postpone an already scheduled alert.
        if (enabled) blocked = !reminder.allowed() else enableIfAllowed()
    }
    fun openNotificationSettings() {
        try {
            notificationSettings.launch(reminder.notificationSettings())
        } catch (_: ActivityNotFoundException) {
            notificationSettings.launch(Intent(Settings.ACTION_SETTINGS))
        }
    }
    Row(Modifier.fillMaxWidth().toggleable(enabled, role = Role.Switch, onValueChange = { turnOn ->
        when {
            !turnOn -> {
                reminder.configure(false, minute)
                enabled = false
                blocked = false
            }
            Build.VERSION.SDK_INT >= 33 &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ->
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> enableIfAllowed()
        }
    }).padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(ui(R.string.daily_reminder), style = type.bodyMedium)
            Text(ui(R.string.daily_reminder_hint), style = type.bodySmall, color = colors.onSurfaceVariant)
        }
        Switch(enabled, onCheckedChange = null, modifier = Modifier.scale(0.8f),
            colors = SwitchDefaults.colors(checkedTrackColor = colors.primary))
    }
    if (blocked) {
        TextButton(onClick = ::openNotificationSettings) { Text(ui(R.string.daily_allow)) }
    }
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { choosing = true }
        .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(ui(R.string.daily_time), Modifier.weight(1f), style = type.bodyMedium)
        Text(String.format(Locale.forLanguageTag(ui.language.tag), "%02d:%02d", minute / 60, minute % 60),
            style = type.titleSmall, color = colors.onSurface)
        Spacer(Modifier.width(8.dp))
        NextChevron()
    }
    if (enabled && !blocked) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = ::openNotificationSettings, modifier = Modifier.weight(1f)) {
                Text(ui(R.string.daily_popup))
            }
            TextButton(enabled = !testing, modifier = Modifier.weight(1f), onClick = {
                testing = true
                scope.launch {
                    try {
                        if (!reminder.sendTest()) {
                            blocked = !reminder.allowed()
                            if (!blocked) Toast.makeText(context, ui(R.string.daily_test_failed), Toast.LENGTH_SHORT).show()
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        Toast.makeText(context, ui(R.string.daily_test_failed), Toast.LENGTH_SHORT).show()
                    } finally {
                        testing = false
                    }
                }
            }) { Text(ui(R.string.daily_test)) }
        }
    }
    if (choosing) {
        DisposableEffect(context, settings.theme, ui) {
            val theme = if (settings.theme == ReadingTheme.Dark)
                android.R.style.Theme_Material_Dialog_Alert else android.R.style.Theme_Material_Light_Dialog_Alert
            val dialog = TimePickerDialog(context, theme, { _, hour, mins ->
                minute = hour * 60 + mins
                reminder.configure(enabled, minute)
            }, minute / 60, minute % 60, true)
            dialog.setTitle(ui(R.string.daily_time))
            dialog.setButton(TimePickerDialog.BUTTON_POSITIVE, ui(R.string.save), dialog)
            dialog.setButton(TimePickerDialog.BUTTON_NEGATIVE, ui(R.string.cancel), dialog)
            dialog.setOnDismissListener { choosing = false }
            dialog.show()
            onDispose {
                dialog.setOnDismissListener(null)
                dialog.dismiss()
            }
        }
    }
}
