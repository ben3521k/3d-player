package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.CalibrationProfile
import com.example.model.StereoCalibration
import com.example.model.SurroundTheme
import com.example.model.ViewingMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.stereoDataStore by preferencesDataStore(name = "stereoview_prefs")

class CalibrationStore(private val context: Context) {

    private object Keys {
        val VIEWING_MODE = intPreferencesKey("viewing_mode")
        val PARALLAX = floatPreferencesKey("parallax")
        val VERTICAL_OFFSET = floatPreferencesKey("vertical_offset")
        val ROLL_DEG = floatPreferencesKey("roll_deg")
        val EYE_SCALE = floatPreferencesKey("eye_scale")
        val EYE_GAP = floatPreferencesKey("eye_gap")
        val VIGNETTE = floatPreferencesKey("vignette")
        val DEPTH_STRENGTH = floatPreferencesKey("depth_strength")
        val ASPECT_LOCK = booleanPreferencesKey("aspect_lock")
        val SURROUND_THEME = stringPreferencesKey("surround_theme")
        val SHOW_GUIDES = booleanPreferencesKey("show_guides")
        val SHOW_STATS = booleanPreferencesKey("show_stats")
        val PROFILE = stringPreferencesKey("profile")
        val LAST_REMOTE_URL = stringPreferencesKey("last_remote_url")
    }

    val calibrationFlow: Flow<StereoCalibration> = context.stereoDataStore.data.map { prefs ->
        val modeCode = prefs[Keys.VIEWING_MODE] ?: ViewingMode.PARALLEL.shaderCode
        val mode = ViewingMode.entries.find { it.shaderCode == modeCode } ?: ViewingMode.PARALLEL
        val themeName = prefs[Keys.SURROUND_THEME] ?: SurroundTheme.OBSIDIAN.name
        val theme = SurroundTheme.entries.find { it.name == themeName } ?: SurroundTheme.OBSIDIAN
        val profileName = prefs[Keys.PROFILE] ?: CalibrationProfile.CINEMA.name
        val profile = CalibrationProfile.entries.find { it.name == profileName } ?: CalibrationProfile.CINEMA

        StereoCalibration(
            viewingMode = mode,
            parallax = prefs[Keys.PARALLAX] ?: 0.0f,
            verticalOffset = prefs[Keys.VERTICAL_OFFSET] ?: 0.0f,
            rollDeg = prefs[Keys.ROLL_DEG] ?: 0.0f,
            eyeScale = prefs[Keys.EYE_SCALE] ?: 1.0f,
            eyeGap = prefs[Keys.EYE_GAP] ?: 0.022f,
            vignette = prefs[Keys.VIGNETTE] ?: 0.18f,
            depthStrength = prefs[Keys.DEPTH_STRENGTH] ?: 0.028f,
            aspectLock = prefs[Keys.ASPECT_LOCK] ?: true,
            surroundTheme = theme,
            showGuides = prefs[Keys.SHOW_GUIDES] ?: true,
            showStats = prefs[Keys.SHOW_STATS] ?: true,
            profile = profile
        )
    }

    val lastRemoteUrlFlow: Flow<String> = context.stereoDataStore.data.map { prefs ->
        prefs[Keys.LAST_REMOTE_URL] ?: ""
    }

    suspend fun saveCalibration(cal: StereoCalibration) {
        context.stereoDataStore.edit { prefs ->
            prefs[Keys.VIEWING_MODE] = cal.viewingMode.shaderCode
            prefs[Keys.PARALLAX] = cal.parallax
            prefs[Keys.VERTICAL_OFFSET] = cal.verticalOffset
            prefs[Keys.ROLL_DEG] = cal.rollDeg
            prefs[Keys.EYE_SCALE] = cal.eyeScale
            prefs[Keys.EYE_GAP] = cal.eyeGap
            prefs[Keys.VIGNETTE] = cal.vignette
            prefs[Keys.DEPTH_STRENGTH] = cal.depthStrength
            prefs[Keys.ASPECT_LOCK] = cal.aspectLock
            prefs[Keys.SURROUND_THEME] = cal.surroundTheme.name
            prefs[Keys.SHOW_GUIDES] = cal.showGuides
            prefs[Keys.SHOW_STATS] = cal.showStats
            prefs[Keys.PROFILE] = cal.profile.name
        }
    }

    suspend fun saveCalibrationForKey(mediaKey: String, cal: StereoCalibration) {
        val safeKey = mediaKey.take(48).replace(Regex("[^a-zA-Z0-9_]"), "_")
        context.stereoDataStore.edit { prefs ->
            prefs[floatPreferencesKey("p_$safeKey")] = cal.parallax
            prefs[floatPreferencesKey("v_$safeKey")] = cal.verticalOffset
            prefs[floatPreferencesKey("g_$safeKey")] = cal.eyeGap
        }
    }

    suspend fun saveLastRemoteUrl(url: String) {
        context.stereoDataStore.edit { prefs ->
            prefs[Keys.LAST_REMOTE_URL] = url
        }
    }
}
