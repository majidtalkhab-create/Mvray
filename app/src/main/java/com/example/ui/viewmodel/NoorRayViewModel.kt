package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.VpnService
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.model.AppLanguage
import com.example.core.model.ConnectionStats
import com.example.core.model.PublicIpInfo
import com.example.core.model.RoutingMode
import com.example.core.model.ServerConfig
import com.example.core.model.ServerSortOption
import com.example.core.model.SubscriptionItem
import com.example.core.model.ThemeMode
import com.example.core.model.ValidationResult
import com.example.core.model.VpnConnectionState
import com.example.core.model.VpnSettings
import com.example.core.security.CryptoManager
import com.example.core.xray.XrayConfigGenerator
import com.example.data.local.NoorRayDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.network.NetworkDiagnostics
import com.example.data.repository.VpnRepository
import com.example.vpn.NoorRayVpnService
import com.example.vpn.VpnStateHolder
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ServerListUiState(
    val allServers: List<ServerConfig> = emptyList(),
    val filteredServers: List<ServerConfig> = emptyList(),
    val groups: List<String> = listOf("همه"),
    val selectedGroup: String = "همه",
    val searchQuery: String = "",
    val sortOption: ServerSortOption = ServerSortOption.FASTEST_PING,
    val isTestingAll: Boolean = false,
    val testingServerIds: Set<String> = emptySet(),
    val isDetectingCountries: Boolean = false,
    val detectingGeoServerIds: Set<String> = emptySet()
)

class NoorRayViewModel(application: Application) : AndroidViewModel(application) {

    private val database = NoorRayDatabase.getInstance(application)
    private val settingsStore = SettingsDataStore(application)
    private val cryptoManager = CryptoManager()
    private val diagnostics = NetworkDiagnostics()
    val repository = VpnRepository(
        serverDao = database.serverDao(),
        subscriptionDao = database.subscriptionDao(),
        settingsDataStore = settingsStore,
        cryptoManager = cryptoManager,
        diagnostics = diagnostics
    )

    val settings: StateFlow<VpnSettings> = repository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = VpnSettings()
    )

    val servers: StateFlow<List<ServerConfig>> = repository.serversFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val subscriptions: StateFlow<List<SubscriptionItem>> = repository.subscriptionsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val connectionState: StateFlow<VpnConnectionState> = VpnStateHolder.connectionState
    val stats: StateFlow<ConnectionStats> = VpnStateHolder.stats
    val publicIp: StateFlow<PublicIpInfo> = VpnStateHolder.publicIp
    val sanitizedLogs: StateFlow<List<String>> = VpnStateHolder.sanitizedLogs
    val compiledSanitizedJson: StateFlow<String> = VpnStateHolder.compiledSanitizedJson

    private val _searchQuery = MutableStateFlow("")
    private val _selectedGroup = MutableStateFlow("همه")
    private val _sortOption = MutableStateFlow(ServerSortOption.FASTEST_PING)
    private val _isTestingAll = MutableStateFlow(false)
    private val _testingServerIds = MutableStateFlow<Set<String>>(emptySet())
    private val _isDetectingCountries = MutableStateFlow(false)
    private val _detectingGeoServerIds = MutableStateFlow<Set<String>>(emptySet())
    private val _isRefreshingSubscriptions = MutableStateFlow(false)
    val isRefreshingSubscriptions: StateFlow<Boolean> = _isRefreshingSubscriptions.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private val _pendingServerIdForConnect = MutableStateFlow<String?>(null)

    val activeServer: StateFlow<ServerConfig?> = combine(
        servers,
        settings,
        VpnStateHolder.connectedServer
    ) { list, cfg, connected ->
        connected ?: list.firstOrNull { it.id == cfg.activeServerId } ?: list.firstOrNull()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )

    private data class TestingAndGeoState(
        val isTestingAll: Boolean,
        val testingIds: Set<String>,
        val isDetectingGeo: Boolean,
        val detectingGeoIds: Set<String>
    )

    val serverListUiState: StateFlow<ServerListUiState> = combine(
        servers,
        _selectedGroup,
        _searchQuery,
        _sortOption,
        combine(
            _isTestingAll,
            _testingServerIds,
            _isDetectingCountries,
            _detectingGeoServerIds
        ) { testAll, testIds, geoAll, geoIds ->
            TestingAndGeoState(testAll, testIds, geoAll, geoIds)
        }
    ) { allServers, selectedGroup, query, sort, activity ->
        val groups = listOf("همه") + allServers.map { it.groupName.ifBlank { "عمومی" } }.distinct().sorted()
        val effectiveGroup = if (selectedGroup in groups) selectedGroup else "همه"

        val filtered = allServers
            .filter { server ->
                effectiveGroup == "همه" || server.groupName == effectiveGroup
            }
            .filter { server ->
                if (query.isBlank()) true
                else {
                    val q = query.trim().lowercase()
                    server.name.lowercase().contains(q) ||
                        server.address.lowercase().contains(q) ||
                        server.resolvedIp.lowercase().contains(q) ||
                        server.resolvedCity.lowercase().contains(q) ||
                        server.protocol.displayName.lowercase().contains(q) ||
                        server.countryInfo.nameFa.contains(q) ||
                        server.countryInfo.nameEn.lowercase().contains(q) ||
                        server.groupName.lowercase().contains(q)
                }
            }
            .let { items ->
                when (sort) {
                    ServerSortOption.FASTEST_PING -> items.sortedWith(
                        compareBy<ServerConfig> {
                            when (val p = it.pingMs) {
                                null -> Int.MAX_VALUE - 1
                                in 1..Int.MAX_VALUE -> p
                                else -> Int.MAX_VALUE
                            }
                        }.thenBy { it.name.lowercase() }
                    )
                    ServerSortOption.NAME_ASC -> items.sortedBy { it.name.lowercase() }
                    ServerSortOption.RECENTLY_USED -> items.sortedByDescending { it.lastConnectedAt ?: 0L }
                    ServerSortOption.PROTOCOL -> items.sortedWith(
                        compareBy<ServerConfig> { it.protocol.ordinal }.thenBy { it.name.lowercase() }
                    )
                }
            }

        ServerListUiState(
            allServers = allServers,
            filteredServers = filtered,
            groups = groups,
            selectedGroup = effectiveGroup,
            searchQuery = query,
            sortOption = sort,
            isTestingAll = activity.isTestingAll,
            testingServerIds = activity.testingIds,
            isDetectingCountries = activity.isDetectingGeo,
            detectingGeoServerIds = activity.detectingGeoIds
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ServerListUiState()
    )

    init {
        refreshPublicIp()
        viewModelScope.launch {
            val currentSettings = repository.settingsFlow.first()
            if (currentSettings.autoUpdateSubscriptions) {
                val subs = repository.subscriptionsFlow.first()
                val now = System.currentTimeMillis()
                val stale = subs.filter { sub ->
                    sub.autoUpdate && (sub.lastUpdatedAt == null ||
                        now - sub.lastUpdatedAt > sub.updateIntervalHours * 3_600_000L)
                }
                if (stale.isNotEmpty()) {
                    stale.forEach { repository.refreshSubscription(it) }
                }
            }
        }
    }

    fun emitMessage(message: String) {
        _snackbarMessages.tryEmit(message)
    }

    fun selectActiveServer(serverId: String) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(activeServerId = serverId) }
            val srv = servers.value.firstOrNull { it.id == serverId }
            if (srv != null) {
                val preview = XrayConfigGenerator.generateSanitizedJson(srv, settings.value)
                VpnStateHolder.updateCompiledSanitizedJson(preview)
            }
        }
    }

    /**
     * Checks if Android VPN permission is required before starting [NoorRayVpnService].
     * Returns an Intent if user consent is required, or null if service started immediately.
     */
    fun requestConnectOrDisconnect(context: Context): android.content.Intent? {
        val current = connectionState.value
        if (current is VpnConnectionState.Connected || current is VpnConnectionState.Connecting) {
            disconnectVpn(context)
            return null
        }

        val target = activeServer.value
        if (target == null) {
            emitMessage("ابتدا یک کانفیگ سرور اضافه یا انتخاب کنید.")
            return null
        }

        _pendingServerIdForConnect.value = target.id
        val prepareIntent = VpnService.prepare(context)
        if (prepareIntent != null) {
            return prepareIntent
        }

        startVpnServiceNow(context, target.id)
        return null
    }

    fun onVpnPermissionGranted(context: Context) {
        val targetId = _pendingServerIdForConnect.value ?: activeServer.value?.id
        if (targetId != null) {
            startVpnServiceNow(context, targetId)
        }
    }

    fun onVpnPermissionDenied() {
        _pendingServerIdForConnect.value = null
        emitMessage("برای برقراری تونل امن، تایید مجوز VPN سیستم‌عامل الزامی است.")
    }

    private fun startVpnServiceNow(context: Context, serverId: String) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(activeServerId = serverId) }
            val intent = NoorRayVpnService.createConnectIntent(context, serverId)
            ContextCompat.startForegroundService(context, intent)
        }
    }

    fun disconnectVpn(context: Context) {
        val intent = NoorRayVpnService.createDisconnectIntent(context)
        context.startService(intent)
    }

    fun refreshPublicIp() {
        viewModelScope.launch {
            VpnStateHolder.updatePublicIp(publicIp.value.copy(isLoading = true))
            val info = repository.fetchPublicIp()
            VpnStateHolder.updatePublicIp(info)
        }
    }

    fun importRawText(rawText: String, groupName: String = "عمومی", onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val summary = repository.importRawPayload(rawText, groupName)
            when {
                summary.addedCount > 0 -> {
                    val extras = buildString {
                        if (summary.duplicateCount > 0) append(" (${summary.duplicateCount} تکراری نادیده گرفته شد)")
                        if (summary.invalidCount > 0) append(" (${summary.invalidCount} نامعتبر)")
                    }
                    emitMessage("${summary.addedCount} سرور با موفقیت اضافه شد$extras")
                    onSuccess()
                    resolveUnresolvedServersInBackground()
                }
                summary.duplicateCount > 0 -> {
                    emitMessage("این کانفیگ قبلاً در لیست سرورها وجود دارد.")
                }
                else -> {
                    emitMessage(summary.firstError ?: "کانفیگ واردشده نامعتبر است.")
                }
            }
        }
    }

    fun saveManualServer(server: ServerConfig, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            when (val res = repository.saveServer(server)) {
                is ValidationResult.Valid -> {
                    repository.updateSettings { it.copy(activeServerId = res.data.id) }
                    emitMessage("سرور «${res.data.name}» با موفقیت ذخیره شد.")
                    onSuccess()
                    detectSingleServerCountry(res.data, silent = true)
                }
                is ValidationResult.Invalid -> {
                    emitMessage(res.reasonFa)
                }
            }
        }
    }

    fun renameServer(server: ServerConfig, newName: String, newGroup: String) {
        viewModelScope.launch {
            repository.renameServer(server, newName, newGroup)
            emitMessage("مشخصات سرور بروزرسانی شد.")
        }
    }

    fun deleteServer(server: ServerConfig) {
        viewModelScope.launch {
            repository.deleteServer(server.id)
            if (settings.value.activeServerId == server.id) {
                repository.updateSettings { it.copy(activeServerId = null) }
            }
            emitMessage("سرور «${server.name}» حذف شد.")
        }
    }

    fun removeDuplicates() {
        viewModelScope.launch {
            val removed = repository.removeDuplicateServers()
            if (removed > 0) {
                emitMessage("$removed کانفیگ تکراری با موفقیت حذف شد.")
            } else {
                emitMessage("هیچ کانفیگ تکراری یافت نشد.")
            }
        }
    }

    fun testSingleServerPing(server: ServerConfig) {
        viewModelScope.launch {
            _testingServerIds.value = _testingServerIds.value + server.id
            try {
                val ping = repository.testServerPing(server)
                if (server.resolvedIp.isBlank()) {
                    repository.detectServerCountry(server)
                }
                if (ping > 0) {
                    emitMessage("پینگ ${server.name}: ${ping}ms")
                } else {
                    emitMessage("سرور ${server.name} پاسخ نداد (Timeout).")
                }
            } finally {
                _testingServerIds.value = _testingServerIds.value - server.id
            }
        }
    }

    fun testAllServersPing() {
        val targets = serverListUiState.value.filteredServers
        if (targets.isEmpty() || _isTestingAll.value) return
        viewModelScope.launch {
            _isTestingAll.value = true
            try {
                val results = repository.testAllServersPing(targets)
                val reachable = results.values.count { it > 0 }
                emitMessage("تست اتصال پایان یافت: $reachable از ${targets.size} سرور در دسترس.")
                val unresolved = targets.filter { it.resolvedIp.isBlank() }
                if (unresolved.isNotEmpty()) {
                    repository.detectAllServersCountry(unresolved)
                }
            } finally {
                _isTestingAll.value = false
            }
        }
    }

    fun detectSingleServerCountry(server: ServerConfig, silent: Boolean = false) {
        viewModelScope.launch {
            _detectingGeoServerIds.value = _detectingGeoServerIds.value + server.id
            try {
                val geo = repository.detectServerCountry(server)
                if (!silent) {
                    if (geo != null) {
                        val info = com.example.core.model.CountryMapper.resolveByCode(geo.countryCode, geo.countryName)
                        val cityPart = if (geo.city.isNotBlank()) " (${geo.city})" else ""
                        emitMessage("کشور IP کانفیگ: ${info.flagEmoji} ${info.nameFa}$cityPart • ${geo.resolvedIp}")
                    } else {
                        emitMessage("تشخیص کشور IP برای «${server.name}» امکان‌پذیر نبود.")
                    }
                }
            } finally {
                _detectingGeoServerIds.value = _detectingGeoServerIds.value - server.id
            }
        }
    }

    fun detectAllServersCountry() {
        val targets = serverListUiState.value.filteredServers
        if (targets.isEmpty() || _isDetectingCountries.value) return
        viewModelScope.launch {
            _isDetectingCountries.value = true
            try {
                val resolvedCount = repository.detectAllServersCountry(targets)
                emitMessage("کشور IP برای $resolvedCount از ${targets.size} سرور تشخیص داده شد.")
            } finally {
                _isDetectingCountries.value = false
            }
        }
    }

    private fun resolveUnresolvedServersInBackground() {
        viewModelScope.launch {
            val all = repository.serversFlow.first()
            val unresolved = all.filter { it.resolvedIp.isBlank() }
            if (unresolved.isNotEmpty()) {
                repository.detectAllServersCountry(unresolved)
            }
        }
    }

    fun addSubscription(name: String, url: String, autoUpdate: Boolean, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isRefreshingSubscriptions.value = true
            try {
                val res = repository.addAndRefreshSubscription(name, url, autoUpdate)
                res.fold(
                    onSuccess = { summary ->
                        emitMessage("اشتراک با موفقیت اضافه شد (${summary.addedCount} سرور دریافت شد).")
                        onSuccess()
                        resolveUnresolvedServersInBackground()
                    },
                    onFailure = { err ->
                        emitMessage(err.localizedMessage ?: "خطا در دریافت اشتراک")
                    }
                )
            } finally {
                _isRefreshingSubscriptions.value = false
            }
        }
    }

    fun refreshSubscription(subscription: SubscriptionItem) {
        viewModelScope.launch {
            _isRefreshingSubscriptions.value = true
            try {
                val res = repository.refreshSubscription(subscription)
                res.fold(
                    onSuccess = { summary ->
                        emitMessage("اشتراک «${subscription.name}» بروزرسانی شد (${summary.addedCount} سرور).")
                        resolveUnresolvedServersInBackground()
                    },
                    onFailure = { err ->
                        emitMessage(err.localizedMessage ?: "خطا در بروزرسانی اشتراک")
                    }
                )
            } finally {
                _isRefreshingSubscriptions.value = false
            }
        }
    }

    fun refreshAllSubscriptions() {
        viewModelScope.launch {
            _isRefreshingSubscriptions.value = true
            try {
                val (ok, fail) = repository.refreshAllSubscriptions(onlyAutoUpdate = false)
                emitMessage("بروزرسانی اشتراک‌ها پایان یافت: $ok موفق، $fail ناموفق.")
            } finally {
                _isRefreshingSubscriptions.value = false
            }
        }
    }

    fun toggleSubscriptionAutoUpdate(subscription: SubscriptionItem, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleSubscriptionAutoUpdate(subscription, enabled)
        }
    }

    fun deleteSubscription(subscription: SubscriptionItem) {
        viewModelScope.launch {
            repository.deleteSubscription(subscription.id)
            emitMessage("اشتراک «${subscription.name}» و سرورهای آن حذف شدند.")
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectGroup(group: String) {
        _selectedGroup.value = group
    }

    fun selectSortOption(option: ServerSortOption) {
        _sortOption.value = option
    }

    // Settings updates
    fun setOnboardingCompleted(completed: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(onboardingCompleted = completed) }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(themeMode = mode) }
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(language = language) }
        }
    }

    fun setKillSwitch(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(killSwitchEnabled = enabled) }
        }
    }

    fun setIpv6Enabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(ipv6Enabled = enabled) }
        }
    }

    fun setDnsLeakProtection(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(dnsLeakProtection = enabled) }
        }
    }

    fun setDnsServers(primary: String, secondary: String) {
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(
                    dnsServerPrimary = primary.trim().ifBlank { "1.1.1.1" },
                    dnsServerSecondary = secondary.trim().ifBlank { "8.8.8.8" }
                )
            }
            emitMessage("تنظیمات DNS ذخیره شد.")
        }
    }

    fun setRoutingMode(mode: RoutingMode) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(routingMode = mode) }
        }
    }

    fun setFragmentation(enabled: Boolean, packets: String, length: String, interval: String) {
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(
                    fragmentationEnabled = enabled,
                    fragmentPackets = packets.trim().ifBlank { "tlshello" },
                    fragmentLength = length.trim().ifBlank { "100-200" },
                    fragmentInterval = interval.trim().ifBlank { "10-20" }
                )
            }
        }
    }

    fun setAutoUpdateSubscriptions(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(autoUpdateSubscriptions = enabled) }
        }
    }

    fun generateSanitizedPreviewForActive(): String {
        val srv = activeServer.value ?: return ""
        return XrayConfigGenerator.generateSanitizedJson(srv, settings.value)
    }
}
