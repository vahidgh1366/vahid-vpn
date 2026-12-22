package io.github.m4hdisa.bridge.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.core.os.LocaleListCompat
import io.github.m4hdisa.bridge.AppModel
import io.github.m4hdisa.bridge.BuildConfig
import io.github.m4hdisa.bridge.InstalledApp
import io.github.m4hdisa.bridge.KeepUp
import io.github.m4hdisa.bridge.R
import io.github.m4hdisa.bridge.UpdateState
import kotlinx.coroutines.launch

// ---------- Apps ----------

/** Which apps use the VPN; opened from Settings. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoiceField(
    label: String,
    value: String,
    options: Map<String, String>,
    onSelect: (String) -> Unit,
) {
    var expanded by remember(label) { mutableStateOf(false) }
    val all = if (value in options) options else options + (value to value)
    ExposedDropdownMenuBox(expanded, { expanded = it }, Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = all[value] ?: value,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Bridge.brand, unfocusedBorderColor = Bridge.input, cursorColor = Bridge.brand,
            ),
            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
            singleLine = true,
        )
        DropdownMenu(expanded, { expanded = false }) {
            all.forEach { (key, text) ->
                DropdownMenuItem(text = { Text(text) }, onClick = { onSelect(key); expanded = false })
            }
        }
    }
}

@Composable
fun AppsPage(model: AppModel, filter: String, onFilter: (String) -> Unit, onBack: () -> Unit) {
    val apps = model.installedApps
    val chosen = model.chosenApps
    val needle = filter.trim().lowercase()
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            // The arrow's own padding hangs outside, so its drawing lines up with the cards.
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            Box(Modifier.offset(x = if (rtl) 12.dp else (-12).dp)) {
                BackAction(onBack)
            }
            Text(stringResource(R.string.apps_title), style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp, lineHeight = 26.sp))
        }
        Spacer(Modifier.height(10.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            item {
                BridgeCard(padding = PaddingValues(0.dp)) {
                    ToggleRow(Icons.Split, stringResource(R.string.per_app_title), stringResource(if (model.perApp) R.string.per_app_on_hint else R.string.per_app_off_hint), model.perApp, { model.changePerApp(it) })
                }
            }
            if (!model.perApp) return@LazyColumn
            item {
                Spacer(Modifier.height(10.dp))
                SearchField(filter, onFilter, stringResource(R.string.search_apps))
                Text(stringResource(R.string.apps_chosen, chosen.size), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 2.dp, top = 10.dp, bottom = 4.dp))
            }
            if (apps == null) {
                item { Text(stringResource(R.string.loading_apps), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(8.dp)) }
            } else {
                val shown = apps
                    .filter { needle.isEmpty() || it.label.lowercase().contains(needle) || it.packageName.contains(needle) }
                    .sortedBy { if (it.packageName in chosen) 0 else 1 }
                items(shown, key = { it.packageName }) { app -> AppRow(app, app.packageName in chosen) { model.toggleApp(app.packageName) } }
            }
        }
    }
}

@Composable
fun BackAction(onBack: () -> Unit) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // The chevron points forward, so backward is its mirror in left-to-right text.
    Box(Modifier.size(48.dp).clip(ItemShape).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
        Icon(Icons.ChevronRight, stringResource(R.string.back), Modifier.size(22.dp).then(if (rtl) Modifier else Modifier.mirrored()), tint = Bridge.foreground)
    }
}

@Composable
private fun AppRow(app: InstalledApp, on: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(ItemShape)
            .toggleable(on, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val icon = remember(app.packageName) { runCatching { app.icon?.toBitmap(96, 96)?.asImageBitmap() }.getOrNull() }
        if (icon != null) Image(icon, null, Modifier.size(38.dp).clip(ControlShape)) else Box(Modifier.size(38.dp).clip(ControlShape).background(Bridge.muted))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(app.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(app.packageName, style = MaterialTheme.typography.bodySmall.copy(fontFamily = GeistMono, fontSize = 11.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Checkbox(
            checked = on,
            onCheckedChange = null,
            colors = CheckboxDefaults.colors(checkedColor = Bridge.primary, uncheckedColor = Bridge.mutedForeground, checkmarkColor = Bridge.primaryForeground),
        )
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, focus: Boolean = false) {
    val requester = remember { FocusRequester() }
    if (focus) LaunchedEffect(Unit) { runCatching { requester.requestFocus() } }
    Row(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(ItemShape)
            .background(Bridge.card)
            .border(1.dp, Bridge.input, ItemShape)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Search, null, Modifier.size(18.dp), tint = Bridge.mutedForeground)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyMedium, color = Bridge.mutedForeground, maxLines = 1)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium,
                cursorBrush = SolidColor(Bridge.brand),
                modifier = Modifier.fillMaxWidth().focusRequester(requester),
            )
        }
    }
}

// ---------- Logs ----------

private val ANSI = Regex("\u001B\\[[0-9;]*m")

private enum class Level { Info, Warning, Error }

private data class LogLine(val text: String, val level: Level)

private fun logLines(log: String): List<LogLine> = log.lines().takeLast(800).map { it.replace(ANSI, "") }.filter { it.isNotBlank() }.map { line ->
    LogLine(
        line,
        when {
            line.contains("ERROR") || line.contains("FATAL") || line.contains("[Error]") -> Level.Error
            line.contains("WARN") || line.contains("[Warning]") -> Level.Warning
            else -> Level.Info
        },
    )
}

/** What sing-box, Xray and Free WARP wrote during the last connection, following the end unless you scroll up. */
@Composable
fun LogsPage(log: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lines = remember(log) { logLines(log) }
    var filter by remember { mutableStateOf<Level?>(null) }
    val shown = remember(lines, filter) { if (filter == null) lines else lines.filter { it.level == filter } }
    val list = rememberLazyListState()
    var following by remember { mutableStateOf(true) }
    LaunchedEffect(list.isScrollInProgress) {
        if (list.isScrollInProgress) return@LaunchedEffect
        val info = list.layoutInfo
        val last = info.visibleItemsInfo.lastOrNull()
        following = last == null || last.index >= info.totalItemsCount - 1
    }
    LaunchedEffect(shown.size, filter) { if (following && shown.isNotEmpty()) list.scrollToItem(shown.lastIndex) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        AppHeader(stringResource(R.string.logs_title), { HeaderTile(Icons.ScrollFill) }) {
            HeaderAction(Icons.Copy, stringResource(R.string.copy), { copy(context, log) }, enabled = log.isNotEmpty())
            HeaderAction(Icons.Share2, stringResource(R.string.share), {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, log)
                context.startActivity(Intent.createChooser(send, null))
            }, enabled = log.isNotEmpty())
        }
        Spacer(Modifier.height(10.dp))
        if (lines.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ChipTab(stringResource(R.string.filter_all), lines.size, filter == null, { filter = null })
                ChipTab(stringResource(R.string.filter_errors), lines.count { it.level == Level.Error }, filter == Level.Error, { filter = Level.Error })
                ChipTab(stringResource(R.string.filter_warnings), lines.count { it.level == Level.Warning }, filter == Level.Warning, { filter = Level.Warning })
            }
        }
        BridgeCard(Modifier.weight(1f), padding = PaddingValues(0.dp)) {
            if (lines.isEmpty()) {
                Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(Icons.ScrollText, null, Modifier.size(28.dp), tint = Bridge.brand)
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.log_empty), style = MaterialTheme.typography.bodySmall)
                }
            } else {
                Box(Modifier.fillMaxSize()) {
                    // Logs read left to right in every language.
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            itemsIndexed(shown) { _, line ->
                                Text(
                                    line.text,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = GeistMono, fontSize = 11.5.sp, lineHeight = 18.sp),
                                    color = when (line.level) {
                                        Level.Error -> Bridge.destructive
                                        Level.Warning -> Bridge.warning
                                        Level.Info -> Bridge.foreground.copy(alpha = 0.85f)
                                    },
                                )
                            }
                        }
                    }
                    if (!following) {
                        Box(
                            Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).height(48.dp).clickable {
                                following = true
                                scope.launch { list.scrollToItem(shown.lastIndex.coerceAtLeast(0)) }
                            },
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(Modifier.height(38.dp).clip(CircleShape).background(Bridge.sidebarAccent).border(1.dp, Bridge.input, CircleShape).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.ArrowDown, null, Modifier.size(15.dp), tint = Bridge.foreground)
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.latest), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

// ---------- Settings ----------

@Composable
private fun SetGroup(title: String, content: @Composable () -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.labelLarge, color = Bridge.mutedForeground, modifier = Modifier.padding(start = 2.dp, end = 2.dp, bottom = 8.dp))
        BridgeCard(padding = PaddingValues(0.dp)) { content() }
    }
}

@Composable
private fun SetRow(icon: ImageVector, title: String, line: String?, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(24.dp), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(21.dp), tint = Bridge.brand) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (line != null) Text(line, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.width(12.dp))
        trailing()
    }
}

@Composable
private fun ToggleRow(icon: ImageVector, title: String, line: String, on: Boolean, onChange: (Boolean) -> Unit) {
    SetRow(icon, title, line, Modifier.toggleable(on, role = Role.Switch, onValueChange = onChange)) { BridgeSwitch(on, null) }
}

@Composable
private fun LinkRow(icon: ImageVector, title: String, line: String?, value: String? = null, onClick: () -> Unit) {
    SetRow(icon, title, line, Modifier.clickable(onClick = onClick)) {
        if (value != null) {
            Text(value, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.width(4.dp))
        }
        DirectionalIcon(Icons.ChevronRight, null, Modifier.size(20.dp))
    }
}

private enum class SettingsSheet { Language, Credits, Privacy }

@Composable
private fun PattngSettingRow(key: String, label: String, value: String, onChange: (String) -> Unit) {
    val colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Bridge.brand, unfocusedBorderColor = Bridge.input, cursorColor = Bridge.brand)
    if (value == "true" || value == "false") {
        ToggleRow(Icons.Server, label, key, value == "true") { onChange(it.toString()) }
    } else {
        OutlinedTextField(value, onChange, label = { Text(label) }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsPage(model: AppModel, onOpenApps: () -> Unit, onOpenServers: () -> Unit = {}, onOpenLogs: () -> Unit = {}) {
    var sheet by remember { mutableStateOf<SettingsSheet?>(null) }
    val tags = listOf("", "fa", "en")
    val current = AppCompatDelegate.getApplicationLocales().toLanguageTags()
    val chosenLanguage = tags.firstOrNull { it.isNotEmpty() && current.startsWith(it) } ?: ""
    val languages = mapOf("" to stringResource(R.string.language_system), "fa" to stringResource(R.string.language_fa), "en" to stringResource(R.string.language_en))
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        AppHeader(stringResource(R.string.settings_title), { HeaderTile(Icons.GearSixFill) })
        Spacer(Modifier.height(10.dp))
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            AccountGroup(model)
            SetGroup("Main menu") {
                val menuContext = androidx.compose.ui.platform.LocalContext.current
                LinkRow(Icons.Server, "Subscriptions", null) { onOpenServers() }
                HorizontalDivider(color = Bridge.border)
                LinkRow(Icons.Smartphone, "Per-app proxy", null) { onOpenApps() }
                HorizontalDivider(color = Bridge.border)
                LinkRow(Icons.Split, "Routing", "در بخش PattNG / Routing همین صفحه") { }
                HorizontalDivider(color = Bridge.border)
                LinkRow(Icons.Download, "Asset files", "GeoIP / GeoSite") { model.updateGeoAssets() }
                HorizontalDivider(color = Bridge.border)
                LinkRow(Icons.GearSixFill, "Settings", null) { }
                HorizontalDivider(color = Bridge.border)
                LinkRow(Icons.Send, "Telegram", model.accountChannel.removePrefix("https://")) { openTelegram(menuContext, model.accountChannel) }
                HorizontalDivider(color = Bridge.border)
                LinkRow(Icons.ScrollText, "Logcat", null) { onOpenLogs() }
                HorizontalDivider(color = Bridge.border)
                LinkRow(Icons.Download, "Check for updates", null) { model.openUpdate() }
                HorizontalDivider(color = Bridge.border)
                LinkRow(Icons.Copy, "Backup & restore", "در بخش PattNG همین صفحه") { copy(menuContext, model.backupText()) }
                HorizontalDivider(color = Bridge.border)
                LinkRow(Icons.Info, "About", BuildConfig.VERSION_NAME) { }
            }
            SetGroup("VPN") {
                Column(Modifier.padding(14.dp)) {
                    Segmented(
                        options = listOf(
                            Triple(false, stringResource(R.string.mode_full), Icons.Globe),
                            Triple(true, stringResource(R.string.mode_per_app), Icons.Split),
                        ),
                        selected = model.perApp,
                        onSelect = { model.changePerApp(it) },
                    )
                    Text(stringResource(if (model.perApp) R.string.mode_per_app_hint else R.string.mode_full_hint), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                }
                HorizontalDivider(color = Bridge.border)
                LinkRow(Icons.Smartphone, stringResource(R.string.apps_on_vpn), if (model.perApp) stringResource(R.string.apps_count, model.chosenApps.size) else stringResource(R.string.apps_every), onClick = onOpenApps)
            }
            SetGroup(stringResource(R.string.connection)) {
                val phone = androidx.compose.ui.platform.LocalContext.current
                LinkRow(
                    Icons.Power,
                    stringResource(R.string.background_title),
                    stringResource(if (model.backgroundAllowed) R.string.background_on else R.string.background_off),
                ) { KeepUp.ask(phone) }
                HorizontalDivider(color = Bridge.border)
                ToggleRow(Icons.MapPin, stringResource(R.string.bypass_iran), stringResource(R.string.bypass_iran_hint), model.bypassIran, { model.changeBypassIran(it) })
                HorizontalDivider(color = Bridge.border)
                ToggleRow(Icons.Zap, stringResource(R.string.fake_ip), stringResource(R.string.fake_ip_hint), model.fakeIp, { model.changeFakeIp(it) })
                HorizontalDivider(color = Bridge.border)
                ToggleRow(Icons.ScrollText, stringResource(R.string.detailed_log), stringResource(R.string.detailed_log_hint), model.detailedLog, { model.changeDetailedLog(it) })
            }
            PattngSettingsGroup(model)
            ChainHealthGroup(model)
            ReportGroup(model)
            SetGroup(stringResource(R.string.appearance)) {
                LinkRow(Icons.Languages, stringResource(R.string.language), null, languages.getValue(chosenLanguage)) { sheet = SettingsSheet.Language }
            }
            SetGroup(stringResource(R.string.about)) {
                val aboutContext = androidx.compose.ui.platform.LocalContext.current
                LinkRow(Icons.Info, stringResource(R.string.about_maker), stringResource(R.string.version, BuildConfig.VERSION_NAME)) { sheet = SettingsSheet.Credits }
                HorizontalDivider(color = Bridge.border)
                LinkRow(Icons.Globe, stringResource(R.string.about_site), null) {
                    runCatching { aboutContext.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://vahidgheiby.ir")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
                HorizontalDivider(color = Bridge.border)
                LinkRow(Icons.Link2, stringResource(R.string.about_github), null) {
                    runCatching { aboutContext.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/vahidgh1366/vahid-vpn")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
                HorizontalDivider(color = Bridge.border)
                LinkRow(Icons.Info, stringResource(R.string.version, BuildConfig.VERSION_NAME), stringResource(R.string.licenses)) { sheet = SettingsSheet.Credits }
                HorizontalDivider(color = Bridge.border)
                LinkRow(Icons.ShieldCheck, stringResource(R.string.privacy_title), null) { sheet = SettingsSheet.Privacy }
                HorizontalDivider(color = Bridge.border)
                val context = androidx.compose.ui.platform.LocalContext.current
                LinkRow(Icons.Send, stringResource(R.string.telegram_channel_bridge), "t.me/Bridge_solution") { openTelegram(context, TELEGRAM_CHANNEL) }
                HorizontalDivider(color = Bridge.border)
                LinkRow(Icons.Send, stringResource(R.string.telegram_channel_vahid), model.accountChannel.removePrefix("https://")) { openTelegram(context, model.accountChannel) }
                HorizontalDivider(color = Bridge.border)
                val update = model.update
                LinkRow(
                    Icons.Download,
                    stringResource(R.string.update_check),
                    when {
                        model.checkingUpdate -> stringResource(R.string.update_checking)
                        update is UpdateState.Downloading -> stringResource(R.string.update_downloading, (update.done * 100).toInt())
                        else -> null
                    },
                ) { model.openUpdate() }
            }
        }
    }
    val open = sheet ?: return
    ModalBottomSheet(onDismissRequest = { sheet = null }, containerColor = Bridge.popover) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            when (open) {
                SettingsSheet.Language -> {
                    Text(stringResource(R.string.language), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
                    for (tag in tags) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(ItemShape).clickable {
                                sheet = null
                                AppCompatDelegate.setApplicationLocales(if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag))
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioMark(tag == chosenLanguage)
                            Spacer(Modifier.width(12.dp))
                            Text(languages.getValue(tag), style = MaterialTheme.typography.titleSmall)
                        }
                    }
                    Text(stringResource(R.string.language_hint), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                }
                SettingsSheet.Credits -> {
                    Text(stringResource(R.string.version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
                    Text(stringResource(R.string.credits), style = MaterialTheme.typography.bodySmall)
                }
                SettingsSheet.Privacy -> {
                    Text(stringResource(R.string.privacy_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
                    Text(stringResource(R.string.privacy_hint), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}


/** PattNG/v2rayNG core, routing, DNS, assets and backup settings. */
@Composable
private fun PattngSettingsGroup(model: AppModel) {
    val context = LocalContext.current
    var direct by remember(model.directDomains) { mutableStateOf(model.directDomains.joinToString("\n")) }
    var proxy by remember(model.proxyDomains) { mutableStateOf(model.proxyDomains.joinToString("\n")) }
    var dns by remember(model.remoteDns) { mutableStateOf(model.remoteDns) }
    var restoreArmed by remember { mutableStateOf(false) }
    val core = model.core
    var proxyOnly by remember(core) { mutableStateOf(core.proxyOnly) }
    var localPort by remember(core) { mutableStateOf(core.localProxyPort.toString()) }
    var allowLan by remember(core) { mutableStateOf(core.allowLan) }
    var localUser by remember(core) { mutableStateOf(core.localProxyUser) }
    var localPass by remember(core) { mutableStateOf(core.localProxyPassword) }
    var sniffing by remember(core) { mutableStateOf(core.sniffing) }
    var bypassLan by remember(core) { mutableStateOf(core.bypassLan) }
    var ipv6 by remember(core) { mutableStateOf(core.ipv6) }
    var allowInsecure by remember(core) { mutableStateOf(core.allowInsecure) }
    var fingerprint by remember(core) { mutableStateOf(core.fingerprint) }
    var mux by remember(core) { mutableStateOf(core.mux) }
    var muxConcurrency by remember(core) { mutableStateOf(core.muxConcurrency.toString()) }
    var xudpConcurrency by remember(core) { mutableStateOf(core.xudpConcurrency.toString()) }
    var fragment by remember(core) { mutableStateOf(core.fragment) }
    var fragmentPackets by remember(core) { mutableStateOf(core.fragmentPackets) }
    var fragmentLength by remember(core) { mutableStateOf(core.fragmentLength) }
    var fragmentDelay by remember(core) { mutableStateOf(core.fragmentDelay) }
    var finalMask by remember(core) { mutableStateOf(core.finalMask) }
    var mtu by remember(core) { mutableStateOf(core.mtu.toString()) }
    var logLevel by remember(core) { mutableStateOf(core.logLevel) }
    var testUrl by remember(core) { mutableStateOf(core.testUrl) }
    var directDns by remember(core) { mutableStateOf(core.directDns) }
    var dnsStrategy by remember(core) { mutableStateOf(core.dnsStrategy) }
    var customRules by remember(core) { mutableStateOf(core.customRules.joinToString("\n")) }
    var webDavUrl by remember(core) { mutableStateOf(core.webDavUrl) }
    var webDavUser by remember(core) { mutableStateOf(core.webDavUser) }
    var webDavPass by remember(core) { mutableStateOf(core.webDavPassword) }
    var pattng by remember(core) { mutableStateOf(core.pattng) }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Bridge.brand, unfocusedBorderColor = Bridge.input, cursorColor = Bridge.brand,
    )
    val backupExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(model.backupText().toByteArray(Charsets.UTF_8)) }
            }
        }
    }
    val backupImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes().take(8 * 1024 * 1024).toByteArray().toString(Charsets.UTF_8) }
            }.getOrNull().orEmpty()
            model.restoreBackup(text)
        }
    }
    val ruleSetImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = runCatching {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
                }
            }.getOrNull() ?: uri.lastPathSegment ?: "custom.srs"
            val bytes = runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            if (bytes != null) model.importRuleSet(name, bytes)
        }
    }
    fun saveCore() {
        model.saveCore(core.copy(
            proxyOnly = proxyOnly, localProxyPort = localPort.toIntOrNull() ?: 0, allowLan = allowLan,
            localProxyUser = localUser.trim(), localProxyPassword = localPass,
            sniffing = sniffing, bypassLan = bypassLan, ipv6 = ipv6, allowInsecure = allowInsecure,
            fingerprint = fingerprint.trim(), mux = mux, muxConcurrency = muxConcurrency.toIntOrNull() ?: 8,
            xudpConcurrency = xudpConcurrency.toIntOrNull() ?: 16, fragment = fragment,
            fragmentPackets = fragmentPackets.trim(), fragmentLength = fragmentLength.trim(), fragmentDelay = fragmentDelay.trim(),
            finalMask = finalMask.trim(), antiDpiMode = "off", mtu = mtu.toIntOrNull() ?: 1280, logLevel = logLevel.trim(),
            testUrl = testUrl.trim(), directDns = directDns.trim(), dnsStrategy = dnsStrategy.trim(),
            customRules = customRules.lines().map { it.trim() }.filter { it.isNotEmpty() },
            webDavUrl = webDavUrl.trim(), webDavUser = webDavUser.trim(), webDavPassword = webDavPass, pattng = pattng,
        ))
    }
    SetGroup(stringResource(R.string.pattng_title)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.pattng_line), style = MaterialTheme.typography.bodySmall)
            Text("Core / Xray settings", style = MaterialTheme.typography.titleSmall)
            ToggleRow(Icons.Server, "Proxy only mode", "No TUN/VPN; only the local SOCKS/HTTP proxy listens", proxyOnly) { proxyOnly = it }
            ToggleRow(Icons.Globe, "Allow LAN", "Local proxy listens on 0.0.0.0. Use a username/password.", allowLan) { allowLan = it }
            OutlinedTextField(localPort, { localPort = it }, label = { Text("Local proxy port (0 = automatic)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = fieldColors, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(localUser, { localUser = it }, label = { Text("Local proxy username") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(localPass, { localPass = it }, label = { Text("Local proxy password") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), colors = fieldColors, modifier = Modifier.fillMaxWidth())
            ToggleRow(Icons.Search, "Sniffing", "Detect domain/protocol for routing", sniffing) { sniffing = it }
            ToggleRow(Icons.Globe, "Bypass LAN", "Private/LAN addresses go direct", bypassLan) { bypassLan = it }
            ToggleRow(Icons.Globe, "IPv6", "Allow IPv6 DNS/FakeIP and traffic", ipv6) { ipv6 = it }
            ToggleRow(Icons.ShieldAlert, "Allow insecure", "Global TLS allowInsecure for Xray profiles", allowInsecure) { allowInsecure = it }
            ChoiceField("اثر انگشت TLS سراسری (Fingerprint)", fingerprint, mapOf("" to "پیش‌فرض کانفیگ", "chrome" to "Chrome", "firefox" to "Firefox", "safari" to "Safari", "ios" to "iOS", "android" to "Android", "edge" to "Edge", "random" to "تصادفی", "randomized" to "تصادفی‌شده", "unsafe" to "ناامن (بدون uTLS)")) { fingerprint = it }
            ToggleRow(Icons.Waypoints, "Mux", "Global Xray Mux", mux) { mux = it }
            OutlinedTextField(muxConcurrency, { muxConcurrency = it }, label = { Text("Mux concurrency") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = fieldColors, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(xudpConcurrency, { xudpConcurrency = it }, label = { Text("XUDP concurrency") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = fieldColors, modifier = Modifier.fillMaxWidth())
            ToggleRow(Icons.Split, "Fragment", "Global Xray finalmask TCP fragment", fragment) { fragment = it }
            ChoiceField("بسته‌های Fragment", fragmentPackets, mapOf("tlshello" to "فقط ClientHello ‏(tlshello)", "1-3" to "سه نوشتن اول ‏(1-3)")) { fragmentPackets = it }
            OutlinedTextField(fragmentLength, { fragmentLength = it }, label = { Text("Fragment length") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(fragmentDelay, { fragmentDelay = it }, label = { Text("Fragment delay") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(finalMask, { finalMask = it }, label = { Text("Global finalmask raw JSON") }, minLines = 2, maxLines = 5, colors = fieldColors, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(mtu, { mtu = it }, label = { Text("TUN MTU") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = fieldColors, modifier = Modifier.fillMaxWidth())
            ChoiceField("سطح لاگ", logLevel, mapOf("trace" to "Trace — کامل", "debug" to "Debug — اشکال‌زدایی", "info" to "Info — معمولی", "warn" to "Warn — هشدار", "error" to "Error — فقط خطا")) { logLevel = it }
            OutlinedTextField(testUrl, { testUrl = it }, label = { Text("Delay / Policy test URL") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
            Text("PattNG settings", style = MaterialTheme.typography.titleSmall)
            Text("تنظیم‌هایی که هسته همراه معادل مستقیم ندارد در پروفایل ذخیره می‌شوند و در گزارش به‌عنوان شکاف اعلام شده‌اند؛ UI جعلیِ اجراشده نمایش داده نمی‌شود.", style = MaterialTheme.typography.bodySmall)
            PattngSettingRow("uiSpeedTest", "UI: speed test in list", pattng["uiSpeedTest"] ?: "true") { pattng = pattng + ("uiSpeedTest" to it) }
            PattngSettingRow("uiDeleteConfirm", "UI: confirm before delete", pattng["uiDeleteConfirm"] ?: "true") { pattng = pattng + ("uiDeleteConfirm" to it) }
            PattngSettingRow("uiTwoColumn", "UI: two-column server list", pattng["uiTwoColumn"] ?: "false") { pattng = pattng + ("uiTwoColumn" to it) }
            PattngSettingRow("uiAllTab", "UI: show All tab", pattng["uiAllTab"] ?: "true") { pattng = pattng + ("uiAllTab" to it) }
            PattngSettingRow("uiDynamicColor", "UI: dynamic color", pattng["uiDynamicColor"] ?: "false") { pattng = pattng + ("uiDynamicColor" to it) }
            PattngSettingRow("language", "Language (auto/fa/en)", pattng["language"] ?: "auto") { pattng = pattng + ("language" to it) }
            PattngSettingRow("uiFollowSystem", "UI: follow system theme", pattng["uiFollowSystem"] ?: "true") { pattng = pattng + ("uiFollowSystem" to it) }
            PattngSettingRow("vpnPreferIpv6", "VPN: prefer IPv6", pattng["vpnPreferIpv6"] ?: "false") { pattng = pattng + ("vpnPreferIpv6" to it) }
            PattngSettingRow("vpnLocalDns", "VPN: local DNS", pattng["vpnLocalDns"] ?: "true") { pattng = pattng + ("vpnLocalDns" to it) }
            PattngSettingRow("vpnFakeDns", "VPN: FakeDNS", pattng["vpnFakeDns"] ?: "true") { pattng = pattng + ("vpnFakeDns" to it) }
            PattngSettingRow("vpnDns", "VPN DNS", pattng["vpnDns"] ?: "1.1.1.1") { pattng = pattng + ("vpnDns" to it) }
            PattngSettingRow("vpnHttpProxy", "VPN: HTTP proxy", pattng["vpnHttpProxy"] ?: "false") { pattng = pattng + ("vpnHttpProxy" to it) }
            PattngSettingRow("vpnBypassLan", "VPN: bypass LAN", pattng["vpnBypassLan"] ?: "true") { pattng = pattng + ("vpnBypassLan" to it) }
            PattngSettingRow("vpnInterface", "VPN interface name", pattng["vpnInterface"] ?: "") { pattng = pattng + ("vpnInterface" to it) }
            PattngSettingRow("vpnMtu", "VPN MTU", pattng["vpnMtu"] ?: "1500") { pattng = pattng + ("vpnMtu" to it) }
            PattngSettingRow("hevTun", "Hev TUN", pattng["hevTun"] ?: "false") { pattng = pattng + ("hevTun" to it) }
            PattngSettingRow("vpnLog", "VPN log", pattng["vpnLog"] ?: "true") { pattng = pattng + ("vpnLog" to it) }
            PattngSettingRow("vpnTimeout", "VPN timeout (s)", pattng["vpnTimeout"] ?: "30") { pattng = pattng + ("vpnTimeout" to it) }
            PattngSettingRow("coreSniffingRouteOnly", "Core: sniffing routeOnly", pattng["coreSniffingRouteOnly"] ?: "false") { pattng = pattng + ("coreSniffingRouteOnly" to it) }
            PattngSettingRow("coreLocalProxy", "Core: local proxy", pattng["coreLocalProxy"] ?: "true") { pattng = pattng + ("coreLocalProxy" to it) }
            PattngSettingRow("coreDynamicPort", "Core: dynamic local port", pattng["coreDynamicPort"] ?: "false") { pattng = pattng + ("coreDynamicPort" to it) }
            PattngSettingRow("coreSocksPort", "Core SOCKS port", pattng["coreSocksPort"] ?: "10808") { pattng = pattng + ("coreSocksPort" to it) }
            PattngSettingRow("coreSocksUdp", "Core: SOCKS UDP", pattng["coreSocksUdp"] ?: "true") { pattng = pattng + ("coreSocksUdp" to it) }
            PattngSettingRow("aetherPort", "Aether local port", pattng["aetherPort"] ?: "10819") { pattng = pattng + ("aetherPort" to it) }
            PattngSettingRow("remoteDns", "Remote DNS", pattng["remoteDns"] ?: "1.1.1.1") { pattng = pattng + ("remoteDns" to it) }
            PattngSettingRow("directDns2", "Direct DNS", pattng["directDns2"] ?: "") { pattng = pattng + ("directDns2" to it) }
            PattngSettingRow("dnsParallel", "DNS: parallel query", pattng["dnsParallel"] ?: "true") { pattng = pattng + ("dnsParallel" to it) }
            PattngSettingRow("dnsStale", "DNS: serve stale", pattng["dnsStale"] ?: "false") { pattng = pattng + ("dnsStale" to it) }
            PattngSettingRow("logLevel2", "Log level", pattng["logLevel2"] ?: "warning") { pattng = pattng + ("logLevel2" to it) }
            PattngSettingRow("outboundResolve", "Outbound domain resolve", pattng["outboundResolve"] ?: "true") { pattng = pattng + ("outboundResolve" to it) }
            PattngSettingRow("portHoppingInterval", "Port hopping interval (s)", pattng["portHoppingInterval"] ?: "30") { pattng = pattng + ("portHoppingInterval" to it) }
            PattngSettingRow("observatory", "Observatory", pattng["observatory"] ?: "false") { pattng = pattng + ("observatory" to it) }
            PattngSettingRow("bootAutoStart", "Advanced: start on boot", pattng["bootAutoStart"] ?: "false") { pattng = pattng + ("bootAutoStart" to it) }
            PattngSettingRow("systemVpn", "Advanced: system VPN mode", pattng["systemVpn"] ?: "true") { pattng = pattng + ("systemVpn" to it) }
            PattngSettingRow("delayTestUrl", "Delay test URL", pattng["delayTestUrl"] ?: "https://www.gstatic.com/generate_204") { pattng = pattng + ("delayTestUrl" to it) }
            PattngSettingRow("concurrentTests", "Concurrent tests", pattng["concurrentTests"] ?: "16") { pattng = pattng + ("concurrentTests" to it) }
            PattngSettingRow("infoUrl", "IP info URL", pattng["infoUrl"] ?: "") { pattng = pattng + ("infoUrl" to it) }
            PattngSettingRow("autoDeleteInvalid", "Auto-delete invalid configs", pattng["autoDeleteInvalid"] ?: "false") { pattng = pattng + ("autoDeleteInvalid" to it) }
            PattngSettingRow("sortByDelay", "Sort by delay", pattng["sortByDelay"] ?: "false") { pattng = pattng + ("sortByDelay" to it) }
            PattngSettingRow("mode", "Mode (VPN/root)", pattng["mode"] ?: "VPN") { pattng = pattng + ("mode" to it) }
            Button(onClick = { saveCore() }, shape = ItemShape) { Text(stringResource(R.string.save)) }

            HorizontalDivider(color = Bridge.border)
            Text(stringResource(R.string.routing_title), style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(
                direct, { direct = it }, label = { Text(stringResource(R.string.direct_domains)) },
                placeholder = { Text(stringResource(R.string.direct_domains_hint), color = Bridge.mutedForeground) },
                minLines = 2, maxLines = 5, colors = fieldColors, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                proxy, { proxy = it }, label = { Text(stringResource(R.string.proxy_domains)) },
                placeholder = { Text(stringResource(R.string.proxy_domains_hint), color = Bridge.mutedForeground) },
                minLines = 2, maxLines = 5, colors = fieldColors, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                customRules, { customRules = it }, label = { Text("Custom routing rules") },
                placeholder = { Text("domain:example.com -> direct\nip:1.2.3.0/24 -> proxy\nport:53 -> direct\nruleset:name.srs -> direct") },
                minLines = 3, maxLines = 8, colors = fieldColors, modifier = Modifier.fillMaxWidth(),
            )
            Text("Rule syntax: domain:, domain-full:, ip:, port:, network:, protocol:, ruleset:  ->  direct / proxy / block", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(
                dns, { dns = it }, label = { Text(stringResource(R.string.remote_dns)) },
                placeholder = { Text(stringResource(R.string.remote_dns_hint), color = Bridge.mutedForeground) },
                singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(directDns, { directDns = it }, label = { Text("Direct DNS (empty = system, or UDP IP)") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
            ChoiceField("استراتژی DNS", dnsStrategy, mapOf("ipv4_only" to "فقط IPv4", "prefer_ipv4" to "ترجیح IPv4", "prefer_ipv6" to "ترجیح IPv6", "ipv6_only" to "فقط IPv6")) { dnsStrategy = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    model.saveRouting(direct, proxy, dns)
                    saveCore()
                }, shape = ItemShape) { Text(stringResource(R.string.save)) }
                OutlinedButton(onClick = { model.updateGeoAssets() }, shape = ItemShape) { Text("Update GeoIP/GeoSite") }
            }
            LinkRow(Icons.Download, "Import rule-set (.srs)", core.ruleSets.joinToString(", ").ifEmpty { "Custom sing-box rule-set asset" }) {
                ruleSetImport.launch(arrayOf("*/*"))
            }

            HorizontalDivider(color = Bridge.border)
            Text(stringResource(R.string.backup_title), style = MaterialTheme.typography.titleSmall)
            LinkRow(Icons.Copy, stringResource(R.string.backup_copy), stringResource(R.string.backup_copy_hint)) {
                copy(context, model.backupText())
            }
            LinkRow(Icons.Download, stringResource(R.string.backup_restore), stringResource(R.string.backup_restore_hint)) {
                if (!restoreArmed) {
                    restoreArmed = true
                } else {
                    restoreArmed = false
                    val clip = context.getSystemService(android.content.ClipboardManager::class.java).primaryClip
                    val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                    model.restoreBackup(text)
                }
            }
            LinkRow(Icons.Download, "Export backup file", "Save backup JSON to a local file") {
                backupExport.launch("vahid-vpn-backup.json")
            }
            LinkRow(Icons.Download, "Import backup file", "Restore backup JSON from a local file") {
                backupImport.launch(arrayOf("*/*"))
            }
            LinkRow(Icons.Share2, "Export / share all config links", "Copy every config link") {
                copy(context, model.exportAllLinks())
            }
            OutlinedTextField(webDavUrl, { webDavUrl = it }, label = { Text("WebDAV backup file URL") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(webDavUser, { webDavUser = it }, label = { Text("WebDAV username") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(webDavPass, { webDavPass = it }, label = { Text("WebDAV password") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), colors = fieldColors, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    saveCore()
                    model.webDavBackup(upload = true)
                }, shape = ItemShape) { Text("WebDAV upload") }
                OutlinedButton(onClick = {
                    saveCore()
                    model.webDavBackup(upload = false)
                }, shape = ItemShape) { Text("WebDAV restore") }
            }
        }
    }
}

/** Private edition: panel account — register / sign in here, subscription and announcement from the panel. */
@Composable
private fun AccountGroup(model: AppModel) {
    var username by remember { mutableStateOf(model.accountUsername) }
    var password by remember { mutableStateOf("") }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Bridge.brand, unfocusedBorderColor = Bridge.input, cursorColor = Bridge.brand,
    )
    SetGroup(stringResource(R.string.account_title)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (model.announcementTitle.isNotEmpty() || model.announcementBody.isNotEmpty()) {
                Text("📣 " + stringResource(R.string.account_announcement), style = MaterialTheme.typography.titleSmall)
                if (model.announcementTitle.isNotEmpty()) Text(model.announcementTitle, style = MaterialTheme.typography.bodyMedium)
                if (model.announcementBody.isNotEmpty()) Text(model.announcementBody, style = MaterialTheme.typography.bodySmall)
                HorizontalDivider(color = Bridge.border)
            }
            if (model.accountLoggedIn) {
                Text(stringResource(R.string.account_signed_in_as, model.accountUsername), style = MaterialTheme.typography.titleSmall)
                Text(
                    if (model.accountHasSubscription) stringResource(R.string.account_has_sub, model.accountServers)
                    else stringResource(R.string.account_no_sub),
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { model.refreshAccount(manual = true) }, enabled = !model.accountBusy, shape = ItemShape) {
                        Text(if (model.accountBusy) stringResource(R.string.account_working) else stringResource(R.string.account_refresh))
                    }
                    OutlinedButton(onClick = { model.accountLogout() }, enabled = !model.accountBusy, shape = ItemShape) {
                        Text(stringResource(R.string.account_logout))
                    }
                }
            } else {
                Text(stringResource(R.string.account_hint), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = username, onValueChange = { username = it }, singleLine = true,
                    label = { Text(stringResource(R.string.account_username)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    colors = fieldColors, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = password, onValueChange = { password = it }, singleLine = true,
                    label = { Text(stringResource(R.string.account_password)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    colors = fieldColors, modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { model.accountLogin(username, password) },
                        enabled = !model.accountBusy, shape = ItemShape,
                    ) { Text(if (model.accountBusy) stringResource(R.string.account_working) else stringResource(R.string.account_login)) }
                    OutlinedButton(
                        onClick = { model.accountRegister(username, password) },
                        enabled = !model.accountBusy, shape = ItemShape,
                    ) { Text(stringResource(R.string.account_register)) }
                }
            }
            model.accountError?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = Bridge.brand)
            }
        }
    }
}

/** Chain health: DNS/UDP/IPv6/exit/fail-closed through the live connection. */
@Composable
private fun ChainHealthGroup(model: AppModel) {
    SetGroup(stringResource(R.string.chain_health_title)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.chain_health_hint), style = MaterialTheme.typography.bodySmall)
            Button(onClick = { model.runChainHealth() }, enabled = !model.chainHealthRunning, shape = ItemShape) {
                Text(stringResource(if (model.chainHealthRunning) R.string.chain_health_running else R.string.chain_health_run))
            }
            model.chainHealth?.items?.forEach { item ->
                val mark = when (item.status) {
                    io.github.m4hdisa.bridge.ChainHealth.Status.Ok -> "✓"
                    io.github.m4hdisa.bridge.ChainHealth.Status.Warn -> "⚠"
                    io.github.m4hdisa.bridge.ChainHealth.Status.Fail -> "✗"
                    io.github.m4hdisa.bridge.ChainHealth.Status.Unknown -> "?"
                }
                val label = when (item.key) {
                    "dns" -> "DNS"
                    "udp" -> "UDP"
                    "ipv6" -> "IPv6"
                    "exit" -> "Exit IP"
                    "failClosed" -> "Fail-closed"
                    else -> item.key
                }
                Column {
                    Text("$mark $label", style = MaterialTheme.typography.titleSmall)
                    Text(item.detail, style = MaterialTheme.typography.bodySmall, color = Bridge.mutedForeground)
                }
            }
        }
    }
}

/** Bug report: description, version/device, cleaned-log preview, explicit send. */
@Composable
private fun ReportGroup(model: AppModel) {
    var description by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf("") }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Bridge.brand, unfocusedBorderColor = Bridge.input, cursorColor = Bridge.brand,
    )
    SetGroup(stringResource(R.string.report_title)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.report_hint), style = MaterialTheme.typography.bodySmall)
            Text(
                "${stringResource(R.string.version, BuildConfig.VERSION_NAME)} · ${model.deviceLabel()} · ${model.osLabel()}",
                style = MaterialTheme.typography.bodySmall,
                color = Bridge.mutedForeground,
            )
            OutlinedTextField(
                description, { description = it },
                label = { Text(stringResource(R.string.report_description)) },
                minLines = 2, maxLines = 5, colors = fieldColors, modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { preview = model.reportPreview() }, shape = ItemShape) {
                    Text(stringResource(R.string.report_refresh_preview))
                }
                Button(
                    onClick = { model.sendReport(description, crash = false) },
                    enabled = !model.reportBusy,
                    shape = ItemShape,
                ) {
                    Text(stringResource(if (model.reportBusy) R.string.report_sending else R.string.report_send))
                }
            }
            if (preview.isNotEmpty()) {
                Text(stringResource(R.string.report_preview), style = MaterialTheme.typography.titleSmall)
                Text(
                    preview.takeLast(6_000),
                    style = MaterialTheme.typography.bodySmall,
                    color = Bridge.mutedForeground,
                    modifier = Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()),
                )
            }
        }
    }
}

/**
 * Post-crash prompt: the cleaned crash note is shown for review and only sent
 * when the user taps send. Later keeps it for next launch; discard deletes it.
 */
@Composable
fun CrashPromptDialog(model: AppModel) {
    if (!model.crashPrompt) return
    var description by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf("") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { model.dismissCrashPrompt(discard = false) },
        title = { Text(stringResource(R.string.crash_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.crash_hint), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    description, { description = it },
                    label = { Text(stringResource(R.string.report_description)) },
                    minLines = 2, maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(onClick = { preview = model.reportPreview(crash = true) }, shape = ItemShape) {
                    Text(stringResource(R.string.report_refresh_preview))
                }
                if (preview.isNotEmpty()) {
                    Text(
                        preview.takeLast(4_000),
                        style = MaterialTheme.typography.bodySmall,
                        color = Bridge.mutedForeground,
                        modifier = Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState()),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { model.sendReport(description, crash = true) },
                enabled = !model.reportBusy,
                shape = ItemShape,
            ) {
                Text(stringResource(if (model.reportBusy) R.string.report_sending else R.string.crash_send))
            }
        },
        dismissButton = {
            Row {
                androidx.compose.material3.TextButton(onClick = { model.dismissCrashPrompt(discard = true) }) {
                    Text(stringResource(R.string.crash_discard), color = Bridge.mutedForeground)
                }
                androidx.compose.material3.TextButton(onClick = { model.dismissCrashPrompt(discard = false) }) {
                    Text(stringResource(R.string.crash_later), color = Bridge.mutedForeground)
                }
            }
        },
    )
}
