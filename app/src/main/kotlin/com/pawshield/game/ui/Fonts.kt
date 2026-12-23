package com.pawshield.game.ui

import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.pawshield.game.R

/** The game's typeface. Set in code because fonts in XML only work from Android 8 on. */
object Fonts {
    fun title(view: View): Typeface = ResourcesCompat.getFont(view.context, R.font.baloo2_extrabold)!!

    fun text(view: View): Typeface = ResourcesCompat.getFont(view.context, R.font.baloo2_semibold)!!

    /** Applies the font to every text below [root]; bold text gets the heavy cut. */
    fun applyTo(root: View) {
        if (root is TextView) root.typeface = if (root.typeface?.isBold == true) title(root) else text(root)
        if (root is ViewGroup) for (i in 0 until root.childCount) applyTo(root.getChildAt(i))
    }
}
