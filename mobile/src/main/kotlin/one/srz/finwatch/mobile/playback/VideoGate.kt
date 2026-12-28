package one.srz.finwatch.mobile.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Whether the player screen is in front right now. Video only plays while it
 * is: when the car starts moving, Android Auto covers the activity, which
 * closes the gate. PlaybackService enforces it, so neither the steering wheel
 * buttons nor the car's media controls can bring a video back while driving.
 */
object VideoGate {
    private val state = MutableStateFlow(false)
    val isOpen: StateFlow<Boolean> get() = state

    fun set(open: Boolean) {
        state.value = open
    }
}
