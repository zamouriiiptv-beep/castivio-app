package com.castivio.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.castivio.domain.PlaybackQualitySettings
import com.castivio.domain.AutoLoadSetting
import com.castivio.domain.PictureCache
import com.castivio.domain.TrackLanguage
import com.castivio.domain.TrackLanguagePreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * What Settings holds of its own: the preferred languages and the picture cache. The rest of the screen -- the motion
 * level, the hidden items, the lock's password, the licence -- belongs to the application and is handed in by it.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val languages: TrackLanguagePreferences,
    private val pictures: PictureCache,
    private val autoLoad: AutoLoadSetting,
    /** How the picture reaches the screen (Settings → Player). Defaulted to neither, for a Settings with nowhere to keep them. */
    private val quality: PlaybackQualitySettings = PlaybackQualitySettings.Off,
) : ViewModel() {

    private val _state = MutableStateFlow(
        SettingsState(
            audio = languages.audio(),
            subtitle = languages.subtitle(),
            matchFrameRate = quality.matchFrameRate(),
            highestQuality = quality.highestQuality(),
            tunneling = quality.tunneling(),
        ),
    )
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    init {
        measure()
        viewModelScope.launch { autoLoad.enabled.collect { on -> _state.value = _state.value.copy(autoLoad = on) } }
    }

    /** The films, the series and the radio brought in by themselves, or not (Settings → Library). */
    fun setAutoLoad(on: Boolean) {
        autoLoad.set(on)
    }

    /** The screen set to the channel's rate while a channel plays, or left as the system set it (Settings → Player). */
    fun setMatchFrameRate(on: Boolean) {
        quality.setMatchFrameRate(on)
        _state.value = _state.value.copy(matchFrameRate = on)
    }

    /** A channel offered at several qualities played at its highest from the start, or not (Settings → Player). */
    fun setHighestQuality(on: Boolean) {
        quality.setHighestQuality(on)
        _state.value = _state.value.copy(highestQuality = on)
    }

    /** The picture and the sound straight to the set's own chip, or through the app (Settings → Player, on a television). */
    fun setTunneling(on: Boolean) {
        quality.setTunneling(on)
        _state.value = _state.value.copy(tunneling = on)
    }

    fun setAudio(language: TrackLanguage?) {
        languages.setAudio(language)
        _state.value = _state.value.copy(audio = language)
    }

    fun setSubtitle(language: TrackLanguage?) {
        languages.setSubtitle(language)
        _state.value = _state.value.copy(subtitle = language)
    }

    /** Empties the pictures' cache, and says how much it holds after -- nothing, or what a screen drew meanwhile. */
    fun clearPictures() {
        if (_state.value.clearing) return
        _state.value = _state.value.copy(clearing = true)
        viewModelScope.launch {
            try {
                pictures.clear()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A cache that could not be emptied is measured as it is: the size says what happened.
            }
            _state.value = _state.value.copy(clearing = false)
            measure()
        }
    }

    private fun measure() {
        viewModelScope.launch {
            val bytes = try {
                pictures.sizeBytes()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            _state.value = _state.value.copy(pictureBytes = bytes)
        }
    }
}

/** Settings' own part of the screen. [pictureBytes] is null until it is measured, or when it could not be. */
data class SettingsState(
    val audio: TrackLanguage? = null,
    val subtitle: TrackLanguage? = null,
    val pictureBytes: Long? = null,
    val clearing: Boolean = false,
    /** Whether the sections are brought in by themselves: on until the viewer turns it off. */
    val autoLoad: Boolean = true,
    /** The screen matched to the channel's frame rate: on until the viewer turns it off. */
    val matchFrameRate: Boolean = true,
    /** The highest of a channel's qualities from the start: on until the viewer turns it off. */
    val highestQuality: Boolean = true,
    /** The direct path to the set's chip: off until the viewer turns it on. */
    val tunneling: Boolean = false,
)
