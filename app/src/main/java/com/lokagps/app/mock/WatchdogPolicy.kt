package com.lokagps.app.mock

/**
 * Pure watchdog timing rules. Kept free of Android imports so they can be unit tested on the JVM.
 */
object WatchdogPolicy {
    const val WATCHDOG_INTERVAL_MS = 15_000L
    const val HEARTBEAT_STALE_MS = 10_000L

    /** Missing, inactive, or older than [HEARTBEAT_STALE_MS] wall-clock millis counts as stale. */
    fun isHeartbeatStale(nowMillis: Long, heartbeat: InjectorHeartbeat?): Boolean {
        if (heartbeat == null || !heartbeat.active) return true
        if (heartbeat.timestampMillis <= 0L) return true
        return nowMillis - heartbeat.timestampMillis > HEARTBEAT_STALE_MS
    }

    /** A recovery launch is needed only when the session snapshot is active and the injector is stale. */
    fun shouldRecover(
        nowMillis: Long,
        snapshot: InjectionSnapshot?,
        heartbeat: InjectorHeartbeat?,
    ): Boolean = snapshot?.active == true && isHeartbeatStale(nowMillis, heartbeat)
}
