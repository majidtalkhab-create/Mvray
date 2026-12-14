package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.AppLanguage
import com.example.core.model.RoutingMode
import com.example.core.model.ThemeMode
import com.example.core.model.VpnSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.noorRayDataStore: DataStore<Preferences> by preferencesDataStore(name = "noorray_settings")

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LANGUAGE = stringPreferencesKey("language")
        val KILL_SWITCH = booleanPreferencesKey("kill_switch")
        val IPV6_ENABLED = booleanPreferencesKey("ipv6_enabled")
        val DNS_PRIMARY = stringPreferencesKey("dns_primary")
        val DNS_SECONDARY = stringPreferencesKey("dns_secondary")
        val DNS_LEAK_PROTECTION = booleanPreferencesKey("dns_leak_protection")
        val ROUTING_MODE = stringPreferencesKey("routing_mode")
        val FRAGMENTATION_ENABLED = booleanPreferencesKey("fragmentation_enabled")
        val FRAGMENT_PACKETS = stringPreferencesKey("fragment_packets")
        val FRAGMENT_LENGTH = stringPreferencesKey("fragment_length")
        val FRAGMENT_INTERVAL = stringPreferencesKey("fragment_interval")
        val AUTO_UPDATE_SUBS = booleanPreferencesKey("auto_update_subs")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val ACTIVE_SERVER_ID = stringPreferencesKey("active_server_id")
    }

    val settingsFlow: Flow<VpnSettings> = context.noorRayDataStore.data.map { prefs ->
        VpnSettings(
            themeMode = ThemeMode.entries.firstOrNull { it.id == prefs[Keys.THEME_MODE] } ?: ThemeMode.DARK,
            language = AppLanguage.entries.firstOrNull { it.code == prefs[Keys.LANGUAGE] } ?: AppLanguage.PERSIAN,
            killSwitchEnabled = prefs[Keys.KILL_SWITCH] ?: true,
            ipv6Enabled = prefs[Keys.IPV6_ENABLED] ?: false,
            dnsServerPrimary = prefs[Keys.DNS_PRIMARY] ?: "1.1.1.1",
            dnsServerSecondary = prefs[Keys.DNS_SECONDARY] ?: "8.8.8.8",
            dnsLeakProtection = prefs[Keys.DNS_LEAK_PROTECTION] ?: true,
            routingMode = RoutingMode.entries.firstOrNull { it.id == prefs[Keys.ROUTING_MODE] } ?: RoutingMode.BYPASS_LAN,
            fragmentationEnabled = prefs[Keys.FRAGMENTATION_ENABLED] ?: false,
            fragmentPackets = prefs[Keys.FRAGMENT_PACKETS] ?: "tlshello",
            fragmentLength = prefs[Keys.FRAGMENT_LENGTH] ?: "100-200",
            fragmentInterval = prefs[Keys.FRAGMENT_INTERVAL] ?: "10-20",
            autoUpdateSubscriptions = prefs[Keys.AUTO_UPDATE_SUBS] ?: true,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            activeServerId = prefs[Keys.ACTIVE_SERVER_ID]
        )
    }

    suspend fun updateSettings(transform: (VpnSettings) -> VpnSettings) {
        context.noorRayDataStore.edit { prefs ->
            val current = VpnSettings(
                themeMode = ThemeMode.entries.firstOrNull { it.id == prefs[Keys.THEME_MODE] } ?: ThemeMode.DARK,
                language = AppLanguage.entries.firstOrNull { it.code == prefs[Keys.LANGUAGE] } ?: AppLanguage.PERSIAN,
                killSwitchEnabled = prefs[Keys.KILL_SWITCH] ?: true,
                ipv6Enabled = prefs[Keys.IPV6_ENABLED] ?: false,
                dnsServerPrimary = prefs[Keys.DNS_PRIMARY] ?: "1.1.1.1",
                dnsServerSecondary = prefs[Keys.DNS_SECONDARY] ?: "8.8.8.8",
                dnsLeakProtection = prefs[Keys.DNS_LEAK_PROTECTION] ?: true,
                routingMode = RoutingMode.entries.firstOrNull { it.id == prefs[Keys.ROUTING_MODE] } ?: RoutingMode.BYPASS_LAN,
                fragmentationEnabled = prefs[Keys.FRAGMENTATION_ENABLED] ?: false,
                fragmentPackets = prefs[Keys.FRAGMENT_PACKETS] ?: "tlshello",
                fragmentLength = prefs[Keys.FRAGMENT_LENGTH] ?: "100-200",
                fragmentInterval = prefs[Keys.FRAGMENT_INTERVAL] ?: "10-20",
                autoUpdateSubscriptions = prefs[Keys.AUTO_UPDATE_SUBS] ?: true,
                onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
                activeServerId = prefs[Keys.ACTIVE_SERVER_ID]
            )
            val updated = transform(current)
            prefs[Keys.THEME_MODE] = updated.themeMode.id
            prefs[Keys.LANGUAGE] = updated.language.code
            prefs[Keys.KILL_SWITCH] = updated.killSwitchEnabled
            prefs[Keys.IPV6_ENABLED] = updated.ipv6Enabled
            prefs[Keys.DNS_PRIMARY] = updated.dnsServerPrimary
            prefs[Keys.DNS_SECONDARY] = updated.dnsServerSecondary
            prefs[Keys.DNS_LEAK_PROTECTION] = updated.dnsLeakProtection
            prefs[Keys.ROUTING_MODE] = updated.routingMode.id
            prefs[Keys.FRAGMENTATION_ENABLED] = updated.fragmentationEnabled
            prefs[Keys.FRAGMENT_PACKETS] = updated.fragmentPackets
            prefs[Keys.FRAGMENT_LENGTH] = updated.fragmentLength
            prefs[Keys.FRAGMENT_INTERVAL] = updated.fragmentInterval
            prefs[Keys.AUTO_UPDATE_SUBS] = updated.autoUpdateSubscriptions
            prefs[Keys.ONBOARDING_COMPLETED] = updated.onboardingCompleted
            if (updated.activeServerId != null) {
                prefs[Keys.ACTIVE_SERVER_ID] = updated.activeServerId
            } else {
                prefs.remove(Keys.ACTIVE_SERVER_ID)
            }
        }
    }
}
