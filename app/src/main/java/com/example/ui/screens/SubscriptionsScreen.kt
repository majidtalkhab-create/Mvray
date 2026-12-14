package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.SubscriptionItem
import com.example.core.security.LogSanitizer
import com.example.core.util.FormatUtils
import com.example.ui.components.EmptyStateBanner
import com.example.ui.components.ProtocolBadge
import com.example.ui.theme.CoralRed
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SignalEmerald

@Composable
fun SubscriptionsScreen(
    subscriptions: List<SubscriptionItem>,
    isRefreshing: Boolean,
    onAddSubscription: (String, String, Boolean) -> Unit,
    onRefreshSubscription: (SubscriptionItem) -> Unit,
    onRefreshAll: () -> Unit,
    onToggleAutoUpdate: (SubscriptionItem, Boolean) -> Unit,
    onDeleteSubscription: (SubscriptionItem) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var subToDelete by remember { mutableStateOf<SubscriptionItem?>(null) }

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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "مدیریت اشتراک‌ها",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "لینک‌های Subscription به صورت رمزنگاری‌شده ذخیره می‌شوند",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (subscriptions.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onRefreshAll,
                        enabled = !isRefreshing,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("refresh_all_subs_button")
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("بروزرسانی همه")
                    }
                }
            }

            if (subscriptions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyStateBanner(
                        icon = Icons.Rounded.Link,
                        title = "اشتراکی ثبت نشده است",
                        description = "لینک Subscription سرویس‌دهنده خود را اضافه کنید تا سرورها به صورت خودکار دریافت و بروزرسانی شوند.",
                        actionLabel = "افزودن لینک اشتراک",
                        onActionClick = { showAddDialog = true }
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(subscriptions, key = { it.id }) { sub ->
                        SubscriptionCard(
                            item = sub,
                            isRefreshing = isRefreshing,
                            onRefresh = { onRefreshSubscription(sub) },
                            onToggleAuto = { onToggleAutoUpdate(sub, it) },
                            onDelete = { subToDelete = sub }
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("add_subscription_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "افزودن اشتراک جدید")
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        var autoUpdate by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("افزودن Subscription URL") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("نام اشتراک") },
                        placeholder = { Text("مثلاً اشتراک اصلی") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sub_name_input")
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("آدرس لینک اشتراک (HTTPS)") },
                        placeholder = { Text("https://example.com/sub/...") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sub_url_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("بروزرسانی خودکار دوره‌ای", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = autoUpdate, onCheckedChange = { autoUpdate = it })
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = url.isNotBlank(),
                    onClick = {
                        onAddSubscription(name, url, autoUpdate)
                        showAddDialog = false
                    },
                    modifier = Modifier.testTag("confirm_add_sub_button")
                ) { Text("دریافت و ذخیره") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("انصراف") }
            }
        )
    }

    subToDelete?.let { sub ->
        AlertDialog(
            onDismissRequest = { subToDelete = null },
            title = { Text("حذف اشتراک") },
            text = { Text("با حذف «${sub.name}»، تمام سرورهای متصل به این اشتراک نیز حذف خواهند شد.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSubscription(sub)
                        subToDelete = null
                    }
                ) { Text("حذف", color = CoralRed) }
            },
            dismissButton = {
                TextButton(onClick = { subToDelete = null }) { Text("انصراف") }
            }
        )
    }
}

@Composable
private fun SubscriptionCard(
    item: SubscriptionItem,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onToggleAuto: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        ProtocolBadge("${item.serverCount} سرور", SignalEmerald)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = LogSanitizer.maskUrl(item.url),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row {
                    IconButton(onClick = onRefresh, enabled = !isRefreshing) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "بروزرسانی اشتراک", tint = ElectricCyan)
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = "حذف اشتراک", tint = CoralRed)
                    }
                }
            }

            if (!item.lastError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = CoralRed,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = item.lastError,
                        style = MaterialTheme.typography.bodySmall,
                        color = CoralRed
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "آخرین بروزرسانی: ${FormatUtils.formatTimestamp(item.lastUpdatedAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "خودکار",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Switch(checked = item.autoUpdate, onCheckedChange = onToggleAuto)
                }
            }
        }
    }
}
