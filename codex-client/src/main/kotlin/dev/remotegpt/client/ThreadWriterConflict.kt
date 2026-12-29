package dev.remotegpt.client

private val activeWriter = Regex("""\bthread\s+\S+\s+already has an active writer\b""", RegexOption.IGNORE_CASE)

/** The app server may wrap a writer lock failure in a thread-store conflict. */
fun RpcException.isThreadWriterConflict(): Boolean {
    val rpcMethod = method ?: return false
    if (!rpcMethod.startsWith("thread/") && !rpcMethod.startsWith("turn/")) return false
    val detail = message ?: return false
    return activeWriter.containsMatchIn(detail) ||
        (rpcMethod in setOf("thread/resume", "turn/start", "turn/steer") &&
            detail.contains("thread-store conflict:", ignoreCase = true))
}
