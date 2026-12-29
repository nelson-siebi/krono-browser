package com.krono.browser

import com.krono.browser.core.engine.KronoSessionProfile

/**
 * Second independent Android app window (`taskAffinity="com.krono.browser.session2"`).
 * Appears as its own separate app in Android Recents & Split-Screen, automatically bound
 * to [KronoSessionProfile.SESSION_2] (`contextId = "krono_isolated_session_2"`) so users
 * can run two separate Google / Colab accounts simultaneously without mixing cookies.
 */
class KronoSecondWindowActivity : MainActivity() {
    override val defaultSessionProfile: KronoSessionProfile = KronoSessionProfile.SESSION_2
}
