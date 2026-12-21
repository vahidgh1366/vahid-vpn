package io.github.m4hdisa.bridge.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.m4hdisa.bridge.AppModel
import io.github.m4hdisa.bridge.PattngProfiles
import io.github.m4hdisa.bridge.R
import io.github.m4hdisa.bridge.Server
import java.util.UUID

private data class FieldSpec(
    val key: String,
    val label: String,
    val options: List<String>? = null,
    val bool: Boolean = false,
    val multiline: Boolean = false,
    val number: Boolean = false,
    val hint: String? = null,
)

private fun f(key: String, label: String, options: List<String>? = null, bool: Boolean = false, multiline: Boolean = false, number: Boolean = false, hint: String? = null) =
    FieldSpec(key, label, options, bool, multiline, number, hint)

private val NETWORKS = listOf("tcp", "ws", "xhttp", "grpc", "httpupgrade", "kcp", "quic", "http", "h2")
private val SECURITIES = listOf("none", "tls", "reality")
private val FINGERPRINTS = listOf("", "chrome", "firefox", "safari", "ios", "android", "edge", "360", "qq", "random", "randomized", "unsafe")

private fun streamFields(reality: Boolean = true): List<FieldSpec> = listOf(
    f("network", "Transport / Network", NETWORKS),
    f("tlsSecurity", "Security", SECURITIES),
    f("host", "Host / Authority"),
    f("path", "Path / XHTTP path"),
    f("serviceName", "gRPC serviceName"),
    f("authority", "gRPC authority"),
    f("mode", "XHTTP mode", listOf("", "auto", "packet-up", "stream-up", "stream-one")),
    f("extra", "XHTTP extra (JSON)", multiline = true),
    f("headerType", "Header type", listOf("none", "http", "srtp", "utp", "wechat-video", "dtls", "wireguard")),
    f("seed", "KCP seed"),
    f("sni", "SNI / Server name"),
    f("fingerprint", "TLS fingerprint (fp)", FINGERPRINTS),
    f("alpn", "ALPN"),
    f("allowInsecure", "Allow insecure", bool = true),
) + if (reality) listOf(
    f("publicKey", "Reality public key (pbk)"),
    f("shortId", "Reality short ID (sid)"),
    f("spiderX", "Reality spiderX (spx)"),
    f("pqv", "Reality pqv"),
) else emptyList<FieldSpec>() + listOf(
    f("cipherSuites", "cipherSuites (cs)"),
    f("curvePreferences", "curvePreferences (cp)"),
    f("enableSessionResumption", "Session resumption (esr)", bool = true),
    f("finalMask", "finalmask (fm) raw JSON", multiline = true),
    f("mux", "Mux", bool = true),
    f("muxConcurrency", "Mux concurrency", number = true),
    f("xudpConcurrency", "XUDP concurrency", number = true),
    f("fragment", "Fragment", bool = true),
    f("fragmentPackets", "Fragment packets"),
    f("fragmentLength", "Fragment length"),
    f("fragmentDelay", "Fragment delay"),
)

private fun specs(type: String): List<FieldSpec> = when (type) {
    "vmess" -> listOf(
        f("remarks", "Remarks"), f("address", "Address"), f("port", "Port", number = true),
        f("uuid", "UUID"), f("alterId", "AlterId", number = true),
        f("vmessSecurity", "VMess security", listOf("auto", "aes-128-gcm", "chacha20-poly1305", "none", "zero")),
    ) + streamFields(reality = false)
    "vless" -> listOf(
        f("remarks", "Remarks"), f("address", "Address"), f("port", "Port", number = true),
        f("uuid", "UUID"), f("encryption", "Encryption"), f("flow", "Flow", listOf("", "xtls-rprx-vision", "xtls-rprx-vision-udp443")),
    ) + streamFields()
    "trojan" -> listOf(
        f("remarks", "Remarks"), f("address", "Address"), f("port", "Port", number = true), f("password", "Password"),
    ) + streamFields()
    "shadowsocks" -> listOf(
        f("remarks", "Remarks"), f("address", "Address"), f("port", "Port", number = true),
        f("method", "Method", listOf("aes-128-gcm", "aes-256-gcm", "chacha20-ietf-poly1305", "xchacha20-ietf-poly1305", "2022-blake3-aes-128-gcm", "2022-blake3-aes-256-gcm", "2022-blake3-chacha20-poly1305", "none")),
        f("password", "Password"), f("plugin", "Plugin"), f("pluginOpts", "Plugin options"),
        f("finalMask", "finalmask (fm) raw JSON", multiline = true),
        f("mux", "Mux", bool = true), f("muxConcurrency", "Mux concurrency", number = true), f("xudpConcurrency", "XUDP concurrency", number = true),
    )
    "socks" -> listOf(
        f("remarks", "Remarks"), f("address", "Address"), f("port", "Port", number = true),
        f("version", "SOCKS version", listOf("5", "4", "4a")), f("username", "Username"), f("password", "Password"),
        f("finalMask", "finalmask (fm) raw JSON", multiline = true),
        f("mux", "Mux", bool = true), f("muxConcurrency", "Mux concurrency", number = true), f("xudpConcurrency", "XUDP concurrency", number = true),
    )
    "http" -> listOf(
        f("remarks", "Remarks"), f("address", "Address"), f("port", "Port", number = true),
        f("username", "Username"), f("password", "Password"), f("tlsSecurity", "Security", listOf("none", "tls")),
        f("sni", "SNI / Server name"), f("alpn", "ALPN"), f("allowInsecure", "Allow insecure", bool = true),
        f("headers", "Headers (Name: value, one per line)", multiline = true),
        f("finalMask", "finalmask (fm) raw JSON", multiline = true),
        f("mux", "Mux", bool = true), f("muxConcurrency", "Mux concurrency", number = true), f("xudpConcurrency", "XUDP concurrency", number = true),
    )
    "wireguard" -> listOf(
        f("remarks", "Remarks"), f("address", "Endpoint address"), f("port", "Endpoint port", number = true),
        f("privateKey", "Private key"), f("publicKey", "Peer public key"), f("presharedKey", "Preshared key"),
        f("localAddress", "Local address"), f("allowedIps", "Allowed IPs"), f("reserved", "Reserved"),
        f("mtu", "MTU", number = true), f("keepalive", "Persistent keepalive", number = true), f("dns", "DNS"),
    )
    "hysteria2" -> listOf(
        f("remarks", "Remarks"), f("address", "Address"), f("port", "Port", number = true), f("password", "Password"),
        f("sni", "SNI / Server name"), f("allowInsecure", "Allow insecure", bool = true), f("alpn", "ALPN"),
        f("obfs", "Obfs", listOf("", "salamander")), f("obfsPassword", "Obfs password"),
        f("portRange", "Port hopping range"), f("upMbps", "Up Mbps", number = true), f("downMbps", "Down Mbps", number = true),
    )
    "masque" -> listOf(
        f("remarks", "Remarks"), f("address", "Address"), f("port", "Port", number = true),
        f("privateKey", "WARP private key"), f("publicKey", "WARP public key"),
        f("localAddress", "Local address"), f("remoteDns", "Remote DNS"),
        f("host", "MASQUE host"), f("path", "MASQUE path"),
        f("headers", "Headers (Name: value, one per line)", multiline = true),
        f("username", "Username"), f("password", "Password"),
        f("sni", "SNI / Server name"), f("fingerprint", "TLS fingerprint (fp)", FINGERPRINTS),
        f("alpn", "ALPN"), f("allowInsecure", "Allow insecure", bool = true),
        f("cipherSuites", "cipherSuites (cs)"), f("curvePreferences", "curvePreferences (cp)"),
        f("enableSessionResumption", "Session resumption (esr)", bool = true),
        f("finalMask", "finalmask (fm) raw JSON", multiline = true),
        f("mux", "Mux", bool = true), f("muxConcurrency", "Mux concurrency", number = true), f("xudpConcurrency", "XUDP concurrency", number = true),
    )
    "aether" -> listOf(
        f("remarks", "Remarks"),
        f("protocol", "Protocol", listOf("masque", "wireguard", "warp-in-warp", "masque-in-masque", "wireguard-over-masque")),
        f("transport", "Transport", listOf("http3", "http2", "fragment")),
        f("sni", "MASQUE SNI"), f("ech", "Encrypted Client Hello (ECH)", bool = true),
        f("scanMode", "Scan mode", listOf("balanced", "turbo", "thorough", "stealth", "ironclad")),
        f("obfuscation", "Obfuscation", listOf("automatic", "none", "light", "balanced", "aggressive")),
        f("fingerprint", "Fingerprint", listOf("chrome", "chrome-pq")),
        f("exitNode", "exit-node", listOf("freedom", "direct")),
        f("exitFinalMask", "exit-node finalMask raw JSON", multiline = true),
        f("exitDialMode", "exit-node dialMode", listOf("default", "AsIs", "UseIP", "UseIPv4", "UseIPv6", "UseIPv4v6", "UseIPv6v4", "ForceIP", "ForceIPv4", "ForceIPv6")),
        f("psiphon", "Psiphon", listOf("off", "inside", "around", "reverse")),
        f("psiphonRegion", "Psiphon region"),
        f("tor", "Tor", listOf("off", "inside", "around", "reverse")),
        f("address", "Address"), f("port", "Port", number = true),
        f("ipVersion", "IP version", listOf("auto", "both", "ipv4", "ipv6")),
        f("mtu", "MTU", number = true), f("quickReconnect", "Quick reconnect", bool = true),
        f("noize", "Noize"), f("other", "Other settings (AETHER_*=value per line)", multiline = true),
        f("identity", "Identity (WARP keys folder)"),
    )
    "policy" -> listOf(
        f("remarks", "Remarks"),
        f("mode", "Policy mode", listOf("leastPing", "fallback", "selector", "random", "roundRobin")),
        f("testUrl", "Test URL"), f("interval", "Interval (seconds)", number = true), f("tolerance", "Tolerance (ms)", number = true),
    )
    "proxychain" -> listOf(f("remarks", "Remarks"))
    "custom" -> listOf(
        f("remarks", "Remarks"),
        f("json", "Custom outbound / config JSON", multiline = true, hint = "Xray outbound, sing-box outbound, or a full config (first usable proxy outbound is used)."),
    )
    else -> listOf(f("remarks", "Remarks"), f("address", "Address"), f("port", "Port", number = true))
}

private fun defaults(type: String): MutableMap<String, String> {
    val out = mutableMapOf(
        "remarks" to when (type) {
            "policy" -> "Policy group"; "proxychain" -> "Proxy chain"; "aether" -> "AETHER"; "custom" -> "Custom outbound"
            else -> type.replaceFirstChar { it.uppercase() }
        },
        "address" to "", "port" to when (type) { "socks" -> "1080"; "http" -> "8080"; "wireguard" -> "2408"; "masque" -> "443"; "aether" -> "0"; else -> "443" },
        "network" to "tcp", "tlsSecurity" to when (type) { "trojan", "masque" -> "tls"; else -> "none" }, "security" to "none",
        "headerType" to "none", "alterId" to "0", "vmessSecurity" to "auto", "encryption" to "none",
        "method" to "aes-256-gcm", "version" to "5", "localAddress" to if (type == "wireguard") "172.16.0.2/32" else "",
        "allowedIps" to "0.0.0.0/0, ::/0", "mtu" to "1280", "keepalive" to "25",
        "protocol" to "masque", "transport" to "http3", "sni" to if (type == "aether") "chatgpt.com" else "",
        "scanMode" to "balanced", "obfuscation" to "automatic", "fingerprint" to if (type == "aether") "chrome" else "",
        "exitNode" to "freedom", "exitDialMode" to "default", "psiphon" to "off", "tor" to "off",
        "ipVersion" to "auto", "mode" to "leastPing", "testUrl" to "https://www.gstatic.com/generate_204",
        "interval" to "180", "tolerance" to "50", "muxConcurrency" to "8", "xudpConcurrency" to "16",
        "fragmentPackets" to "tlshello", "fragmentLength" to "100-200", "fragmentDelay" to "10-20",
        "identity" to if (type == "aether") UUID.randomUUID().toString() else "",
        "json" to "{\n  \"protocol\": \"freedom\",\n  \"tag\": \"custom\"\n}",
    )
    return out
}

fun manualTitle(type: String): String = when (type) {
    "policy" -> "Add [Policy group]"
    "proxychain" -> "Add [Proxy chain]"
    "vmess" -> "Add [VMess]"
    "vless" -> "Add [VLESS]"
    "shadowsocks" -> "Add [Shadowsocks]"
    "socks" -> "Add [SOCKS]"
    "http" -> "Add [HTTP]"
    "trojan" -> "Add [Trojan]"
    "wireguard" -> "Add [WireGuard]"
    "hysteria2" -> "Add [Hysteria2]"
    "masque" -> "Add [MASQUE]"
    "aether" -> "Add Aether config manually"
    "custom" -> "Add [Custom outbound/config]"
    else -> "Add [$type]"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManualField(spec: FieldSpec, value: String, onChange: (String) -> Unit) {
    if (spec.bool) {
        Row(
            Modifier.fillMaxWidth().clickable { onChange(if (value == "true") "false" else "true") }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(spec.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            BridgeSwitch(value == "true", { onChange(it.toString()) })
        }
        return
    }
    if (spec.options != null) {
        var expanded by remember(spec.key) { mutableStateOf(false) }
        ExposedDropdownMenuBox(expanded, { expanded = it }, Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = value.ifEmpty { "(default)" },
                onValueChange = {},
                readOnly = true,
                label = { Text(spec.label) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                singleLine = true,
            )
            DropdownMenu(expanded, { expanded = false }) {
                spec.options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.ifEmpty { "(default)" }) },
                        onClick = { onChange(option); expanded = false },
                    )
                }
            }
        }
        return
    }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(spec.label) },
        supportingText = spec.hint?.let { { Text(it) } },
        modifier = Modifier.fillMaxWidth().then(if (spec.multiline) Modifier.heightIn(min = 110.dp) else Modifier),
        singleLine = !spec.multiline,
        minLines = if (spec.multiline) 4 else 1,
        keyboardOptions = KeyboardOptions(keyboardType = if (spec.number) KeyboardType.Number else KeyboardType.Text),
    )
}

@Composable
fun ManualEditorPage(model: AppModel, type: String, existing: Server?, onBack: () -> Unit) {
    val initial = remember(existing?.id, type) {
        val base = defaults(type)
        if (existing != null) base.putAll(PattngProfiles.decode(existing.link).second)
        base
    }
    val fields = remember(existing?.id, type) { mutableStateMapOf<String, String>().apply { putAll(initial) } }
    var memberQuery by remember { mutableStateOf("") }
    var registerMode by remember { mutableStateOf("all") }
    val members = fields["members"].orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
    val isGroup = type == "policy" || type == "proxychain"

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
            BackAction(onBack)
            Column(Modifier.weight(1f)) {
                Text(if (existing == null) manualTitle(type) else "Edit ${manualTitle(type).removePrefix("Add ")}", style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 24.sp))
                Text(stringResource(R.string.manual_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (type == "aether") {
                BridgeCard {
                    Text(stringResource(R.string.aether_keys_title), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.aether_keys_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    ManualField(f("registerMode", "Register mode", listOf("all", "masque", "wg", "gool", "gool-classic", "mim")), registerMode) { registerMode = it }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryButton(stringResource(R.string.aether_get_keys), {
                            model.registerAetherKeys(fields.toMap(), registerMode)
                        }, Modifier.weight(1f), enabled = !model.aetherBusy)
                        PrimaryButton(stringResource(R.string.aether_scan), {
                            model.scanAether(fields.toMap())
                        }, Modifier.weight(1f), enabled = !model.aetherBusy)
                    }
                    if (model.aetherBusy) {
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.aether_working), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            BridgeCard {
                specs(type).forEachIndexed { index, spec ->
                    if (index > 0) Spacer(Modifier.height(8.dp))
                    ManualField(spec, fields[spec.key].orEmpty()) { fields[spec.key] = it }
                }
            }
            if (isGroup) {
                BridgeCard {
                    Text(stringResource(R.string.group_members), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(if (type == "policy") R.string.policy_members_hint else R.string.chain_members_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(memberQuery, { memberQuery = it }, label = { Text(stringResource(R.string.search_configs)) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Spacer(Modifier.height(8.dp))
                    val candidates = model.servers.filter {
                        it.id != existing?.id && (memberQuery.isBlank() || it.name.contains(memberQuery, ignoreCase = true))
                    }
                    if (candidates.isEmpty()) {
                        Text(stringResource(R.string.no_configs_yet), style = MaterialTheme.typography.bodySmall)
                    }
                    candidates.forEach { server ->
                        val order = members.indexOf(server.id)
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                val next = if (order >= 0) members - server.id else members + server.id
                                fields["members"] = next.joinToString(",")
                            }.padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(order >= 0, { checked ->
                                val next = if (checked) members + server.id else members - server.id
                                fields["members"] = next.distinct().joinToString(",")
                            })
                            Column(Modifier.weight(1f)) {
                                Text(server.name, style = MaterialTheme.typography.bodyMedium)
                                Text(PattngProfiles.typeOf(server.link) ?: server.link.substringBefore("://"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (order >= 0) {
                                Text("${order + 1}", style = MaterialTheme.typography.labelLarge)
                                Spacer(Modifier.width(6.dp))
                                Text("↑", Modifier.clickable {
                                    if (order > 0) {
                                        val next = members.toMutableList(); val item = next.removeAt(order); next.add(order - 1, item)
                                        fields["members"] = next.joinToString(",")
                                    }
                                }.padding(6.dp))
                                Text("↓", Modifier.clickable {
                                    if (order < members.lastIndex) {
                                        val next = members.toMutableList(); val item = next.removeAt(order); next.add(order + 1, item)
                                        fields["members"] = next.joinToString(",")
                                    }
                                }.padding(6.dp))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton(stringResource(R.string.cancel), onBack, Modifier.weight(1f))
            PrimaryButton(stringResource(R.string.save), {
                if (model.saveManualProfile(type, fields.toMap(), existing)) onBack()
            }, Modifier.weight(1f))
        }
    }
}
