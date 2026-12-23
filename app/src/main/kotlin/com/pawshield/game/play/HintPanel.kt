package com.pawshield.game.play

import android.view.View
import android.widget.Button
import android.widget.TextView
import com.pawshield.core.economy.Economy
import com.pawshield.core.economy.SaveData
import com.pawshield.game.R
import com.pawshield.game.audio.Feedback
import com.pawshield.game.ui.CoinsView
import com.pawshield.game.ui.Panel

/** Offers the hint of a level and says what it costs. */
class HintPanel(
    root: View,
    private val feedback: Feedback,
    private val economy: Economy,
    private val onBuy: () -> Unit,
) : Panel(root, root.findViewById(R.id.hint_card)) {
    private val buy: Button = root.findViewById(R.id.hint_buy)
    private val balance: TextView = root.findViewById(R.id.hint_balance)
    private val coins: CoinsView = root.findViewById(R.id.hint_coins)
    private var save = SaveData()
    private var isFree = false

    init {
        feedback.onTap(root.findViewById(R.id.hint_cancel), ::close)
        buy.setOnClickListener {
            if (isFree || economy.canAffordHint(save)) {
                feedback.click()
                buy.isEnabled = false
                onBuy()
            } else {
                feedback.denied()
                coins.shake()
            }
        }
    }

    override fun open() {
        buy.isEnabled = true
        super.open()
    }

    /** [isFree] when the hint costs nothing this time. */
    fun show(save: SaveData, isFree: Boolean) {
        this.save = save
        this.isFree = isFree
        val context = root.context
        val cost = economy.config.hintCost
        coins.show(save.coins)
        if (isFree) {
            buy.setText(R.string.hint_use_free)
            balance.text = context.getString(R.string.hint_free_after_losses)
        } else if (save.hintTokens > 0) {
            buy.setText(R.string.hint_use_free)
            balance.text = context.getString(
                R.string.hint_free_left, context.resources.getQuantityString(R.plurals.free_hints, save.hintTokens, save.hintTokens),
            )
        } else {
            buy.text = context.getString(R.string.hint_buy, cost)
            balance.text = if (save.coins >= cost) {
                context.getString(R.string.hint_balance, context.resources.getQuantityString(R.plurals.coins, save.coins, save.coins))
            } else {
                context.resources.getQuantityString(R.plurals.hint_not_enough, cost - save.coins, cost - save.coins)
            }
        }
        buy.alpha = if (isFree || economy.canAffordHint(save)) 1f else 0.6f
    }
}
