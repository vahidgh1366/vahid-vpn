package io.github.m4hdisa.bridge.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.text.format.DateUtils
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.m4hdisa.bridge.AUTO
import io.github.m4hdisa.bridge.AppModel
import io.github.m4hdisa.bridge.R
import io.github.m4hdisa.bridge.Pings
import io.github.m4hdisa.bridge.PattngProfiles
import io.github.m4hdisa.bridge.Profile
import io.github.m4hdisa.bridge.Server
import io.github.m4hdisa.bridge.Subscription
import io.github.m4hdisa.bridge.Warp
import io.github.m4hdisa.bridge.Ways
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TAB_ALL = "all"
private const val TAB_MANUAL = "manual"

/** What a bottom sheet of this page is about. */
private sealed interface Sheet {
    data class Config(val server: Server) : Sheet
    data class Source(val subscription: Subscription?, val servers: List<Server>) : Sheet
}

/**
 * The Servers page: Free WARP and Auto on top, then one source at a time behind tabs that stay in
 * view, its usage in one card and its servers fastest first. Choosing one goes back to the
 * dashboard; everything else about a server or a source is in a sheet behind "more".
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ServersPage(model: AppModel, onAdd: () -> Unit, onPublic: () -> Unit, onPicked: () -> Unit, onManual: (String, Server?) -> Unit = { _, _ -> }) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Lowest ping first in every list, then the untested, then the ones that failed (as on Windows).
    val servers = remember(model.servers) { Pings.byPing(model.servers) { it.delay } }
    val subscriptions = model.subscriptions
    val manual = servers.filter { s -> s.subscription == null || subscriptions.none { it.id == s.subscription } }
    fun inTab(id: String) = when (id) {
        TAB_ALL -> servers
        TAB_MANUAL -> manual
        else -> servers.filter { it.subscription == id }
    }
    var tab by remember {
        val chosen = servers.firstOrNull { it.id == model.selected }
        mutableStateOf(chosen?.let { s -> if (subscriptions.any { it.id == s.subscription }) s.subscription else TAB_MANUAL } ?: TAB_ALL)
    }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var qr by remember { mutableStateOf<Server?>(null) }
    var showUnusable by remember(tab) { mutableStateOf(false) }
    // Free WARP's and Firefox VPN's boxes open in place, like a section of configs: "warp", "fox" or none.
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var signingIn by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf<WayPick?>(null) }
    val moreOn = model.waySelected && !model.warpSelected && !model.foxSelected
    val tabs = buildList {
        add(TAB_ALL)
        addAll(subscriptions.filter { s -> servers.any { it.subscription == s.id } || s.id in model.updating }.map { it.id })
        if (manual.isNotEmpty()) add(TAB_MANUAL)
    }
    if (tab !in tabs) tab = TAB_ALL
    val subscription = subscriptions.firstOrNull { it.id == tab }
    fun pick(id: String) {
        model.select(id)
        // A moment to see the tick, then back to the connect key.
        scope.launch {
            delay(220)
            onPicked()
        }
    }
    fun label(id: String): String? = when (id) {
        TAB_ALL, TAB_MANUAL -> null
        else -> subscriptions.firstOrNull { it.id == id }?.let { if (it.public) context.getString(R.string.public_short) else it.name }
    }
    fun sourceName(s: Server): String = subscriptions.firstOrNull { it.id == s.subscription }?.let { if (it.public) context.getString(R.string.public_short) else it.name } ?: context.getString(R.string.manual_short)

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        if (searching) {
            Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                SearchField(query, { query = it }, stringResource(R.string.search_configs), Modifier.weight(1f), focus = true)
                HeaderAction(Icons.X, stringResource(R.string.close), {
                    searching = false
                    query = ""
                })
            }
        } else {
            AppHeader(stringResource(R.string.nav_servers), { HeaderTile(Icons.GlobeHemisphereWestFill) }) {
                HeaderAction(Icons.Search, stringResource(R.string.search_configs), { searching = true }, enabled = servers.isNotEmpty())
                HeaderAction(Icons.Zap, stringResource(R.string.test_all), { model.measure() }, enabled = servers.isNotEmpty())
                HeaderAction(Icons.Plus, stringResource(R.string.add_servers), onAdd)
            }
        }
        Spacer(Modifier.height(10.dp))
        val usable = servers.filter { model.parse(it).isSuccess }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 12.dp)) {
            if (searching) {
                val needle = query.trim().lowercase()
                val hits = usable.filter { s -> needle.isEmpty() || "${s.name} ${s.country.orEmpty()} ${model.parse(s).getOrNull()?.kind.orEmpty()}".lowercase().contains(needle) }
                if (hits.isEmpty()) {
                    item { NothingFound(stringResource(R.string.no_configs_match), stringResource(R.string.no_configs_match_hint)) }
                } else {
                    items(fastestFirst(hits), key = { it.id }) { s ->
                        ServerRow(model, s, sourceName(s), { pick(s.id) }, { sheet = Sheet.Config(s) })
                    }
                }
                return@LazyColumn
            }
            item(key = "smart") {
                SmartTiles(
                    model,
                    usable.size,
                    open,
                    onWarp = {
                        // The first tap puts Free WARP in use and opens it; later taps open and close it.
                        if (!model.warpSelected) {
                            model.pickWay(Warp.ID)
                            open = "warp"
                        } else {
                            open = if (open == "warp") null else "warp"
                        }
                    },
                    onFox = {
                        // Signed in, the first tap puts Firefox VPN in use too; before that it only opens.
                        if (!model.foxSelected && model.foxAccounts?.any { it.ready } == true) {
                            model.selectFox()
                            open = "fox"
                        } else {
                            open = if (open == "fox") null else "fox"
                        }
                    },
                ) { pick(it) }
            }
            if (model.warpAvailable) {
                item(key = "warp") {
                    AnimatedVisibility(open == "warp", enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) { WarpLocations(model) }
                }
            }
            if (model.foxAvailable) {
                item(key = "fox") {
                    AnimatedVisibility(open == "fox", enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) { FoxBox(model) { signingIn = true } }
                }
                // Three modes: Arman direct (the tile above), personal config direct (this off),
                // and combined (this on): Arman first, then chain to the personal Xray config.
                item(key = "fox-chain") {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(ItemShape).background(Bridge.card)
                            .clickable { model.changeFoxChain(!model.foxChain) }.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.fox_chain_title), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(R.string.fox_chain_line), style = MaterialTheme.typography.bodySmall, color = Bridge.mutedForeground)
                        }
                        Spacer(Modifier.width(10.dp))
                        BridgeSwitch(model.foxChain, { model.changeFoxChain(it) })
                    }
                }
            }
            if (Ways.FREE.any { it in model.ways }) {
                item(key = "ways-tile") {
                    Row(Modifier.padding(vertical = 4.dp)) {
                        SmartTile(moreOn, { val on = Ways.kindOf(model.selected)?.takeIf { moreOn }; if (on != null) WayMark(on, 24.dp) else Icon(Icons.Waypoints, null, Modifier.size(22.dp), tint = Bridge.brand) }, if (moreOn) wayTitle(model) else stringResource(R.string.ways_more), if (moreOn) wayLine(model) else stringResource(R.string.ways_more_line), { open = if (open == "ways") null else "ways" }, open == "ways", Modifier.fillMaxWidth())
                    }
                }
                item(key = "ways") {
                    AnimatedVisibility(open == "ways", enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) { WaysBox(model) { pick = it } }
                }
                item(key = "test-tile") {
                    Row(Modifier.padding(top = 4.dp, bottom = 8.dp)) {
                        SmartTile(false, { Icon(Icons.Gauge, null, Modifier.size(22.dp), tint = Bridge.brand) }, stringResource(R.string.test_title), testLine(model), { open = if (open == "test") null else "test" }, open == "test", Modifier.fillMaxWidth())
                    }
                }
                item(key = "test") {
                    AnimatedVisibility(open == "test", enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) { TestBox(model, onPicked) }
                }
            }
            if (servers.isEmpty() && subscriptions.isEmpty()) {
                item(key = "empty") { EmptyServers(model, onAdd, onPublic) }
                return@LazyColumn
            }
            stickyHeader(key = "tabs") {
                Row(Modifier.fillMaxWidth().background(Bridge.background).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (id in tabs) {
                        val name = when (id) {
                            TAB_ALL -> stringResource(R.string.filter_all)
                            TAB_MANUAL -> stringResource(R.string.manual_short)
                            else -> label(id).orEmpty()
                        }
                        ChipTab(name, inTab(id).count { model.parse(it).isSuccess }, tab == id, { tab = id })
                    }
                }
            }
            if (tab != TAB_ALL) {
                item(key = "panel") {
                    SourcePanel(model, subscription, inTab(tab)) { sheet = Sheet.Source(subscription, inTab(tab)) }
                    Spacer(Modifier.height(8.dp))
                }
            }
            val here = inTab(tab)
            val good = here.filter { model.parse(it).isSuccess }
            if (subscription != null && subscription.id in model.updating) {
                items(good.size.coerceAtLeast(3)) { LoadingRow() }
            } else {
                items(fastestFirst(good), key = { it.id }) { s ->
                    ServerRow(model, s, if (tab == TAB_ALL) sourceName(s) else null, { pick(s.id) }, { sheet = Sheet.Config(s) })
                }
            }
            val bad = here.filter { model.parse(it).isFailure }
            if (bad.isNotEmpty()) {
                item(key = "unusable") {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(ItemShape).clickable { showUnusable = !showUnusable }.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.ChevronDown, null, Modifier.size(16.dp), tint = Bridge.mutedForeground)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.unsupported_count, bad.size), style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (showUnusable) {
                    items(bad, key = { it.id }) { s ->
                        Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Text(s.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(stringResource(R.string.unusable, model.parse(s).exceptionOrNull()?.message ?: ""), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }

    WaySheet(model, pick) { pick = it }
    qr?.let { server -> QrDialog(server.link, server.name) { qr = null } }
    if (signingIn) {
        // Opened all the way, so the buttons show above the keyboard at once.
        ModalBottomSheet(onDismissRequest = { signingIn = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Bridge.popover) {
            FoxSignInSheet(model) { signingIn = false }
        }
    }
    when (val open = sheet) {
        is Sheet.Config -> ModalBottomSheet(onDismissRequest = { sheet = null }, containerColor = Bridge.popover) {
            ConfigSheet(model, open.server, sourceName(open.server), onQr = {
                sheet = null
                qr = open.server
            }, onDone = { sheet = null }, onManual = onManual)
        }
        is Sheet.Source -> ModalBottomSheet(onDismissRequest = { sheet = null }, containerColor = Bridge.popover) {
            SourceSheet(model, open.subscription, open.servers) { sheet = null }
        }
        null -> Unit
    }
}

/** Measured ones first, quickest on top; then those not measured; then those that didn't answer. */
private fun fastestFirst(servers: List<Server>): List<Server> = servers.sortedBy { s ->
    val delay = s.delay
    when {
        delay == null -> Int.MAX_VALUE - 1
        delay <= 0 -> Int.MAX_VALUE
        else -> delay
    }
}

/**
 * Free WARP and Firefox VPN side by side, each opening its box below; Auto under them. With only
 * one of the two, Auto sits beside it. No arrow: "Firefox VPN" has to fit a 320dp phone.
 */
@Composable
private fun SmartTiles(model: AppModel, usable: Int, open: String?, onWarp: () -> Unit, onFox: () -> Unit, onPick: (String) -> Unit) {
    val auto = usable > 1
    val tiles = buildList<@Composable (Modifier) -> Unit> {
        if (model.warpAvailable) add { m ->
            val on = model.warpSelected
            SmartTile(on, { WarpMark(warpShownCode(model), if (on) TileOn.compositeOver(Bridge.card) else Bridge.card) }, stringResource(R.string.warp_name), warpLocationName(model.warpLocation), onWarp, open == "warp", m)
        }
        if (model.foxAvailable) add { m ->
            SmartTile(model.foxSelected, { FoxMark() }, stringResource(R.string.fox_name), foxLine(model), onFox, open == "fox", m)
        }
    }
    val autoTile: (@Composable (Modifier) -> Unit)? = if (!auto) null else { m ->
        SmartTile(model.autoSelected, { Icon(Icons.Zap, null, Modifier.size(20.dp), tint = Bridge.brand) }, stringResource(R.string.auto_name), stringResource(R.string.auto_tile, usable), { onPick(AUTO) }, false, m)
    }
    if (tiles.isEmpty() && autoTile == null) return
    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tiles.forEach { it(Modifier.weight(1f)) }
            if (tiles.size < 2) autoTile?.invoke(Modifier.weight(1f))
        }
        if (tiles.size == 2) autoTile?.invoke(Modifier.fillMaxWidth())
    }
}

/** A tile; an open one points down at its box. */
@Composable
private fun SmartTile(on: Boolean, lead: @Composable () -> Unit, title: String, line: String, onClick: () -> Unit, open: Boolean, modifier: Modifier) {
    val notch = Bridge.brand.copy(alpha = 0.55f)
    Row(
        modifier
            .heightIn(min = 64.dp)
            // Drawn before the clip, so the point shows below the tile, over the gap to the box.
            .drawBehind {
                if (open) {
                    val w = 8.dp.toPx()
                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo(size.width / 2 - w, size.height)
                        lineTo(size.width / 2 + w, size.height)
                        lineTo(size.width / 2, size.height + w)
                        close()
                    }
                    drawPath(path, notch)
                }
            }
            .clip(CardShape)
            .background(if (on) TileOn else Bridge.card)
            .border(1.dp, if (on || open) Bridge.brand.copy(alpha = 0.55f) else Bridge.border, CardShape)
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(30.dp), contentAlignment = Alignment.Center) { lead() }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(line, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

internal val TileOn = Bridge.primary.copy(alpha = 0.16f)

@Composable
private fun SmartTile(on: Boolean, lead: @Composable () -> Unit, title: String, line: String, onClick: () -> Unit, trailing: (@Composable () -> Unit)?, modifier: Modifier) {
    Row(
        modifier
            .heightIn(min = 64.dp)
            .clip(CardShape)
            .background(if (on) TileOn else Bridge.card)
            .border(1.dp, if (on) Bridge.brand.copy(alpha = 0.55f) else Bridge.border, CardShape)
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = if (trailing != null) 0.dp else 2.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(30.dp), contentAlignment = Alignment.Center) { lead() }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(line, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing?.invoke()
    }
}

/**
 * Free WARP's locations, in its box under the tiles: Fastest and Any country side by side, then
 * Iran and Psiphon's countries (two to a row where they fit), and what the chosen one means.
 */
@Composable
private fun WarpLocations(model: AppModel) {
    // Only the server in use shows its location as picked: WARP and Firefox VPN never look picked together.
    val chosen = model.warpLocation.takeIf { model.warpSelected }
    val ping = model.health.delay.takeIf { model.throughWarp && it > 0 }
    Column(
        Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp)
            .clip(CardShape).background(Bridge.card).border(1.dp, Bridge.brand.copy(alpha = 0.35f), CardShape)
            .padding(12.dp),
    ) {
        Text(stringResource(R.string.warp_location), style = MaterialTheme.typography.labelMedium, color = Bridge.mutedForeground, modifier = Modifier.padding(start = 2.dp, bottom = 8.dp))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LocationOption(chosen == Warp.FASTEST, FASTEST_MARK, stringResource(R.string.warp_fastest), stringResource(R.string.warp_fastest_note), Modifier.weight(1f), ping) { model.changeWarpLocation(Warp.FASTEST) }
            LocationOption(chosen == Warp.ANY, null, stringResource(R.string.warp_any), stringResource(R.string.warp_through_psiphon), Modifier.weight(1f), ping) { model.changeWarpLocation(Warp.ANY) }
        }
        HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Bridge.border)
        // Two to a row, or one where "United Kingdom" wouldn't fit beside another (phones under about 380dp).
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val perRow = if (maxWidth < 330.dp) 1 else 2
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (row in Warp.LOCATIONS.drop(2).chunked(perRow)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (location in row) {
                            val fast = Warp.fullSpeedRegion(location) != null
                            val note = when {
                                location == Warp.IRAN -> stringResource(R.string.warp_only)
                                fast -> stringResource(R.string.warp_full_speed_note)
                                else -> "Psiphon"
                            }
                            CountryChip(chosen == location, Warp.flagCode(location), note, !Warp.usesPsiphon(location), Modifier.weight(1f), ping) { model.changeWarpLocation(location) }
                        }
                        if (row.size < perRow) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        SniRow(model, Modifier.padding(top = 12.dp))
        Row(Modifier.padding(top = 8.dp).fillMaxWidth().clip(ItemShape).background(Bridge.muted).padding(horizontal = 14.dp, vertical = 12.dp)) {
            Icon(Icons.Info, null, Modifier.padding(top = 1.dp).size(18.dp), tint = Bridge.brand)
            Spacer(Modifier.width(10.dp))
            Column {
                if (Warp.fullSpeedRegion(model.warpLocation) != null) {
                    Text(stringResource(R.string.warp_full_speed_hint), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.warp_full_speed_fallback), style = MaterialTheme.typography.bodySmall, color = Bridge.foreground)
                } else if (Warp.usesPsiphon(model.warpLocation)) {
                    Text(stringResource(R.string.warp_psiphon_hint), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.warp_fallback_hint), style = MaterialTheme.typography.bodySmall, color = Bridge.foreground)
                } else {
                    Text(stringResource(R.string.warp_auto_hint), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun LocationOption(on: Boolean, code: String?, title: String, note: String, modifier: Modifier, ping: Int?, onClick: () -> Unit) {
    Box(
        modifier
            .fillMaxHeight()
            .heightIn(min = 96.dp)
            .clip(CardShape)
            .background(if (on) TileOn else Color.Transparent)
            .border(1.dp, if (on) Bridge.brand.copy(alpha = 0.55f) else Bridge.border, CardShape)
            .selectable(on, role = Role.RadioButton, onClick = onClick)
            .padding(12.dp),
    ) {
        Column {
            RoundFlag(code, 28.dp)
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (on) Bridge.brand else Bridge.foreground)
            Text(note, style = MaterialTheme.typography.bodySmall)
        }
        if (on) {
            Row(Modifier.align(Alignment.TopEnd), verticalAlignment = Alignment.CenterVertically) {
                if (ping != null) {
                    PingText(ping)
                    Spacer(Modifier.width(6.dp))
                }
                Icon(Icons.Check, null, Modifier.size(20.dp), tint = Bridge.brand)
            }
        }
    }
}

@Composable
private fun CountryChip(on: Boolean, code: String, note: String, warpOnly: Boolean, modifier: Modifier, ping: Int?, onClick: () -> Unit) {
    Row(
        modifier
            .heightIn(min = 52.dp)
            .clip(ItemShape)
            .background(if (on) TileOn else Color.Transparent)
            .border(1.dp, if (on) Bridge.brand.copy(alpha = 0.55f) else Bridge.border, ItemShape)
            .selectable(on, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundFlag(code, 24.dp)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(countryName(code), style = MaterialTheme.typography.titleSmall, color = if (on) Bridge.brand else Bridge.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(note, style = MaterialTheme.typography.labelSmall, color = if (warpOnly) Bridge.brand else Bridge.mutedForeground, maxLines = 1)
        }
        if (on) {
            if (ping != null) {
                PingText(ping)
                Spacer(Modifier.width(6.dp))
            }
            Icon(Icons.Check, null, Modifier.size(16.dp), tint = Bridge.brand)
        }
    }
}

/** The tab's own source: how much is left, how it is doing, and what can be done with it. */
@Composable
private fun SourcePanel(model: AppModel, subscription: Subscription?, servers: List<Server>, onMore: () -> Unit) {
    val context = LocalContext.current
    val usage = subscription?.usage
    BridgeCard(modifier = Modifier.padding(top = 2.dp), padding = PaddingValues(14.dp)) {
        if (usage != null) {
            val left = usage.left()
            val days = usage.daysLeft()
            val low = usage.total > 0 && usage.used.toFloat() / usage.total >= 0.9f
            Row(verticalAlignment = Alignment.Bottom) {
                if (left != null) {
                    Text(Formatter.formatShortFileSize(context, left), style = BigNumber, color = if (low) Bridge.warning else Bridge.foreground)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (usage.total > 0) stringResource(R.string.left_of, Formatter.formatShortFileSize(context, usage.total)) else stringResource(R.string.left_only),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                } else {
                    Text(stringResource(R.string.stat_unlimited), style = BigNumber)
                }
                Spacer(Modifier.weight(1f))
                if (days != null) {
                    Text(if (days <= 0) stringResource(R.string.stat_ended) else days.toString(), style = BigNumber, color = if (days <= 3) Bridge.warning else Bridge.foreground)
                    if (days > 0) {
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.days_left_label), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 2.dp))
                    }
                }
            }
            if (usage.total > 0) {
                Spacer(Modifier.height(10.dp))
                Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Bridge.muted)) {
                    Box(Modifier.fillMaxWidth((usage.used.toFloat() / usage.total).coerceIn(0f, 1f)).height(5.dp).clip(CircleShape).background(if (low) Bridge.warning else Bridge.brand))
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        val answering = servers.count { (it.delay ?: 0) > 0 }
        val parts = buildList {
            if (subscription == null) add(stringResource(R.string.manual_hint))
            if (subscription?.public == true) add(stringResource(R.string.public_hint))
            add(stringResource(R.string.responding, answering, servers.size))
            if (subscription != null && subscription.updatedAt > 0) add(stringResource(R.string.updated_when, DateUtils.getRelativeTimeSpanString(subscription.updatedAt).toString()))
        }
        Text(parts.joinToString(" "), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (subscription != null) {
                FillButton(stringResource(R.string.sub_update), Icons.RefreshCw, { model.updateSubscription(subscription) }, Modifier.weight(1f), enabled = subscription.id !in model.updating)
            }
            FillButton(stringResource(R.string.test), Icons.Zap, { model.measure(servers) }, Modifier.weight(1f), enabled = servers.none { it.id in model.measuring })
            Box(Modifier.clip(ItemShape).background(Bridge.muted)) { IconAction(Icons.Ellipsis, stringResource(R.string.more), onMore) }
        }
    }
}

private val BigNumber @Composable get() = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)

@Composable
private fun ServerRow(model: AppModel, server: Server, source: String?, onPick: () -> Unit, onMore: () -> Unit) {
    val p = model.parse(server).getOrNull()
    val on = server.id == model.selected
    val dead = (server.delay ?: 1) <= 0
    val protocol = p?.let { protocolOf(it.kind) + if (it.usesXray) " + Xray" else "" }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 1.dp).clip(ItemShape).background(if (on) Bridge.primary.copy(alpha = 0.16f) else Color.Transparent),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f).heightIn(min = 60.dp).clickable(onClick = onPick).padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(26.dp), contentAlignment = Alignment.Center) { ServerFlag(server) }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    displayName(server),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (on) Bridge.brand else if (dead) Bridge.mutedForeground else Bridge.foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val country = server.country?.let { countryName(it) }
                val line = source ?: listOfNotNull(protocol, country).joinToString(" · ")
                Text(
                    if (server.id == model.chainDefault) listOf(stringResource(R.string.chain_default), line).filter { it.isNotEmpty() }.joinToString(" · ") else line,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (server.id == model.chainDefault) Bridge.brand else Bridge.mutedForeground,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (on) {
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Check, null, Modifier.size(18.dp), tint = Bridge.brand)
            }
            Spacer(Modifier.width(8.dp))
            Ping(server, model)
        }
        IconAction(Icons.Ellipsis, stringResource(R.string.more), onMore)
    }
}

@Composable
private fun LoadingRow() {
    Box(Modifier.fillMaxWidth().padding(vertical = 1.dp).height(60.dp).clip(ItemShape).background(shimmer(Bridge.card, Bridge.muted)))
}

@Composable
private fun NothingFound(title: String, line: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(line, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
    }
}

@Composable
private fun EmptyServers(model: AppModel, onAdd: () -> Unit, onPublic: () -> Unit) {
    val context = LocalContext.current
    BridgeCard(modifier = Modifier.padding(top = 4.dp), padding = PaddingValues(20.dp)) {
        Icon(Icons.Server, null, Modifier.size(28.dp), tint = Bridge.brand)
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.empty_title), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.empty_servers), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FillButton(stringResource(R.string.menu_paste_short), Icons.ClipboardPaste, { pasteInto(context, model) }, Modifier.weight(1f))
            FillButton(stringResource(R.string.add_servers), Icons.Plus, onAdd, Modifier.weight(1f), primary = true)
        }
        Spacer(Modifier.height(8.dp))
        FillButton(stringResource(R.string.menu_public_short), Icons.Sparkles, onPublic, Modifier.fillMaxWidth())
    }
}

@Composable
private fun SheetTitle(title: String, line: String? = null) {
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (line != null) Text(line, style = MaterialTheme.typography.bodySmall.copy(fontFamily = GeistMono), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SheetRow(icon: ImageVector, title: String, tint: Color = Bridge.brand, ink: Color = Bridge.foreground, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(ItemShape).clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(22.dp), tint = tint)
        Spacer(Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = ink)
    }
}

/** Remove, which asks for a second tap because it can't be undone. */
@Composable
private fun RemoveRow(title: String, onRemove: () -> Unit) {
    var armed by remember { mutableStateOf(false) }
    SheetRow(Icons.Trash2, if (armed) stringResource(R.string.tap_again_remove) else title, Bridge.destructive, Bridge.destructive) {
        if (armed) onRemove() else armed = true
    }
}

@Composable
private fun Fact(label: String, value: String, modifier: Modifier = Modifier, mono: Boolean = false) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Text(value, style = if (mono) MaterialTheme.typography.bodyMedium.copy(fontFamily = GeistMono) else MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun ConfigSheet(model: AppModel, server: Server, source: String, onQr: () -> Unit, onDone: () -> Unit, onManual: (String, Server?) -> Unit = { _, _ -> }) {
    val context = LocalContext.current
    var editing by remember { mutableStateOf(false) }
    val p = model.parse(server).getOrNull()
    val delay = server.delay
    Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
        SheetTitle(displayName(server))
        Column(Modifier.fillMaxWidth().clip(ItemShape).background(Bridge.muted).padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Fact(stringResource(R.string.protocol), p?.let { protocolOf(it.kind) + if (it.usesXray) " + Xray" else "" } ?: "-", Modifier.weight(1f))
                Fact(stringResource(R.string.country), server.country?.let { countryName(it) } ?: "-", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Fact(stringResource(R.string.ping), if (delay == null) "-" else if (delay <= 0) stringResource(R.string.delay_failed) else stringResource(R.string.delay_ms, delay), Modifier.weight(1f))
                Fact(stringResource(R.string.source), source, Modifier.weight(1f))
            }
            if (p != null) Fact(stringResource(R.string.address), "⁦${p.host}:${p.port}⁩", mono = true)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(ItemShape).clickable { model.setChainDefault(server) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Waypoints, null, Modifier.size(22.dp), tint = Bridge.brand)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.chain_default), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.chain_default_hint), style = MaterialTheme.typography.bodySmall, color = Bridge.mutedForeground)
            }
            if (server.id == model.chainDefault) Icon(Icons.Check, null, Modifier.size(20.dp), tint = Bridge.brand)
        }
        SheetRow(Icons.Pencil, stringResource(R.string.server_edit)) {
            val manualType = PattngProfiles.typeOf(server.link)
            if (manualType != null) {
                onDone()
                onManual(manualType, server)
            } else editing = true
        }
        SheetRow(Icons.Copy, stringResource(R.string.server_duplicate)) {
            model.duplicateServer(server)
            onDone()
        }
        SheetRow(Icons.QrCode, stringResource(R.string.server_qr), onClick = onQr)
        SheetRow(Icons.Copy, stringResource(R.string.server_copy)) {
            copy(context, server.link)
            onDone()
        }
        RemoveRow(stringResource(R.string.remove)) {
            model.removeServer(server)
            onDone()
        }
    }
    if (editing) EditServerDialog(model, server, onDismiss = { editing = false }, onDone = {
        editing = false
        onDone()
    })
}

@Composable
private fun SourceSheet(model: AppModel, subscription: Subscription?, servers: List<Server>, onDone: () -> Unit) {
    val context = LocalContext.current
    var editingSub by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
        SheetTitle(
            when {
                subscription == null -> stringResource(R.string.manual_configs)
                subscription.public -> stringResource(R.string.public_sub_name)
                else -> subscription.name
            },
            subscription?.url?.takeIf { !subscription.public && it.isNotEmpty() },
        )
        if (subscription != null && !subscription.public) {
            val current = model.subscriptions.firstOrNull { it.id == subscription.id } ?: subscription
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(ItemShape).clickable {
                model.setSubscriptionAuto(current, !current.autoUpdate, current.updateIntervalHours)
            }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.RefreshCw, null, Modifier.size(22.dp), tint = Bridge.brand)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.sub_auto_update), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.sub_auto_hint), style = MaterialTheme.typography.bodySmall, color = Bridge.mutedForeground)
                }
                BridgeSwitch(current.autoUpdate, { model.setSubscriptionAuto(current, it, current.updateIntervalHours) })
            }
            SheetRow(Icons.ArrowRight, stringResource(R.string.sub_interval, current.updateIntervalHours)) {
                val options = listOf(1, 6, 12, 24, 72, 168)
                val next = options.firstOrNull { it > current.updateIntervalHours } ?: options.first()
                model.setSubscriptionAuto(current, current.autoUpdate, next)
            }
            SheetRow(Icons.Pencil, stringResource(R.string.sub_edit)) { editingSub = true }
            SheetRow(Icons.RefreshCw, stringResource(R.string.sub_update_now)) {
                model.updateSubscription(current)
                onDone()
            }
            SheetRow(Icons.Copy, stringResource(R.string.sub_copy)) {
                copy(context, subscription.url)
                onDone()
            }
        }
        RemoveRow(stringResource(if (subscription != null && !subscription.public) R.string.remove_subscription else R.string.remove_all)) {
            if (subscription != null) model.removeSubscription(subscription) else servers.forEach { model.removeServer(it) }
            onDone()
        }
    }
    if (editingSub && subscription != null) {
        val current = model.subscriptions.firstOrNull { it.id == subscription.id } ?: subscription
        var name by remember(current.id) { mutableStateOf(current.name) }
        var url by remember(current.id) { mutableStateOf(current.url) }
        AlertDialog(
            onDismissRequest = { editingSub = false },
            containerColor = Bridge.popover,
            title = { Text(stringResource(R.string.sub_edit), style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.group_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(url, { url = it }, label = { Text("Subscription URL") }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                PrimaryButton(stringResource(R.string.save), {
                    model.updateSubscriptionDetails(current, name, url, current.autoUpdate, current.updateIntervalHours)
                    editingSub = false
                }, enabled = url.isNotBlank())
            },
            dismissButton = { TextButton(onClick = { editingSub = false }) { Text(stringResource(R.string.cancel), color = Bridge.mutedForeground) } },
        )
    }
}

/** What "Add servers" offers. One entry per function; the whole sheet is a LazyColumn so
 * every manual protocol below VMess stays reachable on phone and TV. */
@Composable
fun AddServersSheetContent(model: AppModel, onDone: () -> Unit, onEnter: () -> Unit, onPublic: () -> Unit, onScan: () -> Unit, onManual: (String, Server?) -> Unit = { _, _ -> }) {
    val context = LocalContext.current
    val tv = rememberIsTv()
    var corporateWireGuard by remember { mutableStateOf(false) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    input.readBytes().take(2 * 1024 * 1024).toByteArray().toString(Charsets.UTF_8)
                }
            }.getOrNull()
            if (text.isNullOrBlank()) model.say(R.string.added_none) else model.addText(text)
        }
        onDone()
    }
    val manualTypes = listOf(
        "proxychain" to R.string.add_proxy_chain_pattng,
        "policy" to R.string.add_policy_group,
        "vless" to null,
        "vmess" to null,
        "trojan" to null,
        "wireguard" to null,
        "masque" to R.string.add_masque,
        "aether" to R.string.add_aether_manual,
        "custom" to R.string.add_custom_outbound,
        "shadowsocks" to null,
        "hysteria2" to null,
        "socks" to null,
        "http" to null,
    )
    LazyColumn(
        Modifier.fillMaxWidth().fillMaxHeight(0.94f).padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item {
            Text(stringResource(R.string.add_servers), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
            SettingRow(Icons.ClipboardPaste, stringResource(R.string.import_clipboard), stringResource(R.string.menu_paste_hint), onClick = {
                onDone(); pasteInto(context, model)
            })
        }
        item {
            HorizontalDivider(color = Bridge.border)
            SettingRow(Icons.Link2, stringResource(R.string.menu_enter), stringResource(R.string.menu_enter_hint), onClick = {
                onDone(); onEnter()
            })
        }
        if (!tv) item {
            HorizontalDivider(color = Bridge.border)
            SettingRow(Icons.ScanLine, stringResource(R.string.import_qr), stringResource(R.string.menu_scan_hint), onClick = {
                onDone(); onScan()
            })
        }
        item {
            HorizontalDivider(color = Bridge.border)
            SettingRow(Icons.Download, stringResource(R.string.import_local_file), stringResource(R.string.menu_file_hint), onClick = {
                filePicker.launch(arrayOf("*/*"))
            })
            HorizontalDivider(color = Bridge.border)
            SettingRow(Icons.ShieldCheck, stringResource(R.string.wg_corp_title), stringResource(R.string.wg_corp_hint), onClick = {
                corporateWireGuard = true
            })
        }
        items(manualTypes, key = { it.first }) { (type, labelRes) ->
            HorizontalDivider(color = Bridge.border)
            SettingRow(Icons.Plus, if (labelRes != null) stringResource(labelRes) else manualTitle(type), null, onClick = {
                onDone(); onManual(type, null)
            })
        }
        item {
            HorizontalDivider(color = Bridge.border)
            SettingRow(Icons.Sparkles, stringResource(R.string.menu_public), stringResource(R.string.menu_public_hint), onClick = {
                onDone(); onPublic()
            })
        }
    }
    if (corporateWireGuard) {
        CorporateWireGuardDialog(model) {
            corporateWireGuard = false
            onDone()
        }
    }
}

/** Add a single config link, or a named subscription group. */
@Composable
fun EnterLinkDialog(onAddSingle: (String) -> Unit, onAddGroup: (String, String) -> Unit, onDismiss: () -> Unit) {
    var group by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    val colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Bridge.brand, unfocusedBorderColor = Bridge.input, cursorColor = Bridge.brand)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Bridge.popover,
        title = { Text(stringResource(R.string.enter_title), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth().clip(ItemShape).background(Bridge.muted).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(false to R.string.add_single, true to R.string.add_group).forEach { (isGroup, label) ->
                        Box(
                            Modifier.weight(1f).clip(ItemShape).background(if (group == isGroup) Bridge.primary.copy(alpha = 0.22f) else Color.Transparent)
                                .clickable { group = isGroup }.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(stringResource(label), style = MaterialTheme.typography.titleSmall, color = if (group == isGroup) Bridge.brand else Bridge.foreground) }
                    }
                }
                if (group) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.group_name)) },
                        placeholder = { Text(stringResource(R.string.group_name_hint), color = Bridge.mutedForeground) },
                        singleLine = true,
                        colors = colors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text(stringResource(if (group) R.string.sub_url_hint else R.string.enter_hint), color = Bridge.mutedForeground) },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = GeistMono),
                    minLines = 3,
                    maxLines = 6,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    colors = colors,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            PrimaryButton(stringResource(R.string.add), {
                if (group) onAddGroup(name, text) else onAddSingle(text)
            }, enabled = text.isNotBlank())
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = Bridge.mutedForeground) } },
    )
}

/** The warning before using public configs. */
@Composable
fun PublicConfigsDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Bridge.popover,
        icon = { Icon(Icons.TriangleAlert, null, tint = Bridge.warning) },
        title = { Text(stringResource(R.string.public_title), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                Text(stringResource(R.string.public_warning), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.public_how), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { PrimaryButton(stringResource(R.string.public_confirm), onConfirm) },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = Bridge.mutedForeground) } },
    )
}

/** PattNG-style proxy chain builder: tap configs in order; exit is the last one. */
@Composable
private fun CreateChainDialog(model: AppModel, onDismiss: () -> Unit, onDone: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var members by remember { mutableStateOf<List<String>>(emptyList()) }
    val candidates = model.servers.filter {
        Profile.chainMembers(it.link) == null && model.parse(it).isSuccess &&
            (query.isBlank() || it.name.lowercase().contains(query.trim().lowercase()))
    }
    val colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Bridge.brand, unfocusedBorderColor = Bridge.input, cursorColor = Bridge.brand)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Bridge.popover,
        title = { Text(stringResource(R.string.chain_create_title), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.menu_chain_hint), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.chain_name)) }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
                if (members.isNotEmpty()) {
                    Text(
                        members.mapIndexed { index, id ->
                            "${index + 1}. " + (model.servers.firstOrNull { it.id == id }?.name ?: id)
                        }.joinToString("\n"),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    TextButton(onClick = { members = members.dropLast(1) }) { Text(stringResource(R.string.remove), color = Bridge.destructive) }
                }
                OutlinedTextField(query, { query = it }, label = { Text(stringResource(R.string.search_configs)) }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
                Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                    candidates.take(80).forEach { server ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(ItemShape)
                                .clickable(enabled = server.id !in members) { members = members + server.id }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(server.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(model.parse(server).getOrNull()?.kind.orEmpty(), style = MaterialTheme.typography.bodySmall, color = Bridge.mutedForeground, maxLines = 1)
                            }
                            if (server.id in members) Icon(Icons.Check, null, Modifier.size(18.dp), tint = Bridge.brand)
                        }
                    }
                }
            }
        },
        confirmButton = {
            PrimaryButton(stringResource(R.string.chain_create), {
                model.createChain(name, members)
                onDone()
            }, enabled = members.size >= 2)
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = Bridge.mutedForeground) } },
    )
}

private fun queryParam(link: String, key: String): String {
    val query = link.substringAfter('?', "").substringBefore('#')
    return query.split('&').firstNotNullOfOrNull { part ->
        if (part.substringBefore('=') == key) runCatching {
            java.net.URLDecoder.decode(part.substringAfter('=', ""), "UTF-8")
        }.getOrDefault(part.substringAfter('=', "")) else null
    }.orEmpty()
}

private fun withQueryParam(link: String, key: String, value: String?): String {
    val fragment = link.substringAfter('#', "")
    val base = link.substringBefore('#')
    val beforeQuery = base.substringBefore('?')
    val params = base.substringAfter('?', "").split('&').filter { it.isNotEmpty() && it.substringBefore('=') != key }.toMutableList()
    if (!value.isNullOrEmpty()) {
        params.add(key + "=" + java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20"))
    }
    return beforeQuery + if (params.isEmpty()) "" else "?" + params.joinToString("&") +
        if (fragment.isEmpty()) "" else "#$fragment"
}

private fun vmessField(link: String, key: String): String {
    if (!link.lowercase().startsWith("vmess://")) return ""
    return runCatching {
        org.json.JSONObject(io.github.m4hdisa.bridge.Base64Text.decode(link.substringAfter("://"))).optString(key)
    }.getOrDefault("")
}

private fun withVmessFields(link: String, fields: Map<String, String?>): String {
    if (!link.lowercase().startsWith("vmess://")) return link
    return runCatching {
        val json = org.json.JSONObject(io.github.m4hdisa.bridge.Base64Text.decode(link.substringAfter("://")))
        fields.forEach { (key, value) -> if (value.isNullOrEmpty()) json.remove(key) else json.put(key, value) }
        "vmess://" + android.util.Base64.encodeToString(json.toString().toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
    }.getOrDefault(link)
}

/** Edit name/link, with PattNG advanced TLS fields for VLESS/Trojan/VMess. */
@Composable
private fun EditServerDialog(model: AppModel, server: Server, onDismiss: () -> Unit, onDone: () -> Unit) {
    var name by remember { mutableStateOf(server.name) }
    var link by remember { mutableStateOf(server.link) }
    val scheme = server.link.substringBefore("://", "").lowercase()
    val advanced = scheme in setOf("vless", "trojan", "vmess")
    var cipherSuites by remember {
        mutableStateOf(if (scheme == "vmess") vmessField(server.link, "cs") else queryParam(server.link, "cs"))
    }
    var curvePreferences by remember {
        mutableStateOf(if (scheme == "vmess") vmessField(server.link, "cp") else queryParam(server.link, "cp"))
    }
    var sessionResumption by remember {
        mutableStateOf((if (scheme == "vmess") vmessField(server.link, "esr") else queryParam(server.link, "esr")) == "1")
    }
    var unsafeFingerprint by remember {
        mutableStateOf((if (scheme == "vmess") vmessField(server.link, "fp") else queryParam(server.link, "fp")).lowercase() == "unsafe")
    }
    val colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Bridge.brand, unfocusedBorderColor = Bridge.input, cursorColor = Bridge.brand)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Bridge.popover,
        title = { Text(stringResource(R.string.server_edit), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.server_name)) }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    link, { link = it }, label = { Text(stringResource(R.string.server_link)) },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = GeistMono),
                    minLines = 3, maxLines = 6, colors = colors, modifier = Modifier.fillMaxWidth(),
                )
                if (advanced) {
                    Text(stringResource(R.string.advanced_tls), style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(cipherSuites, { cipherSuites = it }, label = { Text(stringResource(R.string.cipher_suites)) }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(curvePreferences, { curvePreferences = it }, label = { Text(stringResource(R.string.curve_preferences)) }, singleLine = true, colors = colors, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth().clickable { sessionResumption = !sessionResumption }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.session_resumption), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        BridgeSwitch(sessionResumption, { sessionResumption = it })
                    }
                    Row(Modifier.fillMaxWidth().clickable { unsafeFingerprint = !unsafeFingerprint }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.unsafe_fingerprint), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        BridgeSwitch(unsafeFingerprint, { unsafeFingerprint = it })
                    }
                }
            }
        },
        confirmButton = {
            PrimaryButton(stringResource(R.string.save), {
                var cleanLink = link.trim()
                if (advanced) {
                    cleanLink = if (scheme == "vmess") {
                        withVmessFields(cleanLink, mapOf(
                            "cs" to cipherSuites.trim().ifEmpty { null },
                            "cp" to curvePreferences.trim().ifEmpty { null },
                            "esr" to if (sessionResumption) "1" else null,
                            "fp" to if (unsafeFingerprint) "unsafe" else vmessField(cleanLink, "fp").ifEmpty { null },
                        ))
                    } else {
                        cleanLink = withQueryParam(cleanLink, "cs", cipherSuites.trim().ifEmpty { null })
                        cleanLink = withQueryParam(cleanLink, "cp", curvePreferences.trim().ifEmpty { null })
                        cleanLink = withQueryParam(cleanLink, "esr", if (sessionResumption) "1" else null)
                        if (unsafeFingerprint) cleanLink = withQueryParam(cleanLink, "fp", "unsafe")
                        cleanLink
                    }
                }
                if (model.updateServer(server, name, cleanLink)) onDone()
            }, enabled = link.isNotBlank())
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = Bridge.mutedForeground) } },
    )
}

fun pasteInto(context: Context, model: AppModel) {
    val clip = context.getSystemService(ClipboardManager::class.java).primaryClip
    val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
    if (text.isNullOrBlank()) model.say(R.string.clipboard_empty) else model.addText(text)
}

fun copy(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Bridge", text))
    // Android 13 and up show their own confirmation.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(context, R.string.copied, Toast.LENGTH_SHORT).show()
}
