package com.castivio.domain

/**
 * Whether this device may hand the picture and the sound straight to its own chip (tunneled playback).
 *
 * Not a setting (owner, 2026-12-01): the player decides, as it decides the frame rate and the quality. Tunneling is
 * tried where the device has a decoder that can do it, and on most sets the motion is smoother and the sound better in
 * step for it. A few sets show nothing at all with it. So the first opening that draws nothing with it is the answer
 * for this device, kept from then on, and every later opening plays the ordinary way -- a viewer never sees a black
 * screen twice.
 */
interface TunnelingVerdict {
    /** True until this device has been found not to show a tunneled picture. */
    fun allowed(): Boolean

    /** This device drew nothing with tunneling: never ask for it again. */
    fun refuse()

    /** Never tunnels: what a player with nowhere to keep the answer -- a test -- has. */
    object Never : TunnelingVerdict {
        override fun allowed(): Boolean = false
        override fun refuse() = Unit
    }
}
