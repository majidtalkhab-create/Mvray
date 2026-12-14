package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.model.CountryMapper
import com.example.core.model.SecurityType
import com.example.core.model.ServerConfig
import com.example.core.model.TransportType
import com.example.core.model.VpnProtocol
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalEmerald
import com.example.ui.theme.WarmAmber

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddConfigScreen(
    onBack: () -> Unit,
    onOpenQrScanner: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    onImportRawText: (String, String) -> Unit,
    onSaveManualServer: (ServerConfig) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var selectedTab by remember { mutableIntStateOf(0) }

    // Zero-permission SAF launchers for JSON and Text config files
    fun readUriContent(uri: Uri?, groupLabel: String) {
        if (uri == null) return
        try {
            val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (content.isBlank()) {
                onShowMessage("فایل انتخاب‌شده خالی است.")
            } else {
                onImportRawText(content, groupLabel)
            }
        } catch (e: Exception) {
            onShowMessage("خطا در خواندن فایل: ${e.localizedMessage ?: "نامشخص"}")
        }
    }

    val jsonFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> readUriContent(uri, "فایل JSON") }

    val textFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> readUriContent(uri, "فایل متنی") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("افزودن کانفیگ جدید") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("add_config_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "بازگشت")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
            ) {
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("وارد کردن سریع") },
                        icon = { Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("افزودن دستی") },
                        icon = { Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                }

                if (selectedTab == 0) {
                    QuickImportTab(
                        onPasteClipboard = {
                            val clip = clipboard.getText()?.text.orEmpty()
                            if (clip.isBlank()) {
                                onShowMessage("کلیپ‌بورد خالی است.")
                            } else {
                                onImportRawText(clip, "عمومی")
                            }
                        },
                        onScanQr = onOpenQrScanner,
                        onPickJson = { jsonFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        onPickText = { textFileLauncher.launch(arrayOf("text/plain", "*/*")) },
                        onOpenSubscriptions = onOpenSubscriptions,
                        onImportText = onImportRawText
                    )
                } else {
                    ManualConfigFormTab(onSaveManualServer = onSaveManualServer)
                }
            }
        }
    }
}

@Composable
private fun QuickImportTab(
    onPasteClipboard: () -> Unit,
    onScanQr: () -> Unit,
    onPickJson: () -> Unit,
    onPickText: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    onImportText: (String, String) -> Unit
) {
    var rawText by remember { mutableStateOf("") }
    var groupName by remember { mutableStateOf("عمومی") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "روش‌های وارد کردن کانفیگ",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ImportMethodCard(
                    title = "اسکن QR Code",
                    subtitle = "دوربین زنده",
                    icon = Icons.Rounded.QrCodeScanner,
                    accent = SignalEmerald,
                    onClick = onScanQr,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("import_qr_button")
                )
                ImportMethodCard(
                    title = "از کلیپ‌بورد",
                    subtitle = "چسباندن فوری",
                    icon = Icons.Rounded.ContentPaste,
                    accent = ElectricCyan,
                    onClick = onPasteClipboard,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("import_clipboard_button")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ImportMethodCard(
                    title = "فایل Xray JSON",
                    subtitle = "ورود فایل .json",
                    icon = Icons.Rounded.Code,
                    accent = WarmAmber,
                    onClick = onPickJson,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("import_json_file_button")
                )
                ImportMethodCard(
                    title = "فایل متنی",
                    subtitle = "لیست لینک‌ها (.txt)",
                    icon = Icons.Rounded.Description,
                    accent = ElectricCyan,
                    onClick = onPickText,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("import_text_file_button")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            ImportMethodCard(
                title = "دریافت از Subscription URL",
                subtitle = "افزودن لینک اشتراک و همگام‌سازی خودکار سرورها",
                icon = Icons.Rounded.Link,
                accent = SignalEmerald,
                onClick = onOpenSubscriptions,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("import_subscription_button")
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "وارد کردن لینک یا Xray JSON",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "پشتیبانی از vless:// ، vmess:// ، trojan:// ، ss:// ، socks:// ، http:// و ساختار کامل Xray JSON (چند لینک در خطوط جداگانه نیز پشتیبانی می‌شود).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = rawText,
                        onValueChange = { rawText = it },
                        label = { Text("متن لینک یا JSON") },
                        placeholder = { Text("vless://uuid@host:443?security=reality&...") },
                        minLines = 5,
                        maxLines = 9,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("paste_config_input")
                    )
                    OutlinedTextField(
                        value = groupName,
                        onValueChange = { groupName = it },
                        label = { Text("نام گروه / دسته‌بندی") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onImportText(rawText, groupName.ifBlank { "عمومی" }) },
                        enabled = rawText.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("validate_and_import_button")
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("اعتبارسنجی و ذخیره کانفیگ")
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportMethodCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(26.dp)
            )
            Column {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ManualConfigFormTab(
    onSaveManualServer: (ServerConfig) -> Unit
) {
    val editableProtocols = remember {
        listOf(
            VpnProtocol.VLESS,
            VpnProtocol.VMESS,
            VpnProtocol.TROJAN,
            VpnProtocol.SHADOWSOCKS,
            VpnProtocol.SOCKS,
            VpnProtocol.HTTP
        )
    }

    var protocol by remember { mutableStateOf(VpnProtocol.VLESS) }
    var name by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var portText by remember { mutableStateOf("443") }
    var credential by remember { mutableStateOf("") }
    var method by remember { mutableStateOf("none") }
    var transport by remember { mutableStateOf(TransportType.TCP) }
    var security by remember { mutableStateOf(SecurityType.TLS) }
    var sni by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    var path by remember { mutableStateOf("") }
    var grpcServiceName by remember { mutableStateOf("") }
    var flow by remember { mutableStateOf("") }
    var fingerprint by remember { mutableStateOf("chrome") }
    var realityPbk by remember { mutableStateOf("") }
    var realitySid by remember { mutableStateOf("") }
    var groupName by remember { mutableStateOf("دستی") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("پروتکل اتصال", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(editableProtocols) { item ->
                    FilterChip(
                        selected = protocol == item,
                        onClick = {
                            protocol = item
                            method = when (item) {
                                VpnProtocol.VLESS -> "none"
                                VpnProtocol.VMESS -> "auto"
                                VpnProtocol.SHADOWSOCKS -> "aes-256-gcm"
                                else -> ""
                            }
                        },
                        label = { Text(item.displayName) }
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("نام سرور (مثلاً آلمان ۱)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("manual_server_name_input")
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("آدرس سرور (Domain / IP)") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(2f)
                        .testTag("manual_server_host_input")
                )
                OutlinedTextField(
                    value = portText,
                    onValueChange = { portText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("پورت") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("manual_server_port_input")
                )
            }
        }

        item {
            val credLabel = when (protocol) {
                VpnProtocol.VLESS, VpnProtocol.VMESS -> "شناسه UUID"
                VpnProtocol.TROJAN, VpnProtocol.SHADOWSOCKS -> "رمز عبور (Password)"
                else -> "احراز هویت (اختیاری - user:pass)"
            }
            OutlinedTextField(
                value = credential,
                onValueChange = { credential = it },
                label = { Text(credLabel) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("manual_server_credential_input")
            )
        }

        if (protocol == VpnProtocol.SHADOWSOCKS || protocol == VpnProtocol.VMESS) {
            item {
                OutlinedTextField(
                    value = method,
                    onValueChange = { method = it },
                    label = {
                        Text(
                            if (protocol == VpnProtocol.SHADOWSOCKS) "روش رمزنگاری (مثلاً aes-256-gcm یا chacha20-ietf-poly1305)"
                            else "الگوریتم رمزنگاری (auto / aes-128-gcm)"
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (protocol in setOf(VpnProtocol.VLESS, VpnProtocol.VMESS, VpnProtocol.TROJAN)) {
            item {
                Text("لایه انتقال (Transport)", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(TransportType.entries) { tr ->
                        FilterChip(
                            selected = transport == tr,
                            onClick = { transport = tr },
                            label = { Text(tr.label) }
                        )
                    }
                }
            }

            item {
                Text("امنیت لایه انتقال (TLS / REALITY)", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecurityType.entries.forEach { sec ->
                        FilterChip(
                            selected = security == sec,
                            onClick = { security = sec },
                            label = { Text(sec.label) }
                        )
                    }
                }
            }

            if (security != SecurityType.NONE) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = sni,
                            onValueChange = { sni = it },
                            label = { Text("SNI") },
                            singleLine = true,
                            modifier = Modifier.weight(1.4f)
                        )
                        OutlinedTextField(
                            value = fingerprint,
                            onValueChange = { fingerprint = it },
                            label = { Text("Fingerprint") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (security == SecurityType.REALITY) {
                item {
                    OutlinedTextField(
                        value = realityPbk,
                        onValueChange = { realityPbk = it },
                        label = { Text("REALITY Public Key (pbk)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        value = realitySid,
                        onValueChange = { realitySid = it },
                        label = { Text("REALITY Short ID (sid)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (protocol == VpnProtocol.VLESS) {
                item {
                    OutlinedTextField(
                        value = flow,
                        onValueChange = { flow = it },
                        label = { Text("Flow (مثلاً xtls-rprx-vision)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (transport == TransportType.WEBSOCKET || transport == TransportType.HTTP_UPGRADE || transport == TransportType.XHTTP) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = host,
                            onValueChange = { host = it },
                            label = { Text("Host Header") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = path,
                            onValueChange = { path = it },
                            label = { Text("Path (مثلاً /ws)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (transport == TransportType.GRPC) {
                item {
                    OutlinedTextField(
                        value = grpcServiceName,
                        onValueChange = { grpcServiceName = it },
                        label = { Text("gRPC Service Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = groupName,
                onValueChange = { groupName = it },
                label = { Text("گروه / دسته‌بندی") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = {
                    val port = portText.toIntOrNull() ?: -1
                    val finalName = name.trim().ifBlank { "${protocol.displayName} ${address.trim()}" }
                    val server = ServerConfig(
                        name = finalName,
                        protocol = protocol,
                        address = address.trim(),
                        port = port,
                        credential = credential.trim(),
                        method = method.trim(),
                        transport = transport,
                        security = security,
                        sni = sni.trim(),
                        host = host.trim(),
                        path = path.trim(),
                        grpcServiceName = grpcServiceName.trim(),
                        flow = flow.trim(),
                        fingerprint = fingerprint.trim().ifBlank { "chrome" },
                        realityPublicKey = realityPbk.trim(),
                        realityShortId = realitySid.trim(),
                        groupName = groupName.trim().ifBlank { "دستی" },
                        countryCode = CountryMapper.inferCountryCode(finalName, address.trim())
                    )
                    onSaveManualServer(server)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("save_manual_server_button")
            ) {
                Text("ذخیره سرور")
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
