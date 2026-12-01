package com.timelog.domain

/**
 * A GitHub-style identicon: a 5x5 grid mirrored left/right, plus a hue.
 * Fully determined by [seed], so the avatar generated on first launch is stable.
 */
data class Identicon(val cells: List<Boolean>, val hue: Float) {
    init {
        require(cells.size == SIZE * SIZE)
    }

    fun isFilled(row: Int, col: Int): Boolean = cells[row * SIZE + col]

    companion object {
        const val SIZE = 5

        fun from(seed: Long): Identicon {
            // SplitMix64: cheap, well-distributed, and identical on every device.
            var state = seed
            fun next(): Long {
                state += -0x61c8864680b583ebL
                var z = state
                z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
                z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
                return z xor (z ushr 31)
            }

            val hue = ((next() ushr 11).toDouble() / (1L shl 53).toDouble() * 360.0).toFloat()
            val half = (SIZE + 1) / 2 // 3 columns, mirrored to 5
            var bits = next()
            val cells = MutableList(SIZE * SIZE) { false }
            var filled = 0
            for (row in 0 until SIZE) {
                for (col in 0 until half) {
                    val on = (bits and 1L) == 1L
                    bits = bits ushr 1
                    cells[row * SIZE + col] = on
                    cells[row * SIZE + (SIZE - 1 - col)] = on
                    if (on) filled++
                }
            }
            // Avoid an empty avatar: fill the centre column if nothing was set.
            if (filled == 0) for (row in 0 until SIZE) cells[row * SIZE + SIZE / 2] = true
            return Identicon(cells, hue)
        }
    }
}
