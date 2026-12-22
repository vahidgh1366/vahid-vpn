package io.github.m4hdisa.bridge.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.m4hdisa.bridge.AppModel
import io.github.m4hdisa.bridge.PattngProfiles
import io.github.m4hdisa.bridge.R
import io.github.m4hdisa.bridge.WireGuardConf

/**
 * Corporate WireGuard import: paste or pick the .conf IT gave out, read the
 * private-key warning, and pick a chain template against a personal config.
 * The import itself (parse, preserve split-tunnel/DNS, create the chain) is
 * AppModel.importWireGuardConf.
 */
@Composable
fun CorporateWireGuardDialog(model: AppModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var template by remember { mutableStateOf(WireGuardConf.Template.CorporateOnly) }
    val personalCandidates = model.servers.filter { PattngProfiles.typeOf(it.link) !in setOf("policy", "proxychain", "wireguard") }
    var personalId by remember { mutableStateOf(personalCandidates.firstOrNull()?.id) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val picked = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    input.readBytes().take(512 * 1024).toByteArray().toString(Charsets.UTF_8)
                }
            }.getOrNull().orEmpty()
            if (picked.isNotBlank()) text = picked
            if (name.isBlank()) {
                name = uri.lastPathSegment?.substringAfterLast('/')?.removeSuffix(".conf").orEmpty()
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.wg_corp_title)) },
        text = {
            Column(
                Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.wg_corp_guide), style = MaterialTheme.typography.bodySmall)
                Text(
                    stringResource(R.string.wg_corp_key_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                OutlinedTextField(
                    name, { name = it },
                    label = { Text(stringResource(R.string.wg_corp_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    text, { text = it },
                    label = { Text(stringResource(R.string.wg_corp_paste)) },
                    minLines = 5, maxLines = 10,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlineButton(stringResource(R.string.wg_corp_pick_file), { filePicker.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth())
                Text(stringResource(R.string.wg_corp_template), style = MaterialTheme.typography.titleSmall)
                val templates = listOf(
                    WireGuardConf.Template.CorporateOnly to R.string.wg_corp_only,
                    WireGuardConf.Template.CorporateThenPersonal to R.string.wg_corp_then_personal,
                    WireGuardConf.Template.PersonalThenCorporate to R.string.wg_corp_personal_then,
                )
                templates.forEach { (value, label) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { template = value }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioMark(template == value)
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (template != WireGuardConf.Template.CorporateOnly) {
                    Text(stringResource(R.string.wg_corp_personal), style = MaterialTheme.typography.titleSmall)
                    if (personalCandidates.isEmpty()) {
                        Text(stringResource(R.string.no_configs_yet), style = MaterialTheme.typography.bodySmall)
                    }
                    personalCandidates.take(20).forEach { server ->
                        Row(
                            Modifier.fillMaxWidth().clickable { personalId = server.id }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioMark(personalId == server.id)
                            Spacer(Modifier.width(10.dp))
                            Text(server.name, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
            }
        },
        confirmButton = {
            PrimaryButton(stringResource(R.string.wg_corp_import), {
                model.importWireGuardConf(text, name, template, personalId)
                onDismiss()
            }, enabled = text.isNotBlank())
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = Bridge.mutedForeground) }
        },
    )
}
