package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.model.AppLanguage
import com.example.core.model.RoutingMode
import com.example.core.model.ThemeMode
import com.example.core.model.VpnSettings
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalEmerald

@Composable
fun SettingsScreen(
    settings: VpnSettings,
    onThemeModeChange: (ThemeMode) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onKillSwitchChange: (Boolean) -> Unit,
    onIpv6Change: (Boolean) -> Unit,
    onDnsLeakProtectionChange: (Boolean) -> Unit,
    onSaveDns: (String, String) -> Unit,
    onRoutingModeChange: (RoutingMode) -> Unit,
    onFragmentationChange: (Boolean, String, String, String) -> Unit,
    onAutoUpdateSubsChange: (Boolean) -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var dnsPrimary by remember(settings.dnsServerPrimary) { mutableStateOf(settings.dnsServerPrimary) }
    var dnsSecondary by remember(settings.dnsServerSecondary) { mutableStateOf(settings.dnsServerSecondary) }
    var fragPackets by remember(settings.fragmentPackets) { mutableStateOf(settings.fragmentPackets) }
    var fragLength by remember(settings.fragmentLength) { mutableStateOf(settings.fragmentLength) }
    var fragInterval by remember(settings.fragmentInterval) { mutableStateOf(settings.fragmentInterval) }

    Box(
        modifier = modifier.fillMaxSize(),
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
                Text(
                    text = "تنظیمات اپلیکیشن و هسته VPN",
                    style = MaterialTheme.typography.headlineSmall
                )
            }

            // 1. Appearance & Language
            item {
                SettingsSectionCard(title = "ظاهر و زبان", icon = Icons.Rounded.DarkMode) {
                    Text("پوسته نمایشی", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                label = { Text(mode.titleFa) },
                                modifier = Modifier.testTag("theme_${mode.id}")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("جهت و زبان رابط کاربری", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = settings.language == lang,
                                onClick = { onLanguageChange(lang) },
                                label = { Text(lang.title) }
                            )
                        }
                    }
                }
            }

            // 2. Kill Switch & Security
            item {
                SettingsSectionCard(title = "امنیت و Kill Switch", icon = Icons.Rounded.Security) {
                    SettingsSwitchRow(
                        title = "فعال‌سازی Kill Switch",
                        subtitle = "جلوگیری از دور زدن تونل (عدم اجازه Bypass) و مسدودسازی نشت ترافیک در حالت VPN",
                        checked = settings.killSwitchEnabled,
                        onCheckedChange = onKillSwitchChange,
                        testTag = "kill_switch_toggle"
                    )
                    SettingsSwitchRow(
                        title = "جلوگیری از نشت DNS",
                        subtitle = "اجبار تمام درخواست‌های DNS از طریق DNS امن تونل و غیرفعال‌سازی Fallback",
                        checked = settings.dnsLeakProtection,
                        onCheckedChange = onDnsLeakProtectionChange,
                        testTag = "dns_leak_toggle"
                    )
                    SettingsSwitchRow(
                        title = "پشتیبانی از IPv6",
                        subtitle = "مسیریابی ترافیک IPv6 روی رابط TUN (fd00:10::2/126)",
                        checked = settings.ipv6Enabled,
                        onCheckedChange = onIpv6Change,
                        testTag = "ipv6_toggle"
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("تنظیمات Always-On VPN در سیستم‌عامل اندروید")
                    }
                }
            }

            // 3. DNS Configuration
            item {
                SettingsSectionCard(title = "تنظیمات DNS", icon = Icons.Rounded.Dns) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = dnsPrimary == "1.1.1.1",
                            onClick = {
                                dnsPrimary = "1.1.1.1"
                                dnsSecondary = "1.0.0.1"
                                onSaveDns(dnsPrimary, dnsSecondary)
                            },
                            label = { Text("Cloudflare") }
                        )
                        FilterChip(
                            selected = dnsPrimary == "8.8.8.8",
                            onClick = {
                                dnsPrimary = "8.8.8.8"
                                dnsSecondary = "8.8.4.4"
                                onSaveDns(dnsPrimary, dnsSecondary)
                            },
                            label = { Text("Google") }
                        )
                        FilterChip(
                            selected = dnsPrimary == "9.9.9.9",
                            onClick = {
                                dnsPrimary = "9.9.9.9"
                                dnsSecondary = "149.112.112.112"
                                onSaveDns(dnsPrimary, dnsSecondary)
                            },
                            label = { Text("Quad9") }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = dnsPrimary,
                            onValueChange = { dnsPrimary = it },
                            label = { Text("DNS اصلی") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = dnsSecondary,
                            onValueChange = { dnsSecondary = it },
                            label = { Text("DNS پشتیبان") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Button(
                        onClick = { onSaveDns(dnsPrimary, dnsSecondary) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("ذخیره DNS سفارشی")
                    }
                }
            }

            // 4. Routing Rules
            item {
                SettingsSectionCard(title = "قوانین مسیریابی (Routing)", icon = Icons.Rounded.Route) {
                    RoutingMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onRoutingModeChange(mode) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.routingMode == mode,
                                onClick = { onRoutingModeChange(mode) }
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(mode.titleFa, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    mode.subtitleFa,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 5. Fragmentation & Subscriptions
            item {
                SettingsSectionCard(title = "Fragmentation و همگام‌سازی", icon = Icons.Rounded.Tune) {
                    SettingsSwitchRow(
                        title = "تکه‌تکه‌سازی بسته‌ها (Xray Fragment)",
                        subtitle = "افزودن outbound فرگمنت برای بهبود عبور از محدودیت‌های DPI در هسته Xray",
                        checked = settings.fragmentationEnabled,
                        onCheckedChange = { enabled ->
                            onFragmentationChange(enabled, fragPackets, fragLength, fragInterval)
                        },
                        testTag = "fragmentation_toggle"
                    )
                    if (settings.fragmentationEnabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = fragPackets,
                                onValueChange = {
                                    fragPackets = it
                                    onFragmentationChange(true, it, fragLength, fragInterval)
                                },
                                label = { Text("Packets") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = fragLength,
                                onValueChange = {
                                    fragLength = it
                                    onFragmentationChange(true, fragPackets, it, fragInterval)
                                },
                                label = { Text("Length") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = fragInterval,
                                onValueChange = {
                                    fragInterval = it
                                    onFragmentationChange(true, fragPackets, fragLength, it)
                                },
                                label = { Text("Interval") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    SettingsSwitchRow(
                        title = "بروزرسانی خودکار اشتراک‌ها",
                        subtitle = "همگام‌سازی خودکار لینک‌های Subscription هنگام باز شدن برنامه",
                        checked = settings.autoUpdateSubscriptions,
                        onCheckedChange = onAutoUpdateSubsChange,
                        testTag = "auto_update_subs_toggle"
                    )
                }
            }

            // 6. About Us Link
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(onClick = onOpenAbout)
                        .testTag("settings_about_card"),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Info, contentDescription = null, tint = SignalEmerald)
                            Column {
                                Text("درباره نورری VPN", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "معماری امنیت، پروتکل‌های پشتیبانی‌شده و نسخه برنامه",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(Icons.Rounded.ChevronLeft, contentDescription = null)
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = ElectricCyan)
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
