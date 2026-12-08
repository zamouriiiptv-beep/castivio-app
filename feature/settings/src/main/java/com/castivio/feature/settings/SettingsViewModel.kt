package com.castivio.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.castivio.domain.PictureCache
import com.castivio.domain.RefreshEvery
import com.castivio.domain.RefreshSchedule
import com.castivio.domain.ScreenRateMatching
import com.castivio.domain.SectionCatalogue
import com.castivio.domain.SourceRepository
import com.castivio.domain.TrackLanguage
import com.castivio.domain.TrackLanguagePreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.TimeZone
import javax.inject.Inject

/**
 * What Settings holds of its own: the preferred languages, the screen's rate matching and the picture cache. The rest of the screen -- the motion
 * level, the hidden items, the lock's password, the licence -- belongs to the application and is handed in by it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val languages: TrackLanguagePreferences,
    private val pictures: PictureCache,
    private val screenRates: ScreenRateMatching = ScreenRateMatching.Always,
    private val schedule: RefreshSchedule = RefreshSchedule.Default,
    /** The active subscription and when its sections arrived, for the Library row's "last refreshed". None in a test. */
    sources: SourceRepository? = null,
    marks: SectionCatalogue? = null,
) : ViewModel() {

    private val _state = MutableStateFlow(
        SettingsState(
            audio = languages.audio(),
            subtitle = languages.subtitle(),
            screenRate = screenRates.on(),
            refreshEvery = schedule.every(),
        ),
    )
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    init {
        measure()
        if (sources != null && marks != null) {
            viewModelScope.launch {
                sources.active()
                    .flatMapLatest { active -> if (active == null) flowOf(emptyMap()) else marks.loaded(active.id) }
                    .collect { loaded ->
                        val last = loaded.values.maxOrNull()
                            ?.let { refreshedAt(it, System.currentTimeMillis(), TimeZone.getDefault()) }
                        _state.update { it.copy(lastRefresh = last) }
                    }
            }
        }
    }

    /** How often the lists are fetched again by themselves: see [RefreshEvery]. Read by Home the next time Castivio opens. */
    fun setRefreshEvery(every: RefreshEvery) {
        schedule.set(every)
        _state.update { it.copy(refreshEvery = every) }
    }

    fun setAudio(language: TrackLanguage?) {
        languages.setAudio(language)
        _state.value = _state.value.copy(audio = language)
    }

    fun setSubtitle(language: TrackLanguage?) {
        languages.setSubtitle(language)
        _state.value = _state.value.copy(subtitle = language)
    }

    /** Whether the player sets the screen to the channel's frame rate: see [ScreenRateMatching]. */
    fun setScreenRate(on: Boolean) {
        screenRates.set(on)
        _state.value = _state.value.copy(screenRate = on)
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
    val screenRate: Boolean = true,
    val refreshEvery: RefreshEvery = RefreshEvery.DEFAULT,
    /** When the active subscription's lists last arrived, or null where there is none. */
    val lastRefresh: RefreshedAt? = null,
    val pictureBytes: Long? = null,
    val clearing: Boolean = false,
)
