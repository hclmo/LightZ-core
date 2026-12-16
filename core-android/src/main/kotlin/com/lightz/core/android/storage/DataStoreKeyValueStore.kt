package com.lightz.core.android.storage

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lightz.core.storage.KeyValueStore
import kotlinx.coroutines.flow.first

private val Context.dataStore by preferencesDataStore(name = "lightz_core")

/** DataStore 偏好存储：访问模式、开学日期等非敏感设置。 */
class DataStoreKeyValueStore(private val context: Context) : KeyValueStore {
    override suspend fun getString(key: String): String? =
        context.dataStore.data.first()[stringPreferencesKey(key)]

    override suspend fun putString(key: String, value: String) {
        context.dataStore.edit { it[stringPreferencesKey(key)] = value }
    }

    override suspend fun remove(key: String) {
        context.dataStore.edit { it.remove(stringPreferencesKey(key)) }
    }
}
