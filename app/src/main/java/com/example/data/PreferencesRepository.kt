package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AudioBitrateOption
import com.example.model.BackgroundMode
import com.example.model.OutputResolution
import com.example.model.SolidColorPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "audio_to_mp4_prefs"
)

data class SavedStudioSettings(
    val resolution: OutputResolution = OutputResolution.HD_720P,
    val bitrateOption: AudioBitrateOption = AudioBitrateOption.AUTO_COPY,
    val backgroundMode: BackgroundMode = BackgroundMode.ALBUM_ART,
    val solidColorId: String = SolidColorPreset.Presets.first().id,
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val RESOLUTION = stringPreferencesKey("resolution")
        val BITRATE = stringPreferencesKey("bitrate")
        val BG_MODE = stringPreferencesKey("bg_mode")
        val SOLID_COLOR = stringPreferencesKey("solid_color")
    }

    val settingsFlow: Flow<SavedStudioSettings> = context.studioPrefsDataStore.data.map { prefs ->
        val res = prefs[Keys.RESOLUTION]?.let { runCatching { OutputResolution.valueOf(it) }.getOrNull() }
            ?: OutputResolution.HD_720P
        val bitrate = prefs[Keys.BITRATE]?.let { runCatching { AudioBitrateOption.valueOf(it) }.getOrNull() }
            ?: AudioBitrateOption.AUTO_COPY
        val bgMode = prefs[Keys.BG_MODE]?.let { runCatching { BackgroundMode.valueOf(it) }.getOrNull() }
            ?: BackgroundMode.ALBUM_ART
        val solidId = prefs[Keys.SOLID_COLOR] ?: SolidColorPreset.Presets.first().id
        SavedStudioSettings(res, bitrate, bgMode, solidId)
    }

    suspend fun saveResolution(resolution: OutputResolution) {
        context.studioPrefsDataStore.edit { it[Keys.RESOLUTION] = resolution.name }
    }

    suspend fun saveBitrate(bitrate: AudioBitrateOption) {
        context.studioPrefsDataStore.edit { it[Keys.BITRATE] = bitrate.name }
    }

    suspend fun saveBackgroundMode(mode: BackgroundMode) {
        context.studioPrefsDataStore.edit { it[Keys.BG_MODE] = mode.name }
    }

    suspend fun saveSolidColor(presetId: String) {
        context.studioPrefsDataStore.edit { it[Keys.SOLID_COLOR] = presetId }
    }
}
