package com.pawshield.game.rewards

import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import com.pawshield.core.economy.DailyStatus
import com.pawshield.core.economy.Reward
import com.pawshield.game.R
import com.pawshield.game.audio.Feedback
import com.pawshield.game.ui.Panel

/** The week of daily treats. */
class DailyPanel(
    root: View,
    feedback: Feedback,
    rewards: List<Reward>,
    onClaim: () -> Unit,
) : Panel(root, root.findViewById(R.id.daily_card)) {
    private val claim: Button = root.findViewById(R.id.daily_claim)
    private val cells = rewards.mapIndexed { day, reward -> DailyCellView(root.context, day, reward) }
    private var status: DailyStatus? = null

    init {
        val grid: LinearLayout = root.findViewById(R.id.daily_grid)
        for (row in cells.chunked(COLUMNS)) {
            val line = LinearLayout(root.context)
            for (cell in row) {
                // The last day fills what is left of its row, to stand out.
                val weight = if (cell === cells.last()) (COLUMNS - row.size + 1).toFloat() else 1f
                line.addView(cell, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight))
            }
            grid.addView(line)
        }
        feedback.onTap(root.findViewById(R.id.daily_close), ::close)
        claim.setOnClickListener {
            if (status?.canClaim == true) {
                claim.isEnabled = false
                onClaim()
            }
        }
    }

    fun show(status: DailyStatus) {
        this.status = status
        cells.forEachIndexed { day, cell ->
            cell.state = when {
                day < status.claimedThisWeek -> DailyCellView.State.CLAIMED
                day == status.day && status.canClaim -> DailyCellView.State.TODAY
                day == status.claimedThisWeek -> DailyCellView.State.WAITING
                else -> DailyCellView.State.LATER
            }
        }
        claim.isEnabled = status.canClaim
        claim.setText(if (status.canClaim) R.string.daily_claim else R.string.daily_claimed)
    }

    fun celebrate(day: Int) = cells.getOrNull(day)?.celebrate()

    private companion object {
        const val COLUMNS = 4
    }
}
