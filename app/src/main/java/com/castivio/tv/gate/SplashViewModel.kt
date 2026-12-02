package com.castivio.tv.gate

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.castivio.domain.entitlement.StartDestination
import com.castivio.domain.portal.AppOpening
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Where the app opens.
 *
 * Null while the gates are still being asked, which is the only reason this is a state at all —
 * the decision itself is nine lines of pure code in `startDestination`, already tested against
 * every crossing between the two gates, and the rules about asking the website first are in
 * [AppOpening], tested without a device.
 */
internal data class SplashState(val destination: StartDestination? = null)

/**
 * Hands the gate's question to [AppOpening] and keeps its answers.
 *
 * `establish()` still comes first, inside [AppOpening], because a device with no entitlement has
 * to be given one before it can be judged — in a debug build that is the local trial, and in a
 * release build it is a request to a licence server that does not exist yet, which fails closed
 * on purpose.
 *
 * **The website is not asked here.** A subscription sent from it arrives when Refresh is pressed,
 * on the first screen or on Home (owner, 2026-12-02): each ask writes on the portal, whose daily
 * allowance every device shares.
 *
 * It reads the active provider directly rather than observing it: this decides once, before the
 * first screen, and a flow that kept re-deciding where the app should be while the user was
 * already somewhere would be a navigation bug waiting for a slow import. The only later move
 * is the one it is told about — an activation that finished.
 */
@HiltViewModel
internal class SplashViewModel @Inject constructor(
    private val opening: AppOpening,
) : ViewModel() {

    private val _state = MutableStateFlow(SplashState())
    val state: StateFlow<SplashState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            opening.opening().collect { _state.value = SplashState(it) }
        }
    }

    /** Re-asks after activation finishes, so the app moves on for the right reason. */
    fun refresh() {
        viewModelScope.launch { _state.value = SplashState(opening.settled()) }
    }
}
