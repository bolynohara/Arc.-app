package com.example.core.anime

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.malSessionDataStore: DataStore<Preferences> by preferencesDataStore(name = "mal_session_prefs")

class MalSessionStore(private val context: Context) {
    private object Keys {
        val ACCESS_TOKEN = stringPreferencesKey("mal_access_token")
        val REFRESH_TOKEN = stringPreferencesKey("mal_refresh_token")
        val EXPIRES_AT = longPreferencesKey("mal_expires_at")
        val USER_ID = intPreferencesKey("mal_user_id")
        val USERNAME = stringPreferencesKey("mal_username")
        val AVATAR_URL = stringPreferencesKey("mal_avatar_url")
        val STAT_WATCHING = intPreferencesKey("mal_stat_watching")
        val STAT_COMPLETED = intPreferencesKey("mal_stat_completed")
        val STAT_ON_HOLD = intPreferencesKey("mal_stat_on_hold")
        val STAT_DROPPED = intPreferencesKey("mal_stat_dropped")
        val STAT_PLAN = intPreferencesKey("mal_stat_plan")
        val STAT_TOTAL = intPreferencesKey("mal_stat_total")
        val STAT_MEAN = doublePreferencesKey("mal_stat_mean")
        val STAT_DAYS = doublePreferencesKey("mal_stat_days")

        val PENDING_STATE = stringPreferencesKey("mal_pending_state")
        val PENDING_VERIFIER = stringPreferencesKey("mal_pending_verifier")
        val PENDING_CREATED_AT = longPreferencesKey("mal_pending_created_at")
    }

    val sessionFlow: Flow<MalSession> = context.malSessionDataStore.data.map { prefs ->
        MalSession(
            accessToken = prefs[Keys.ACCESS_TOKEN].orEmpty(),
            refreshToken = prefs[Keys.REFRESH_TOKEN].orEmpty(),
            expiresAtEpochSec = prefs[Keys.EXPIRES_AT] ?: 0L,
            userId = prefs[Keys.USER_ID] ?: 0,
            username = prefs[Keys.USERNAME].orEmpty(),
            avatarUrl = prefs[Keys.AVATAR_URL].orEmpty(),
            stats = MalUserStats(
                numWatching = prefs[Keys.STAT_WATCHING] ?: 0,
                numCompleted = prefs[Keys.STAT_COMPLETED] ?: 0,
                numOnHold = prefs[Keys.STAT_ON_HOLD] ?: 0,
                numDropped = prefs[Keys.STAT_DROPPED] ?: 0,
                numPlanToWatch = prefs[Keys.STAT_PLAN] ?: 0,
                numItems = prefs[Keys.STAT_TOTAL] ?: 0,
                meanScore = prefs[Keys.STAT_MEAN] ?: 0.0,
                numDaysWatched = prefs[Keys.STAT_DAYS] ?: 0.0
            )
        )
    }

    suspend fun currentSession(): MalSession = sessionFlow.first()

    suspend fun saveTokens(
        accessToken: String,
        refreshToken: String,
        expiresAtEpochSec: Long
    ) {
        context.malSessionDataStore.edit { prefs ->
            prefs[Keys.ACCESS_TOKEN] = accessToken
            prefs[Keys.REFRESH_TOKEN] = refreshToken
            prefs[Keys.EXPIRES_AT] = expiresAtEpochSec
        }
    }

    suspend fun saveProfile(
        userId: Int,
        username: String,
        avatarUrl: String,
        stats: MalUserStats
    ) {
        context.malSessionDataStore.edit { prefs ->
            prefs[Keys.USER_ID] = userId
            prefs[Keys.USERNAME] = username
            prefs[Keys.AVATAR_URL] = avatarUrl
            prefs[Keys.STAT_WATCHING] = stats.numWatching
            prefs[Keys.STAT_COMPLETED] = stats.numCompleted
            prefs[Keys.STAT_ON_HOLD] = stats.numOnHold
            prefs[Keys.STAT_DROPPED] = stats.numDropped
            prefs[Keys.STAT_PLAN] = stats.numPlanToWatch
            prefs[Keys.STAT_TOTAL] = stats.numItems
            prefs[Keys.STAT_MEAN] = stats.meanScore
            prefs[Keys.STAT_DAYS] = stats.numDaysWatched
        }
    }

    suspend fun savePendingOAuth(state: String, codeVerifier: String, createdAtEpochSec: Long) {
        context.malSessionDataStore.edit { prefs ->
            prefs[Keys.PENDING_STATE] = state
            prefs[Keys.PENDING_VERIFIER] = codeVerifier
            prefs[Keys.PENDING_CREATED_AT] = createdAtEpochSec
        }
    }

    suspend fun consumePendingOAuth(): MalPendingOAuth {
        var result = MalPendingOAuth()
        context.malSessionDataStore.edit { prefs ->
            result = MalPendingOAuth(
                state = prefs[Keys.PENDING_STATE].orEmpty(),
                codeVerifier = prefs[Keys.PENDING_VERIFIER].orEmpty(),
                createdAtEpochSec = prefs[Keys.PENDING_CREATED_AT] ?: 0L
            )
            prefs.remove(Keys.PENDING_STATE)
            prefs.remove(Keys.PENDING_VERIFIER)
            prefs.remove(Keys.PENDING_CREATED_AT)
        }
        return result
    }

    suspend fun clearSession() {
        context.malSessionDataStore.edit { prefs ->
            prefs.clear()
        }
    }
}
