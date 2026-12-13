package com.secure.codereviewer

/**
 * Small build-time switches. Change a value and rebuild.
 */
object AppConfig {
    /**
     * Show the Favourites card on the Dashboard.
     * false = the entry is hidden (star buttons in the Editor still save code).
     */
    const val SHOW_FAVORITES = true

    /** Show the "Shared with me" card on the Dashboard. */
    const val SHOW_SHARES = true
}
