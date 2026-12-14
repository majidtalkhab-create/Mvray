package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.ServerConfig
import com.example.core.model.ServerSortOption
import com.example.core.model.VpnConnectionState
import com.example.core.parser.ConfigParser
import com.example.core.util.FormatUtils
import com.example.ui.components.CountryFlagAvatar
import com.example.ui.components.EmptyStateBanner
import com.example.ui.components.PingChip
import com.example.ui.components.ProtocolBadge
import com.example.ui.theme.CoralRed
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalEmerald
import com.example.ui.viewmodel.ServerListUiState

@Composable
fun ServerListScreen(
    uiState: ServerListUiState,
    activeServerId: String?,
    connectionState: VpnConnectionState,
    onSelectServer: (ServerConfig) -> Unit,
    onTestServerPing: (ServerConfig) -> Unit,
    onTestAllPings: () -> Unit,
    onDetectServerCountry: (ServerConfig) -> Unit,
    onDetectAllCountries: () -> Unit,
    onRemoveDuplicates: () -> Unit,
    onRenameServer: (ServerConfig, String, String) -> Unit,
    onDeleteServer: (ServerConfig) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectGroup: (String) -> Unit,
    onSelectSort: (ServerSortOption) -> Unit,
    onOpenAddConfig: () -> Unit,
    onCopiedNotice: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var serverToEdit by remember { mutableStateOf<ServerConfig?>(null) }
    var serverToDelete by remember { mutableStateOf<ServerConfig?>(null) }
    val clipboard = LocalClipboardManager.current

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .padding(horizontal = 16.dp)
        ) {
            // Top bar title + Sort + Deduplicate + Test All
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "مدیریت سرورها",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${uiState.filteredServers.size} از ${uiState.allServers.size} سرور",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onDetectAllCountries,
                        enabled = !uiState.isDetectingCountries && uiState.filteredServers.isNotEmpty(),
                        modifier = Modifier.testTag("detect_all_countries_button")
                    ) {
                        if (uiState.isDetectingCountries) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = "تشخیص کشور IP همه سرورها",
                                tint = ElectricCyan
                            )
                        }
                    }
                    IconButton(
                        onClick = onRemoveDuplicates,
                        modifier = Modifier.testTag("deduplicate_servers_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CleaningServices,
                            contentDescription = "حذف کانفیگ‌های تکراری"
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { sortMenuExpanded = true },
                            modifier = Modifier.testTag("sort_servers_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sort,
                                contentDescription = "مرتب‌سازی سرورها"
                            )
                        }
                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false }
                        ) {
                            ServerSortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(option.titleFa) },
                                    onClick = {
                                        onSelectSort(option)
                                        sortMenuExpanded = false
                                    },
                                    trailingIcon = if (uiState.sortOption == option) {
                                        {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = SignalEmerald,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    } else null
                                )
                            }
                        }
                    }
                }
            }

            // Search bar
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("جستجو بر اساس نام، کشور، آدرس یا پروتکل…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("server_search_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Group filter chips + Test All button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(uiState.groups) { group ->
                        FilterChip(
                            selected = uiState.selectedGroup == group,
                            onClick = { onSelectGroup(group) },
                            label = { Text(group) }
                        )
                    }
                }

                OutlinedButton(
                    onClick = onTestAllPings,
                    enabled = !uiState.isTestingAll && uiState.filteredServers.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("test_all_pings_button")
                ) {
                    if (uiState.isTestingAll) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("تست همه", style = MaterialTheme.typography.labelMedium)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Server List
            if (uiState.filteredServers.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateBanner(
                        icon = Icons.Rounded.Dns,
                        title = if (uiState.allServers.isEmpty()) "لیست سرورها خالی است" else "سروری با این فیلتر یافت نشد",
                        description = if (uiState.allServers.isEmpty()) {
                            "کانفیگ VLESS، VMess، Trojan، Shadowsocks یا لینک اشتراک خود را وارد کنید."
                        } else {
                            "عبارت جستجو یا دسته‌بندی انتخاب‌شده را تغییر دهید."
                        },
                        actionLabel = "افزودن کانفیگ جدید",
                        onActionClick = onOpenAddConfig
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(uiState.filteredServers, key = { it.id }) { server ->
                        val isSelected = server.id == activeServerId
                        val isConnectedHere = connectionState is VpnConnectionState.Connected &&
                            connectionState.serverId == server.id
                        val isTesting = server.id in uiState.testingServerIds
                        val isDetectingGeo = server.id in uiState.detectingGeoServerIds

                        ServerCardItem(
                            server = server,
                            isSelected = isSelected,
                            isConnected = isConnectedHere,
                            isTesting = isTesting,
                            isDetectingGeo = isDetectingGeo,
                            onSelect = { onSelectServer(server) },
                            onTestPing = { onTestServerPing(server) },
                            onDetectCountry = { onDetectServerCountry(server) },
                            onEdit = { serverToEdit = server },
                            onCopy = {
                                val exported = ConfigParser.exportToUri(server)
                                clipboard.setText(AnnotatedString(exported))
                                onCopiedNotice("لینک کانفیگ در کلیپ‌بورد کپی شد.")
                            },
                            onDelete = { serverToDelete = server }
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = onOpenAddConfig,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("add_server_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "افزودن سرور جدید")
        }
    }

    // Rename / Edit Group Dialog
    serverToEdit?.let { editing ->
        var nameInput by remember(editing.id) { mutableStateOf(editing.name) }
        var groupInput by remember(editing.id) { mutableStateOf(editing.groupName) }
        AlertDialog(
            onDismissRequest = { serverToEdit = null },
            title = { Text("ویرایش مشخصات سرور") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("نام سرور") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = groupInput,
                        onValueChange = { groupInput = it },
                        label = { Text("دسته‌بندی / گروه") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRenameServer(editing, nameInput, groupInput)
                        serverToEdit = null
                    }
                ) { Text("ذخیره") }
            },
            dismissButton = {
                TextButton(onClick = { serverToEdit = null }) { Text("انصراف") }
            }
        )
    }

    // Confirm Delete Dialog
    serverToDelete?.let { deleting ->
        AlertDialog(
            onDismissRequest = { serverToDelete = null },
            title = { Text("حذف سرور") },
            text = { Text("آیا از حذف سرور «${deleting.name}» اطمینان دارید؟") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteServer(deleting)
                        serverToDelete = null
                    }
                ) { Text("حذف", color = CoralRed) }
            },
            dismissButton = {
                TextButton(onClick = { serverToDelete = null }) { Text("انصراف") }
            }
        )
    }
}

@Composable
private fun ServerCardItem(
    server: ServerConfig,
    isSelected: Boolean,
    isConnected: Boolean,
    isTesting: Boolean,
    isDetectingGeo: Boolean,
    onSelect: () -> Unit,
    onTestPing: () -> Unit,
    onDetectCountry: () -> Unit,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onSelect)
            .testTag("server_item_${server.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.surfaceContainerHigh
            else MaterialTheme.colorScheme.surfaceContainer
        ),
        border = BorderStroke(
            width = if (isSelected || isConnected) 1.5.dp else 1.dp,
            color = when {
                isConnected -> SignalEmerald
                isSelected -> ElectricCyan
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CountryFlagAvatar(
                    flagEmoji = server.countryInfo.flagEmoji,
                    isActive = isConnected || isSelected
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = server.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isConnected) {
                            ProtocolBadge("متصل", SignalEmerald)
                        } else if (isSelected) {
                            ProtocolBadge("پیش‌فرض", ElectricCyan)
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isDetectingGeo) {
                            "در حال تشخیص کشور IP…"
                        } else {
                            "${server.countryLocationLabel} • ${server.resolvedIp.ifBlank { server.address }}:${server.port}"
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = if (isDetectingGeo) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                PingChip(pingMs = server.pingMs, isTesting = isTesting)

                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "گزینه‌های سرور"
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("تست اتصال (Ping)") },
                            leadingIcon = { Icon(Icons.Rounded.NetworkCheck, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onTestPing()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("تشخیص کشور IP کانفیگ") },
                            leadingIcon = { Icon(Icons.Rounded.Public, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onDetectCountry()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("ویرایش نام و گروه") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("کپی لینک کانفیگ") },
                            leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onCopy()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("حذف سرور", color = CoralRed) },
                            leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = CoralRed) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ProtocolBadge(server.protocol.displayName, ElectricCyan)
                    ProtocolBadge(server.transport.label, MaterialTheme.colorScheme.onSurfaceVariant)
                    if (server.security.wireValue != "none") {
                        ProtocolBadge(server.security.label, SignalEmerald)
                    }
                }
                Text(
                    text = if (server.bytesUsed > 0) {
                        "مصرف: ${FormatUtils.formatBytes(server.bytesUsed)}"
                    } else {
                        "آخرین اتصال: ${FormatUtils.formatTimestamp(server.lastConnectedAt)}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
