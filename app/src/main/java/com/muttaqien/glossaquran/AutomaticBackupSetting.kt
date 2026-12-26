package com.muttaqien.glossaquran

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private object ChooseLocalFolder : ActivityResultContracts.OpenDocumentTree() {
    override fun createIntent(context: Context, input: Uri?): Intent =
        super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
}

@Composable
internal fun AutomaticBackupSetting() {
    val ui = LocalUi.current
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    val backup = AutomaticBackup.get(LocalContext.current)
    val plan by backup.plan.collectAsState()
    val enabled = plan.folder != null
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }

    fun update(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = false
        scope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = true
            } finally {
                busy = false
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ChooseLocalFolder) { folder ->
        if (folder != null) update { backup.selectFolder(folder) }
    }
    fun chooseFolder() {
        try {
            picker.launch(plan.folder?.let(Uri::parse))
        } catch (_: ActivityNotFoundException) {
            error = true
        } catch (_: SecurityException) {
            error = true
        }
    }

    Row(Modifier.fillMaxWidth().toggleable(enabled, enabled = !busy, role = Role.Switch) { on ->
        if (on) chooseFolder() else update { backup.disable() }
    }.heightIn(min = 48.dp).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(ui(R.string.auto_backup), style = type.titleSmall)
            Text(ui(R.string.auto_backup_hint), Modifier.padding(top = 4.dp),
                style = type.bodySmall, color = colors.onSurfaceVariant)
        }
        SettingSwitch(enabled, !busy)
    }
    if (enabled) {
        BackupFrequencyMenu(plan.frequency, enabled = !busy) { frequency ->
            update { backup.changeFrequency(frequency) }
        }
        Row(Modifier.fillMaxWidth().clickable(enabled = !busy, role = Role.Button, onClick = ::chooseFolder)
            .heightIn(min = 48.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(ui(R.string.backup_folder), style = type.titleSmall)
                Text(plan.folderName, style = type.bodySmall, color = colors.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            NextChevron()
        }
        if (!error && !plan.failed) {
            val last = plan.lastCheck
            val status = when {
                last == null -> ui(R.string.backup_pending)
                !plan.hadData -> ui(R.string.backup_empty)
                else -> ui(R.string.backup_verified, last.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                    .withLocale(Locale.forLanguageTag(ui.language.tag))))
            }
            Text(status, Modifier.padding(bottom = 12.dp), style = type.bodySmall, color = colors.onSurfaceVariant)
        }
    }
    if (error || plan.failed) {
        Text(ui(R.string.backup_problem), Modifier.padding(bottom = 12.dp), style = type.bodySmall, color = colors.error)
    }
}

@Composable
private fun BackupFrequencyMenu(current: BackupFrequency, enabled: Boolean, onChange: (BackupFrequency) -> Unit) {
    val ui = LocalUi.current
    var expanded by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth()
            .clickable(enabled = enabled, role = Role.DropdownList) { expanded = true }
            .semantics { stateDescription = ui(if (expanded) R.string.expanded else R.string.collapsed) }
            .heightIn(min = 48.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(ui(R.string.backup_frequency), Modifier.weight(1f).padding(end = 12.dp),
            style = MaterialTheme.typography.titleSmall)
        Box {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(ui(current.label), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                DisclosureArrow(Modifier.rotate(if (expanded) 180f else 0f))
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                BackupFrequency.entries.forEach { option ->
                    ChoiceMenuItem(option == current, text = { Text(ui(option.label)) }) {
                        expanded = false
                        if (option != current) onChange(option)
                    }
                }
            }
        }
    }
}
