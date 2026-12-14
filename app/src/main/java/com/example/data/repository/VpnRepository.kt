package com.example.data.repository

import com.example.core.model.ConfigIpGeoInfo
import com.example.core.model.PublicIpInfo
import com.example.core.model.SecurityType
import com.example.core.model.ServerConfig
import com.example.core.model.SubscriptionItem
import com.example.core.model.TransportType
import com.example.core.model.ValidationResult
import com.example.core.model.VpnProtocol
import com.example.core.model.VpnSettings
import com.example.core.parser.ConfigParser
import com.example.core.security.CryptoManager
import com.example.data.local.ServerDao
import com.example.data.local.ServerEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.SubscriptionDao
import com.example.data.local.SubscriptionEntity
import com.example.data.network.NetworkDiagnostics
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

data class ImportSummary(
    val addedCount: Int,
    val duplicateCount: Int,
    val invalidCount: Int,
    val firstError: String? = null
)

class VpnRepository(
    private val serverDao: ServerDao,
    private val subscriptionDao: SubscriptionDao,
    private val settingsDataStore: SettingsDataStore,
    private val cryptoManager: CryptoManager,
    private val diagnostics: NetworkDiagnostics
) {

    val serversFlow: Flow<List<ServerConfig>> = serverDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val subscriptionsFlow: Flow<List<SubscriptionItem>> = subscriptionDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val settingsFlow: Flow<VpnSettings> = settingsDataStore.settingsFlow

    suspend fun updateSettings(transform: (VpnSettings) -> VpnSettings) {
        settingsDataStore.updateSettings(transform)
    }

    suspend fun getServerById(id: String): ServerConfig? {
        return serverDao.getById(id)?.toDomain()
    }

    suspend fun saveServer(server: ServerConfig): ValidationResult<ServerConfig> {
        val validated = ConfigParser.validateServer(server)
        if (validated is ValidationResult.Invalid) return validated
        serverDao.upsert(server.toEntity())
        return validated
    }

    suspend fun deleteServer(id: String) {
        serverDao.deleteById(id)
    }

    suspend fun renameServer(server: ServerConfig, newName: String, newGroup: String) {
        if (newName.isBlank()) return
        val updated = server.copy(
            name = newName.trim(),
            groupName = newGroup.trim().ifBlank { "عمومی" }
        )
        serverDao.update(updated.toEntity())
    }

    suspend fun importRawPayload(
        rawPayload: String,
        groupName: String = "عمومی",
        subscriptionId: String? = null
    ): ImportSummary {
        val batch = ConfigParser.parseBatch(rawPayload, groupName, subscriptionId)
        if (batch.validServers.isEmpty()) {
            return ImportSummary(
                addedCount = 0,
                duplicateCount = 0,
                invalidCount = batch.invalidCount.coerceAtLeast(1),
                firstError = batch.errors.firstOrNull() ?: "هیچ کانفیگ معتبری یافت نشد."
            )
        }

        val existingKeys = serverDao.getAllOnce()
            .map { it.toDomain().deduplicationKey() }
            .toMutableSet()

        val toInsert = mutableListOf<ServerEntity>()
        var duplicateCount = 0

        for (server in batch.validServers) {
            val key = server.deduplicationKey()
            if (existingKeys.add(key)) {
                toInsert.add(server.toEntity())
            } else {
                duplicateCount++
            }
        }

        if (toInsert.isNotEmpty()) {
            serverDao.upsertAll(toInsert)
        }

        return ImportSummary(
            addedCount = toInsert.size,
            duplicateCount = duplicateCount,
            invalidCount = batch.invalidCount,
            firstError = batch.errors.firstOrNull()
        )
    }

    suspend fun removeDuplicateServers(): Int {
        val all = serverDao.getAllOnce().map { it.toDomain() }
        val seen = mutableSetOf<String>()
        val duplicateIds = mutableListOf<String>()
        for (server in all) {
            val key = server.deduplicationKey()
            if (!seen.add(key)) {
                duplicateIds.add(server.id)
            }
        }
        if (duplicateIds.isNotEmpty()) {
            serverDao.deleteByIds(duplicateIds)
        }
        return duplicateIds.size
    }

    suspend fun testServerPing(server: ServerConfig): Int {
        val ping = diagnostics.measureTcpPing(server.address, server.port)
        serverDao.updatePing(server.id, ping)
        return ping
    }

    suspend fun testAllServersPing(servers: List<ServerConfig>): Map<String, Int> = coroutineScope {
        val semaphore = Semaphore(6)
        servers.map { server ->
            async {
                semaphore.withPermit {
                    val ping = diagnostics.measureTcpPing(server.address, server.port)
                    serverDao.updatePing(server.id, ping)
                    server.id to ping
                }
            }
        }.awaitAll().toMap()
    }

    suspend fun detectServerCountry(server: ServerConfig): ConfigIpGeoInfo? {
        val geo = diagnostics.resolveConfigIpCountry(server.address) ?: return null
        serverDao.updateGeoInfo(
            id = server.id,
            countryCode = geo.countryCode,
            resolvedIp = geo.resolvedIp,
            resolvedCity = geo.city,
            resolvedCountryName = geo.countryName
        )
        return geo
    }

    suspend fun detectAllServersCountry(servers: List<ServerConfig>): Int = coroutineScope {
        val semaphore = Semaphore(4)
        servers.map { server ->
            async {
                semaphore.withPermit {
                    val geo = diagnostics.resolveConfigIpCountry(server.address)
                    if (geo != null) {
                        serverDao.updateGeoInfo(
                            id = server.id,
                            countryCode = geo.countryCode,
                            resolvedIp = geo.resolvedIp,
                            resolvedCity = geo.city,
                            resolvedCountryName = geo.countryName
                        )
                        1
                    } else 0
                }
            }
        }.awaitAll().sum()
    }

    suspend fun fetchPublicIp(): PublicIpInfo = diagnostics.fetchPublicIp()

    suspend fun addAndRefreshSubscription(name: String, url: String, autoUpdate: Boolean): Result<ImportSummary> {
        val cleanUrl = url.trim()
        val cleanName = name.trim().ifBlank { "اشتراک جدید" }
        val subscription = SubscriptionItem(
            name = cleanName,
            url = cleanUrl,
            autoUpdate = autoUpdate
        )
        subscriptionDao.upsert(subscription.toEntity())
        return refreshSubscription(subscription)
    }

    suspend fun refreshSubscription(subscription: SubscriptionItem): Result<ImportSummary> {
        val fetchResult = diagnostics.fetchSubscriptionBody(subscription.url)
        return fetchResult.fold(
            onSuccess = { body ->
                val batch = ConfigParser.parseBatch(
                    rawPayload = body,
                    groupName = subscription.name,
                    subscriptionId = subscription.id
                )
                if (batch.validServers.isEmpty()) {
                    val errorMsg = batch.errors.firstOrNull() ?: "کانفیگ معتبری در لینک اشتراک یافت نشد."
                    subscriptionDao.upsert(
                        subscription.copy(
                            lastUpdatedAt = System.currentTimeMillis(),
                            lastError = errorMsg
                        ).toEntity()
                    )
                    return Result.failure(IllegalStateException(errorMsg))
                }

                // Deduplicate inside subscription payload and replace old subscription servers cleanly
                val unique = LinkedHashMap<String, ServerConfig>()
                for (srv in batch.validServers) {
                    unique.putIfAbsent(srv.deduplicationKey(), srv)
                }

                serverDao.deleteBySubscriptionId(subscription.id)
                serverDao.upsertAll(unique.values.map { it.toEntity() })

                val updatedSub = subscription.copy(
                    serverCount = unique.size,
                    lastUpdatedAt = System.currentTimeMillis(),
                    lastError = null
                )
                subscriptionDao.upsert(updatedSub.toEntity())

                Result.success(
                    ImportSummary(
                        addedCount = unique.size,
                        duplicateCount = batch.validServers.size - unique.size,
                        invalidCount = batch.invalidCount
                    )
                )
            },
            onFailure = { error ->
                subscriptionDao.upsert(
                    subscription.copy(
                        lastError = error.localizedMessage ?: "خطا در بروزرسانی اشتراک"
                    ).toEntity()
                )
                Result.failure(error)
            }
        )
    }

    suspend fun refreshAllSubscriptions(onlyAutoUpdate: Boolean = false): Pair<Int, Int> {
        val subs = subscriptionDao.getAllOnce().map { it.toDomain() }
        val targets = if (onlyAutoUpdate) subs.filter { it.autoUpdate } else subs
        var success = 0
        var failed = 0
        for (sub in targets) {
            val res = refreshSubscription(sub)
            if (res.isSuccess) success++ else failed++
        }
        return success to failed
    }

    suspend fun toggleSubscriptionAutoUpdate(subscription: SubscriptionItem, enabled: Boolean) {
        subscriptionDao.upsert(subscription.copy(autoUpdate = enabled).toEntity())
    }

    suspend fun deleteSubscription(subscriptionId: String) {
        serverDao.deleteBySubscriptionId(subscriptionId)
        subscriptionDao.deleteById(subscriptionId)
    }

    suspend fun recordSessionUsage(serverId: String, deltaBytes: Long) {
        serverDao.recordSessionUsage(serverId, System.currentTimeMillis(), deltaBytes.coerceAtLeast(0L))
    }

    private fun ServerEntity.toDomain(): ServerConfig = ServerConfig(
        id = id,
        name = name,
        protocol = runCatching { VpnProtocol.valueOf(protocol) }.getOrDefault(VpnProtocol.VLESS),
        address = address,
        port = port,
        credential = cryptoManager.decrypt(encryptedCredential),
        method = method,
        alterId = alterId,
        transport = runCatching { TransportType.valueOf(transport) }.getOrDefault(TransportType.TCP),
        security = runCatching { SecurityType.valueOf(security) }.getOrDefault(SecurityType.NONE),
        sni = sni,
        host = host,
        path = path,
        grpcServiceName = grpcServiceName,
        flow = flow,
        fingerprint = fingerprint,
        alpn = alpn,
        realityPublicKey = cryptoManager.decrypt(encryptedRealityPublicKey),
        realityShortId = cryptoManager.decrypt(encryptedRealityShortId),
        realitySpiderX = realitySpiderX,
        allowInsecure = allowInsecure,
        rawConfig = cryptoManager.decrypt(encryptedRawConfig),
        groupName = groupName,
        subscriptionId = subscriptionId,
        countryCode = countryCode,
        resolvedIp = resolvedIp,
        resolvedCity = resolvedCity,
        resolvedCountryName = resolvedCountryName,
        pingMs = pingMs,
        lastResponseTimeMs = lastResponseTimeMs,
        bytesUsed = bytesUsed,
        lastConnectedAt = lastConnectedAt,
        createdAt = createdAt
    )

    private fun ServerConfig.toEntity(): ServerEntity = ServerEntity(
        id = id,
        name = name,
        protocol = protocol.name,
        address = address,
        port = port,
        encryptedCredential = cryptoManager.encrypt(credential),
        method = method,
        alterId = alterId,
        transport = transport.name,
        security = security.name,
        sni = sni,
        host = host,
        path = path,
        grpcServiceName = grpcServiceName,
        flow = flow,
        fingerprint = fingerprint,
        alpn = alpn,
        encryptedRealityPublicKey = cryptoManager.encrypt(realityPublicKey),
        encryptedRealityShortId = cryptoManager.encrypt(realityShortId),
        realitySpiderX = realitySpiderX,
        allowInsecure = allowInsecure,
        encryptedRawConfig = cryptoManager.encrypt(rawConfig),
        groupName = groupName,
        subscriptionId = subscriptionId,
        countryCode = countryCode,
        resolvedIp = resolvedIp,
        resolvedCity = resolvedCity,
        resolvedCountryName = resolvedCountryName,
        pingMs = pingMs,
        lastResponseTimeMs = lastResponseTimeMs,
        bytesUsed = bytesUsed,
        lastConnectedAt = lastConnectedAt,
        createdAt = createdAt
    )

    private fun SubscriptionEntity.toDomain(): SubscriptionItem = SubscriptionItem(
        id = id,
        name = name,
        url = cryptoManager.decrypt(encryptedUrl),
        autoUpdate = autoUpdate,
        updateIntervalHours = updateIntervalHours,
        serverCount = serverCount,
        lastUpdatedAt = lastUpdatedAt,
        lastError = lastError
    )

    private fun SubscriptionItem.toEntity(): SubscriptionEntity = SubscriptionEntity(
        id = id,
        name = name,
        encryptedUrl = cryptoManager.encrypt(url),
        autoUpdate = autoUpdate,
        updateIntervalHours = updateIntervalHours,
        serverCount = serverCount,
        lastUpdatedAt = lastUpdatedAt,
        lastError = lastError
    )
}
