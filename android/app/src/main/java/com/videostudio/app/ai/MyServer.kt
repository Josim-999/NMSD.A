package com.videostudio.app.ai

/**
 * 3.52: the owner's own AI server (Open WebUI, Harbor, local-ai-packaged, Ollama, LiteLLM, vLLM… any OpenAI-compatible
 * endpoint), the "thin app + your own gateway" design: the app ships no model, it only calls the server over HTTPS.
 * Owner's order: it writes first; when it is off, slow or not set, the locked free engine runs exactly as before.
 */
object MyServer {
    /** How long the owner's server may take before the free engine takes over (CPU-only Ollama is slower than this). */
    const val WAIT_MS = 75_000L

    /**
     * The API base for a pasted address. Accepts the full chat URL, a base, or just the host:
     *  - "…/chat/completions" → that base
     *  - Ollama on port 11434 with no path → "/v1"
     *  - Open WebUI (anything else with no path) → "/api"
     */
    fun base(url: String): String {
        var u = url.trim().trimEnd('/')
        if (u.isBlank()) return ""
        if (!u.startsWith("http://") && !u.startsWith("https://")) u = "https://$u"
        u = u.removeSuffix("/chat/completions")
        val path = u.substringAfter("://").substringAfter('/', "")
        if (path.isNotEmpty()) return u
        return if (u.endsWith(":11434")) "$u/v1" else "$u/api"
    }

    /** A writer for the free engine's own runner; null when no address is set. */
    fun provider(url: String, key: String, model: String): BackupProvider? {
        val b = base(url)
        if (b.isBlank()) return null
        return BackupProvider(
            "myserver", "My AI server", b, key.trim(),
            if (model.isNotBlank()) listOf(model.trim()) else emptyList(),
            needsKey = false, maxModels = 2,
        )
    }
}
