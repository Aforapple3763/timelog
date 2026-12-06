package com.timelog.data

/** Notifies Android surfaces (home-screen widget, Quick Settings tile) when logs change. */
interface SystemSurfaceRefresher {
    fun refresh()
}
