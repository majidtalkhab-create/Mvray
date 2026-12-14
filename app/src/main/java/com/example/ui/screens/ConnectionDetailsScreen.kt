package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.core.model.ConnectionStats
import com.example.core.model.PublicIpInfo
import com.example.core.model.ServerConfig
import com.example.core.model.VpnConnectionState
import com.example.core.model.VpnSettings
import com.example.core.security.LogSanitizer
import com.example.core.util.FormatUtils
import com.example.ui.components.ThroughputSparklineCard
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalEmerald

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionDetailsScreen(
    connectionState: VpnConnectionState,
    activeServer: ServerConfig?,
    stats: ConnectionStats,
    publicIp: PublicIpInfo,
    settings: VpnSettings,
    sanitizedLogs: List<String>,
    sanitizedXrayJson: String,
    onBack: () -> Unit,
    onCopiedNotice: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("جزئیات اتصال و تونل") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("details_back_button")) {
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
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    ThroughputSparklineCard(
                        downloadHistoryKbps = stats.downloadHistoryKbps,
                        uploadHistoryKbps = stats.uploadHistoryKbps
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
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("پارامترهای شبکه و تونل TUN", style = MaterialTheme.typography.titleMedium)
                            DetailRow("وضعیت سرویس", when (connectionState) {
                                is VpnConnectionState.Connected -> "متصل"
                                is VpnConnectionState.Connecting -> "در حال اتصال"
                                is VpnConnectionState.Disconnecting -> "در حال قطع اتصال"
                                is VpnConnectionState.Error -> "خطا"
                                VpnConnectionState.Disconnected -> "قطع شده"
                            })
                            DetailRow("موتور اجرا", stats.engineModeLabel)
                            DetailRow("سرور فعال", activeServer?.name ?: "انتخاب نشده")
                            DetailRow(
                                "کشور IP کانفیگ",
                                activeServer?.let { "${it.countryInfo.flagEmoji} ${it.countryLocationLabel}" } ?: "—"
                            )
                            DetailRow(
                                "IP سرور کانفیگ",
                                activeServer?.let { it.resolvedIp.ifBlank { it.address } } ?: "—"
                            )
                            DetailRow(
                                "پروتکل / انتقال",
                                activeServer?.let { "${it.protocol.displayName} • ${it.transport.label} • ${it.security.label}" } ?: "—"
                            )
                            DetailRow("شناسه محرمانه", LogSanitizer.maskCredential(activeServer?.credential.orEmpty()))
                            DetailRow("آدرس TUN IPv4", stats.tunAddressV4)
                            DetailRow("آدرس TUN IPv6", if (settings.ipv6Enabled) stats.tunAddressV6 else "غیرفعال")
                            DetailRow("DNS فعال", "${settings.dnsServerPrimary}, ${settings.dnsServerSecondary}")
                            DetailRow("جلوگیری از نشت DNS", if (settings.dnsLeakProtection) "فعال" else "غیرفعال")
                            DetailRow("حالت مسیریابی", settings.routingMode.titleFa)
                            DetailRow("Kill Switch", if (settings.killSwitchEnabled) "فعال (بدون Bypass)" else "غیرفعال")
                            DetailRow(
                                "Fragmentation",
                                if (settings.fragmentationEnabled) "${settings.fragmentPackets} (${settings.fragmentLength})" else "غیرفعال"
                            )
                            DetailRow("IP عمومی", "${publicIp.ip} ${if (publicIp.country.isNotBlank()) "(${publicIp.country})" else ""}")
                            DetailRow("حجم کل نشست", "↓ ${FormatUtils.formatBytes(stats.totalDownloadBytes)}  ↑ ${FormatUtils.formatBytes(stats.totalUploadBytes)}")
                        }
                    }
                }

                // Sanitized Event Logs
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("گزارش رویدادهای امن (بدون اطلاعات حساس)", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.background,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (sanitizedLogs.isEmpty()) {
                                        Text(
                                            text = "هنوز رویدادی ثبت نشده است. پس از برقراری اتصال، مراحل راه‌اندازی TUN و Xray اینجا نمایش داده می‌شود.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        sanitizedLogs.takeLast(14).forEach { line ->
                                            Text(
                                                text = line,
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                                color = SignalEmerald
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Sanitized Compiled Xray JSON Inspector
                if (sanitizedXrayJson.isNotBlank()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("خروجی کامپایل‌شده Xray JSON (ایمن)", style = MaterialTheme.typography.titleMedium)
                                    TextButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(sanitizedXrayJson))
                                            onCopiedNotice("کانفیگ Xray JSON (با مخفی‌سازی کلیدها) کپی شد.")
                                        },
                                        modifier = Modifier.testTag("copy_xray_json_button")
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("کپی")
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.background,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                ) {
                                    Text(
                                        text = sanitizedXrayJson,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        color = ElectricCyan,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFamily),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }
}
