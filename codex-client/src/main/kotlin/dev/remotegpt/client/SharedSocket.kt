package dev.remotegpt.client

/** Probe the configured listener before requesting any service changes. */
suspend fun <T> connectSharedSocket(
    customSocket: Boolean,
    allowBootstrap: Boolean,
    probe: suspend () -> T,
    bootstrap: suspend () -> Unit,
): T {
    try {
        return probe()
    } catch (missing: SharedSocketUnavailable) {
        if (customSocket) throw missing
        if (!allowBootstrap) throw DaemonNotRunning()
    }
    try {
        bootstrap()
    } catch (occupied: SharedSocketInUse) {
        // Another client can claim the socket between our first probe and setup.
        return try {
            probe()
        } catch (_: SharedSocketUnavailable) {
            throw occupied
        }
    }
    return probe()
}
