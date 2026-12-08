package com.videostudio.app.data

import android.content.Context

/**
 * 3.38 (owner: "collect all the free AI keys the app supports into one file I can import"): a plain, human-editable
 * text file listing every free AI provider the app uses, each with the page where YOU create your own free key and an
 * empty slot to paste it into. Open each link, sign in, copy your key, paste it after the "=", then import the file in
 * the app once. Keys are never collected from the internet: every provider gives a key only to its own signed-in owner.
 *
 * Format: one "pref = value" per line; lines starting with # are notes; blank lines are ignored. Only the known key
 * names below are read, so an edited file can never change anything but the keys. The same file the app writes from
 * Settings → "Export my keys to a file".
 */
object KeysFile {
    data class Field(val pref: String, val label: String, val page: String, val note: String, val free: Boolean = true)

    /** Every key the app can use, free ones first. gemini_free_keys and cloudflare are the only multi/paired ones. */
    val FIELDS: List<Field> = listOf(
        Field("gemini_free_keys", "Free Gemini keys (the main writer — make 2 or 3)", "https://aistudio.google.com/apikey",
            "Free. Best quality. Separate several keys with commas. Used before everything else."),
        Field("zai_key", "Z.ai GLM (free, most room)", "https://z.ai/manage-apikey/apikey-list", "Free tier, large daily limit."),
        Field("nvidia_key", "NVIDIA", "https://build.nvidia.com", "Free. Kimi, DeepSeek, GLM, Qwen."),
        Field("groq_key", "Groq", "https://console.groq.com/keys", "Free, very fast."),
        Field("llm7_key", "LLM7.io", "https://token.llm7.io", "Free. DeepSeek, GLM."),
        Field("cerebras_key", "Cerebras", "https://cloud.cerebras.ai/", "Free tier."),
        Field("sambanova_key", "SambaNova", "https://cloud.sambanova.ai/apis", "Free tier."),
        Field("huggingface_key", "Hugging Face", "https://huggingface.co/settings/tokens", "Free. A Read token is enough."),
        Field("github_models_key", "GitHub Models", "https://github.com/settings/tokens", "Free. A fine-grained token with Models access."),
        Field("scaleway_key", "Scaleway", "https://console.scaleway.com/generative-api/models", "Free tier."),
        Field("modelscope_key", "ModelScope", "https://modelscope.cn/my/myaccesstoken", "Free. DeepSeek, Qwen."),
        Field("opencode_key", "OpenCode Zen", "https://opencode.ai/auth", "Free tier."),
        Field("gonka_key", "Gonka Broker", "https://app.gonkabroker.com/signup", "Free tier."),
        Field("ollama_key", "Ollama Cloud", "https://ollama.com/settings/keys", "Free tier."),
        Field("kilo_key", "Kilo Code", "https://app.kilo.ai/profile", "Free models only."),
        Field("cohere_key", "Cohere", "https://dashboard.cohere.com/api-keys", "Free trial key."),
        Field("agnes_key", "Agnes AI", "https://platform.agnes-ai.com/settings/apiKeys", "Free tier."),
        Field("xai_key", "Grok (xAI)", "https://console.x.ai/", "Free credits."),
        Field("chutes_key", "Chutes.ai", "https://chutes.ai/", "Free tier."),
        Field("glhf_key", "Glhf.chat", "https://glhf.chat/", "Free tier."),
        Field("ovh_key", "OVHcloud AI", "https://www.ovhcloud.com/en/public-cloud/ai-endpoints/catalog/", "Free. Works keyless too; a key raises the limit."),
        Field("alibaba_key", "Alibaba Qwen", "https://modelstudio.console.alibabacloud.com/", "Free tier."),
        Field("mistral_key", "Mistral", "https://console.mistral.ai/api-keys", "Free tier."),
        Field("openrouter_key", "OpenRouter", "https://openrouter.ai/keys", "Free. Only its :free models are used."),
        Field("siliconflow_key", "SiliconFlow", "https://cloud.siliconflow.com/account/ak", "Free tier."),
        Field("cloudflare_account", "Cloudflare account ID", "https://dash.cloudflare.com/profile/api-tokens", "Free. Workers AI. Needs the token below too."),
        Field("cloudflare_token", "Cloudflare API token", "https://dash.cloudflare.com/profile/api-tokens", "Free. Workers AI token."),
        Field("pollinations_key", "Pollinations", "https://enter.pollinations.ai", "Free. Optional (works keyless as a last resort)."),
        Field("pexels_key", "Pexels (photos & video)", "https://www.pexels.com/api/", "Free. Real pictures and 3D clips."),
        Field("pixabay_key", "Pixabay (photos & video)", "https://pixabay.com/api/docs/", "Free. Real pictures and 3D clips."),
        Field("gemini_key", "Paid Gemini key (optional, last resort)", "https://aistudio.google.com/apikey", "Only used when every free key above is busy or used up.", free = false),
    )

    private val BY_PREF = FIELDS.associateBy { it.pref }

    /** The template to fill in. Existing keys from this phone are written in, so an export doubles as a backup. */
    fun template(context: Context): String {
        val p = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val sb = StringBuilder()
        sb.append("# Video Studio — AI keys\n")
        sb.append("# HOW TO USE: open each link, sign in, copy your own free key, and paste it after the \"=\".\n")
        sb.append("# Then in the app tap: Import keys from a file, and pick this file. That loads them all at once.\n")
        sb.append("# You do not need every one — more keys just means the app never runs out. The free Gemini keys matter most.\n")
        sb.append("# Keep this file safe: anyone who has it has your keys.\n\n")
        for (f in FIELDS) {
            val current = p.getString(f.pref, "").orEmpty()
            sb.append("# ${f.label}\n")
            sb.append("# ${f.note}\n")
            sb.append("# Get it here: ${f.page}\n")
            sb.append("${f.pref} = ${current}\n\n")
        }
        return sb.toString()
    }

    /** Reads a filled-in file. Returns how many keys were set. Only known key names are read; everything else is ignored. */
    fun import(context: Context, text: String): Int {
        val e = context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
        var n = 0
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val eq = line.indexOf('=')
            if (eq <= 0) continue
            val pref = line.substring(0, eq).trim()
            var value = line.substring(eq + 1).trim()
            // Allow a trailing "# note" on the value line, but keep "#" inside a real key untouched.
            if (' ' in value && value.contains(" #")) value = value.substringBefore(" #").trim()
            if (pref !in BY_PREF || value.isEmpty()) continue
            e.putString(pref, value)
            n++
        }
        e.commit()
        return n
    }
}
