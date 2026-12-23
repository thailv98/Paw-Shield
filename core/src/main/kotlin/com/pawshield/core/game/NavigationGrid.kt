package com.pawshield.core.game

import com.pawshield.core.geometry.PlacedShape
import com.pawshield.core.geometry.Vec
import com.pawshield.core.level.Level
import kotlin.math.ceil
import kotlin.math.floor

/**
 * A coarse map of the level holding, for every cell, the number of steps to the nearest goal.
 * Bees walk downhill on it, which lets the whole swarm find a gap with one flood fill.
 */
class NavigationGrid(private val agentRadius: Float) {
    private val blocked = BooleanArray(COLUMNS * ROWS)
    private val steps = IntArray(COLUMNS * ROWS)
    private val queue = IntArray(COLUMNS * ROWS)

    fun rebuild(obstacles: Iterable<PlacedShape>, goals: Iterable<Vec>) {
        blocked.fill(false)
        obstacles.forEach(::block)
        steps.fill(UNREACHABLE)
        var tail = 0
        for (goal in goals) {
            val cell = cellAt(goal.x, goal.y)
            if (steps[cell] == UNREACHABLE) {
                steps[cell] = 0
                queue[tail++] = cell
            }
        }
        var head = 0
        while (head < tail) {
            val cell = queue[head++]
            forEachNeighbour(cell) { next ->
                if (steps[next] == UNREACHABLE) {
                    steps[next] = steps[cell] + 1
                    queue[tail++] = next
                }
            }
        }
    }

    /** The point to fly to next from ([x], [y]), or null when no goal can be reached. */
    fun nextWaypoint(x: Float, y: Float): Vec? {
        var cell = nearestReachableCell(x, y) ?: return null
        repeat(LOOK_AHEAD) {
            var best = cell
            forEachNeighbour(cell) { if (steps[it] < steps[best]) best = it }
            cell = best
        }
        return Vec((cell % COLUMNS + 0.5f) * CELL, (cell / COLUMNS + 0.5f) * CELL)
    }

    /** A bee squeezed against a wall sits in a blocked cell, so also look right next to it. */
    private fun nearestReachableCell(x: Float, y: Float): Int? {
        val cell = cellAt(x, y)
        if (steps[cell] != UNREACHABLE) return cell
        // A bee pressed against the outside of a shield must not "see" the cells inside it, so the
        // search stays below the thickness of a line plus the space a bee needs on either side.
        val column = cell % COLUMNS
        val row = cell / COLUMNS
        var best: Int? = null
        for (r in (row - 1).coerceAtLeast(0)..(row + 1).coerceAtMost(ROWS - 1)) {
            for (c in (column - 1).coerceAtLeast(0)..(column + 1).coerceAtMost(COLUMNS - 1)) {
                val candidate = r * COLUMNS + c
                if (steps[candidate] < (best?.let { steps[it] } ?: UNREACHABLE)) best = candidate
            }
        }
        return best
    }

    private fun block(obstacle: PlacedShape) {
        val reach = obstacle.shape.reach + agentRadius
        val firstColumn = floor((obstacle.x - reach) / CELL).toInt().coerceAtLeast(0)
        val lastColumn = ceil((obstacle.x + reach) / CELL).toInt().coerceAtMost(COLUMNS - 1)
        val firstRow = floor((obstacle.y - reach) / CELL).toInt().coerceAtLeast(0)
        val lastRow = ceil((obstacle.y + reach) / CELL).toInt().coerceAtMost(ROWS - 1)
        for (row in firstRow..lastRow) {
            for (column in firstColumn..lastColumn) {
                val cell = row * COLUMNS + column
                if (!blocked[cell] &&
                    obstacle.distanceTo((column + 0.5f) * CELL, (row + 0.5f) * CELL) < agentRadius
                ) {
                    blocked[cell] = true
                }
            }
        }
    }

    /** Open neighbours, without cutting diagonally across blocked corners. */
    private inline fun forEachNeighbour(cell: Int, action: (Int) -> Unit) {
        val column = cell % COLUMNS
        val row = cell / COLUMNS
        for (dr in -1..1) {
            for (dc in -1..1) {
                val c = column + dc
                val r = row + dr
                if ((dr == 0 && dc == 0) || c !in 0 until COLUMNS || r !in 0 until ROWS) continue
                val isOpen = !blocked[r * COLUMNS + c] &&
                    !blocked[row * COLUMNS + c] && !blocked[r * COLUMNS + column]
                if (isOpen) action(r * COLUMNS + c)
            }
        }
    }

    private fun cellAt(x: Float, y: Float): Int {
        val column = floor(x / CELL).toInt().coerceIn(0, COLUMNS - 1)
        val row = floor(y / CELL).toInt().coerceIn(0, ROWS - 1)
        return row * COLUMNS + column
    }

    private companion object {
        const val CELL = 0.2f
        const val COLUMNS = (Level.WIDTH / CELL + 0.5f).toInt()
        const val ROWS = (Level.HEIGHT / CELL + 0.5f).toInt()
        const val LOOK_AHEAD = 3
        const val UNREACHABLE = Int.MAX_VALUE
    }
}
