package com.pawshield.game.ui

import android.content.Context
import android.util.AttributeSet
import android.widget.LinearLayout

/** A column that fills narrow screens but does not stretch across tablets. */
class CardLayout @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : LinearLayout(context, attrs) {
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val max = (MAX_WIDTH_DP * resources.displayMetrics.density).toInt()
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val spec = if (width > max) MeasureSpec.makeMeasureSpec(max, MeasureSpec.getMode(widthMeasureSpec)) else widthMeasureSpec
        super.onMeasure(spec, heightMeasureSpec)
    }

    private companion object {
        const val MAX_WIDTH_DP = 360
    }
}
