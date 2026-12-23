package com.pawshield.core.game

/** One star for winning, one for keeping every puppy unhurt and one for a short line. */
data class StarRating(val unhurt: Boolean, val inkSaved: Boolean) {
    val stars: Int get() = 1 + (if (unhurt) 1 else 0) + (if (inkSaved) 1 else 0)

    companion object {
        const val MAX_STARS = 3
    }
}
