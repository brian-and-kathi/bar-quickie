package com.brian.shoppinglist.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "app_prefs")

class AppStorage(private val context: Context) {

    object Keys {
        val MX_ADMIN = stringPreferencesKey("mx_admin")
        val MX_DEVICE = stringPreferencesKey("mx_device")
        val BAR_OPEN = booleanPreferencesKey("bar_open")
        val SIGN_IN_PENDING = booleanPreferencesKey("sign_in_pending")
        val SIGN_IN_SUPPRESSED = booleanPreferencesKey("sign_in_suppressed")
    }

    fun getStringFlow(key: Preferences.Key<String>, default: String? = null): Flow<String?> =
        context.dataStore.data.map { it[key] ?: default }

    suspend fun setString(key: Preferences.Key<String>, value: String) {
        context.dataStore.edit { it[key] = value }
    }

    fun getIntFlow(key: Preferences.Key<Int>, default: Int = 0): Flow<Int> =
        context.dataStore.data.map { it[key] ?: default }

    suspend fun setInt(key: Preferences.Key<Int>, value: Int) {
        context.dataStore.edit { it[key] = value }
    }

    fun getLongFlow(key: Preferences.Key<Long>, default: Long = 0L): Flow<Long> =
        context.dataStore.data.map { it[key] ?: default }

    suspend fun setLong(key: Preferences.Key<Long>, value: Long) {
        context.dataStore.edit { it[key] = value }
    }

    fun getBooleanFlow(key: Preferences.Key<Boolean>, default: Boolean = false): Flow<Boolean> =
        context.dataStore.data.map { it[key] ?: default }

    suspend fun setBoolean(key: Preferences.Key<Boolean>, value: Boolean) {
        context.dataStore.edit { it[key] = value }
    }

    suspend fun remove(key: Preferences.Key<*>) {
        context.dataStore.edit { it.remove(key) }
    }

    suspend fun getStringOnce(key: Preferences.Key<String>, default: String? = null): String? =
        getStringFlow(key, default).first()

    suspend fun readSession(): SessionCookies {
        val prefs = context.dataStore.data.first()
        return SessionCookies(
            admin = prefs[Keys.MX_ADMIN],
            device = prefs[Keys.MX_DEVICE]
        )
    }

    suspend fun writeSession(session: SessionCookies) {
        context.dataStore.edit { prefs ->
            if (session.admin.isNullOrEmpty()) prefs.remove(Keys.MX_ADMIN)
            else prefs[Keys.MX_ADMIN] = session.admin
            if (session.device.isNullOrEmpty()) prefs.remove(Keys.MX_DEVICE)
            else prefs[Keys.MX_DEVICE] = session.device
        }
    }

    /** Drops the admin session only. The device cookie stays. */
    suspend fun clearAdmin() {
        context.dataStore.edit { it.remove(Keys.MX_ADMIN) }
    }

    /** Null until a status read succeeds. Not cleared on sign-out. */
    suspend fun readBarOpen(): Boolean? {
        val prefs = context.dataStore.data.first()
        if (!prefs.contains(Keys.BAR_OPEN)) return null
        return prefs[Keys.BAR_OPEN]
    }

    suspend fun writeBarOpen(open: Boolean) {
        context.dataStore.edit { it[Keys.BAR_OPEN] = open }
    }

    suspend fun readSignInPending(): Boolean {
        val prefs = context.dataStore.data.first()
        return prefs[Keys.SIGN_IN_PENDING] == true
    }

    suspend fun setSignInPending(pending: Boolean) {
        context.dataStore.edit { prefs ->
            if (pending) prefs[Keys.SIGN_IN_PENDING] = true
            else prefs.remove(Keys.SIGN_IN_PENDING)
        }
    }

    suspend fun readSignInSuppressed(): Boolean {
        val prefs = context.dataStore.data.first()
        return prefs[Keys.SIGN_IN_SUPPRESSED] == true
    }

    suspend fun setSignInSuppressed(suppressed: Boolean) {
        context.dataStore.edit { prefs ->
            if (suppressed) prefs[Keys.SIGN_IN_SUPPRESSED] = true
            else prefs.remove(Keys.SIGN_IN_SUPPRESSED)
        }
    }
}
