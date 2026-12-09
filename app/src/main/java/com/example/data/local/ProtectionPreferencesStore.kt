package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.protectionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "khien_so_protection_prefs"
)

data class LocalProtectionConfig(
    val autoBlockCalls: Boolean = true,
    val smsScanEnabled: Boolean = true,
    val communityAlertsEnabled: Boolean = true,
    val blockThreshold: Int = 2,
    val lastSyncedAtMillis: Long = 0L,
    val cachedCount: Int = 0
)

class ProtectionPreferencesStore(context: Context) {
    private val appContext = context.applicationContext

    private object Keys {
        val AUTO_BLOCK_CALLS = booleanPreferencesKey("auto_block_calls")
        val SMS_SCAN_ENABLED = booleanPreferencesKey("sms_scan_enabled")
        val COMMUNITY_ALERTS_ENABLED = booleanPreferencesKey("community_alerts_enabled")
        val BLOCK_THRESHOLD = intPreferencesKey("block_threshold")
        val LAST_SYNCED_AT_MILLIS = longPreferencesKey("last_synced_at_millis")
        val CACHED_COUNT = intPreferencesKey("cached_count")
    }

    val configFlow: Flow<LocalProtectionConfig> = appContext.protectionDataStore.data.map { prefs ->
        LocalProtectionConfig(
            autoBlockCalls = prefs[Keys.AUTO_BLOCK_CALLS] ?: true,
            smsScanEnabled = prefs[Keys.SMS_SCAN_ENABLED] ?: true,
            communityAlertsEnabled = prefs[Keys.COMMUNITY_ALERTS_ENABLED] ?: true,
            blockThreshold = prefs[Keys.BLOCK_THRESHOLD] ?: 2,
            lastSyncedAtMillis = prefs[Keys.LAST_SYNCED_AT_MILLIS] ?: 0L,
            cachedCount = prefs[Keys.CACHED_COUNT] ?: 0
        )
    }

    suspend fun getCurrentConfig(): LocalProtectionConfig = configFlow.first()

    suspend fun mirrorProfileSettings(
        autoBlockCalls: Boolean,
        smsScanEnabled: Boolean,
        communityAlertsEnabled: Boolean,
        blockThreshold: Int
    ) {
        appContext.protectionDataStore.edit { prefs ->
            prefs[Keys.AUTO_BLOCK_CALLS] = autoBlockCalls
            prefs[Keys.SMS_SCAN_ENABLED] = smsScanEnabled
            prefs[Keys.COMMUNITY_ALERTS_ENABLED] = communityAlertsEnabled
            prefs[Keys.BLOCK_THRESHOLD] = blockThreshold.coerceIn(1, 50)
        }
    }

    suspend fun recordSyncMetadata(syncedCount: Int, syncedAtMillis: Long = System.currentTimeMillis()) {
        appContext.protectionDataStore.edit { prefs ->
            prefs[Keys.CACHED_COUNT] = syncedCount
            prefs[Keys.LAST_SYNCED_AT_MILLIS] = syncedAtMillis
        }
    }
}
