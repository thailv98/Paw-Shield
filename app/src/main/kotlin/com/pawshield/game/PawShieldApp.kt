package com.pawshield.game

import android.app.Application
import com.pawshield.core.level.LevelRepository
import com.pawshield.game.save.Days
import com.pawshield.game.save.SaveStore
import com.pawshield.game.settings.SettingsStore

/** Holds what must outlive a single activity. */
class PawShieldApp : Application() {
    val levels by lazy { LevelRepository { path -> assets.open(path).bufferedReader().use { it.readText() } } }
    val economy get() = levels.economy
    val saveStore by lazy { SaveStore(this, economy) }
    val settingsStore by lazy { SettingsStore(this) }

    /** The current local day; replaceable to test what happens on the days after. */
    var today: () -> Long = Days::today
}
