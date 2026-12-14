package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "servers")
data class ServerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val protocol: String,
    val address: String,
    val port: Int,
    val encryptedCredential: String,
    val method: String,
    val alterId: Int,
    val transport: String,
    val security: String,
    val sni: String,
    val host: String,
    val path: String,
    val grpcServiceName: String,
    val flow: String,
    val fingerprint: String,
    val alpn: String,
    val encryptedRealityPublicKey: String,
    val encryptedRealityShortId: String,
    val realitySpiderX: String,
    val allowInsecure: Boolean,
    val encryptedRawConfig: String,
    val groupName: String,
    val subscriptionId: String?,
    val countryCode: String,
    val resolvedIp: String = "",
    val resolvedCity: String = "",
    val resolvedCountryName: String = "",
    val pingMs: Int?,
    val lastResponseTimeMs: Int?,
    val bytesUsed: Long,
    val lastConnectedAt: Long?,
    val createdAt: Long
)

@Entity(tableName = "subscriptions")
data class SubscriptionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val encryptedUrl: String,
    val autoUpdate: Boolean,
    val updateIntervalHours: Int,
    val serverCount: Int,
    val lastUpdatedAt: Long?,
    val lastError: String?
)
