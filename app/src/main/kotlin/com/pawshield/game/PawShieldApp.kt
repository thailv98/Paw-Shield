package com.pawshield.game

import android.app.Application
import com.pawshield.core.level.LevelRepository
import com.pawshield.game.progress.ProgressStore

/** Holds what must outlive a single activity. */
class PawShieldApp : Application() {
    val levels by lazy { LevelRepository { path -> assets.open(path).bufferedReader().use { it.readText() } } }
    val progressStore by lazy { ProgressStore(this) }
}
