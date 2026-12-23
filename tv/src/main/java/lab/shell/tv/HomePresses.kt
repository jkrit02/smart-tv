package lab.shell.tv

/**
 * Decides when [HomeButtonService] opens the Shell, or the TV's own home screen. It never holds on to the viewer: holding
 * Home always gets to the TV's own home screen, and a TV that keeps bringing that up by itself wins.
 */
class HomePresses {
    /** Whether the viewer asked for the TV's own home screen, and hasn't pressed Home since. */
    private var tvHomeWanted = false
    private val opened = ArrayDeque<Long>()

    /** Home was pressed briefly: open the Shell. */
    fun pressed() {
        tvHomeWanted = false
        opened.clear()
    }

    /** Home was held, or the TV's own home screen chosen in Settings: open that. */
    fun wantsTvHome() {
        tvHomeWanted = true
    }

    /** The TV's own home screen came up, at [nowMs]. Whether to open the Shell over it, as when the TV has just been turned on. */
    fun tvHomeShown(nowMs: Long): Boolean {
        if (tvHomeWanted) return false
        while (opened.isNotEmpty() && nowMs - opened.first() > WITHIN_MS) opened.removeFirst()
        if (opened.size >= MOST_OPENED) {
            tvHomeWanted = true
            return false
        }
        opened.addLast(nowMs)
        return true
    }

    private companion object {
        const val MOST_OPENED = 3
        const val WITHIN_MS = 20_000L
    }
}
