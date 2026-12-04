package com.videostudio.app.ai

import com.videostudio.app.data.Scene

/**
 * Safety net for logos: when a scene names a well-known company, product or app but the script did
 * not mark it ("brand"/"domain"), this marks it with the brand's official domain, so the verified
 * logo appears. Case-sensitive whole-word matches only; names that are also ordinary words
 * ("Apple", "Amazon", "Meta"...) count only mid-sentence, never as the first word.
 */
object BrandSpotter {
    /** Brand name as written -> official domain. Longer names are tried first. */
    val BRANDS: Map<String, String> = linkedMapOf(
        // AI and tech
        "ChatGPT" to "chatgpt.com", "OpenAI" to "openai.com", "Google Gemini" to "gemini.google.com", "Gemini" to "gemini.google.com",
        "Claude" to "claude.ai", "Anthropic" to "anthropic.com", "Microsoft Copilot" to "copilot.microsoft.com", "Copilot" to "copilot.microsoft.com",
        "DeepSeek" to "deepseek.com", "Perplexity" to "perplexity.ai", "Midjourney" to "midjourney.com", "Mistral" to "mistral.ai", "Grok" to "x.ai", "xAI" to "x.ai",
        "Hugging Face" to "huggingface.co", "Nvidia" to "nvidia.com", "NVIDIA" to "nvidia.com", "Intel" to "intel.com", "AMD" to "amd.com", "Qualcomm" to "qualcomm.com",
        "Google" to "google.com", "YouTube" to "youtube.com", "Android" to "android.com", "Gmail" to "gmail.com", "Microsoft" to "microsoft.com", "Windows" to "microsoft.com",
        "Xbox" to "xbox.com", "Apple" to "apple.com", "iPhone" to "apple.com", "iPad" to "apple.com", "MacBook" to "apple.com", "Siri" to "apple.com",
        "Samsung" to "samsung.com", "Sony" to "sony.com", "PlayStation" to "playstation.com", "Nintendo" to "nintendo.com", "Huawei" to "huawei.com", "Xiaomi" to "mi.com",
        "IBM" to "ibm.com", "Oracle" to "oracle.com", "Salesforce" to "salesforce.com", "Adobe" to "adobe.com", "Photoshop" to "adobe.com", "Canva" to "canva.com",
        "Figma" to "figma.com", "Zoom" to "zoom.us", "Slack" to "slack.com", "Dropbox" to "dropbox.com", "GitHub" to "github.com", "Linux" to "linux.org", "Firefox" to "mozilla.org",
        "Tesla" to "tesla.com", "SpaceX" to "spacex.com", "Starlink" to "starlink.com", "NASA" to "nasa.gov", "Boeing" to "boeing.com", "Airbus" to "airbus.com",
        // Social and apps
        "Facebook" to "facebook.com", "Instagram" to "instagram.com", "WhatsApp" to "whatsapp.com", "Threads" to "threads.net", "Meta" to "meta.com", "TikTok" to "tiktok.com",
        "Snapchat" to "snapchat.com", "Reddit" to "reddit.com", "LinkedIn" to "linkedin.com", "Pinterest" to "pinterest.com", "Discord" to "discord.com", "Telegram" to "telegram.org",
        "Twitter" to "x.com", "Twitch" to "twitch.tv", "Spotify" to "spotify.com", "Netflix" to "netflix.com", "Disney+" to "disneyplus.com", "Disney" to "disney.com",
        "Hulu" to "hulu.com", "HBO" to "hbo.com", "Uber" to "uber.com", "Lyft" to "lyft.com", "Airbnb" to "airbnb.com", "DoorDash" to "doordash.com", "Duolingo" to "duolingo.com",
        "Wikipedia" to "wikipedia.org", "PayPal" to "paypal.com", "Venmo" to "venmo.com", "Stripe" to "stripe.com", "Robinhood" to "robinhood.com", "Coinbase" to "coinbase.com",
        "Bitcoin" to "bitcoin.org", "Ethereum" to "ethereum.org", "Shopify" to "shopify.com", "eBay" to "ebay.com", "Etsy" to "etsy.com", "Alibaba" to "alibaba.com", "Temu" to "temu.com", "Shein" to "shein.com",
        // Retail, food, consumer
        "Amazon" to "amazon.com", "Walmart" to "walmart.com", "Costco" to "costco.com", "Target" to "target.com", "IKEA" to "ikea.com", "Best Buy" to "bestbuy.com", "Home Depot" to "homedepot.com",
        "McDonald's" to "mcdonalds.com", "Starbucks" to "starbucks.com", "Coca-Cola" to "coca-cola.com", "Pepsi" to "pepsi.com", "PepsiCo" to "pepsico.com", "Burger King" to "bk.com",
        "KFC" to "kfc.com", "Subway" to "subway.com", "Domino's" to "dominos.com", "Taco Bell" to "tacobell.com", "Chipotle" to "chipotle.com", "Red Bull" to "redbull.com", "Nestlé" to "nestle.com",
        "Nike" to "nike.com", "Adidas" to "adidas.com", "Puma" to "puma.com", "Under Armour" to "underarmour.com", "Lululemon" to "lululemon.com", "Zara" to "zara.com", "H&M" to "hm.com",
        "Rolex" to "rolex.com", "Gucci" to "gucci.com", "Louis Vuitton" to "louisvuitton.com", "Chanel" to "chanel.com", "LEGO" to "lego.com", "Mattel" to "mattel.com",
        // Cars
        "Toyota" to "toyota.com", "Honda" to "honda.com", "Ford" to "ford.com", "Chevrolet" to "chevrolet.com", "BMW" to "bmw.com", "Mercedes-Benz" to "mercedes-benz.com",
        "Audi" to "audi.com", "Volkswagen" to "vw.com", "Porsche" to "porsche.com", "Ferrari" to "ferrari.com", "Lamborghini" to "lamborghini.com", "Hyundai" to "hyundai.com", "Kia" to "kia.com",
        "Nissan" to "nissanusa.com", "Rivian" to "rivian.com", "BYD" to "byd.com",
        // Finance, media, other
        "Visa" to "visa.com", "Mastercard" to "mastercard.com", "American Express" to "americanexpress.com", "JPMorgan" to "jpmorganchase.com", "Goldman Sachs" to "goldmansachs.com",
        "Berkshire Hathaway" to "berkshirehathaway.com", "BlackRock" to "blackrock.com", "FedEx" to "fedex.com", "UPS" to "ups.com", "Delta" to "delta.com", "Shell" to "shell.com",
        "ExxonMobil" to "exxonmobil.com", "Pfizer" to "pfizer.com", "Moderna" to "modernatx.com", "CNN" to "cnn.com", "BBC" to "bbc.com", "ESPN" to "espn.com", "NFL" to "nfl.com", "NBA" to "nba.com",
        // 3.27: AI and tech tools (every tool named gets its logo)
        "Perplexity Comet" to "perplexity.ai", "Cursor" to "cursor.com", "Lovable" to "lovable.dev", "Replit" to "replit.com", "Vercel" to "vercel.com",
        "Notion" to "notion.so", "Runway" to "runwayml.com", "Sora" to "openai.com", "Suno" to "suno.com", "ElevenLabs" to "elevenlabs.io", "Pika" to "pika.art",
        "Kling" to "klingai.com", "Leonardo AI" to "leonardo.ai", "Stability AI" to "stability.ai", "Stable Diffusion" to "stability.ai", "Character.AI" to "character.ai",
        "Poe" to "poe.com", "Jasper" to "jasper.ai", "Grammarly" to "grammarly.com", "Zapier" to "zapier.com", "Airtable" to "airtable.com", "Trello" to "trello.com",
        "Asana" to "asana.com", "Jira" to "atlassian.com", "Atlassian" to "atlassian.com", "Docker" to "docker.com", "Kubernetes" to "kubernetes.io", "AWS" to "aws.amazon.com",
        "Amazon Web Services" to "aws.amazon.com", "Azure" to "azure.microsoft.com", "Google Cloud" to "cloud.google.com", "Cloudflare" to "cloudflare.com",
        "Supabase" to "supabase.com", "Firebase" to "firebase.google.com", "MongoDB" to "mongodb.com", "Snowflake" to "snowflake.com", "Databricks" to "databricks.com",
        "Palantir" to "palantir.com", "Scale AI" to "scale.com", "Cohere" to "cohere.com", "Meta AI" to "meta.ai", "Llama" to "llama.com", "Bing" to "bing.com",
        "Microsoft Edge" to "microsoft.com", "Google Chrome" to "google.com", "Chrome" to "google.com", "Safari" to "apple.com", "Opera" to "opera.com", "Brave" to "brave.com",
        "DuckDuckGo" to "duckduckgo.com", "Pixel" to "store.google.com", "Galaxy" to "samsung.com", "Arm" to "arm.com", "TSMC" to "tsmc.com", "ASML" to "asml.com",
        "Broadcom" to "broadcom.com", "Cisco" to "cisco.com", "Dell" to "dell.com", "HP" to "hp.com", "Lenovo" to "lenovo.com", "Huawei Cloud" to "huaweicloud.com",
        "Alibaba Cloud" to "alibabacloud.com", "Qwen" to "qwen.ai", "Kimi" to "moonshot.ai", "Moonshot AI" to "moonshot.ai", "Zhipu" to "zhipuai.cn", "Baidu" to "baidu.com",
        "Tencent" to "tencent.com", "ByteDance" to "bytedance.com", "CapCut" to "capcut.com", "Figma AI" to "figma.com", "Midjourney" to "midjourney.com",
        "Hugging Face" to "huggingface.co", "LangChain" to "langchain.com", "Ollama" to "ollama.com", "Groq" to "groq.com", "Cerebras" to "cerebras.ai",
        "FIFA" to "fifa.com", "Olympics" to "olympics.com", "WHO" to "who.int", "UNICEF" to "unicef.org", "Harvard" to "harvard.edu", "MIT" to "mit.edu", "Stanford" to "stanford.edu",
    )

    /** Names that are also everyday words or people: only mid-sentence, with extra checks. */
    private val AMBIGUOUS = setOf(
        "Apple", "Amazon", "Meta", "Target", "Shell", "Subway", "Visa", "Oracle", "Delta", "Ford", "Puma", "Gemini", "Claude", "Copilot", "Threads",
        "Windows", "Zoom", "Slack", "Discord", "Telegram", "Uber", "Tesla", "Grok", "Android", "Disney", "WHO", "Olympics", "Linux", "Mistral", "Intel",
    )

    /** Tech names that are also everyday words: in a tech/AI video they are the tools, so they get their logo. */
    private val TECH_AMBIGUOUS = setOf("Gemini", "Claude", "Copilot", "Grok", "Mistral", "Threads", "Zoom", "Slack", "Discord", "Telegram",
        "Windows", "Android", "Linux", "Intel", "Cursor", "Notion", "Runway", "Sora", "Pika", "Poe", "Jasper", "Llama", "Chrome", "Safari", "Opera",
        "Brave", "Pixel", "Galaxy", "Arm", "Kimi", "Qwen", "Groq", "Docker", "Snowflake", "Asana")
    private val TECH = Regex("(?i)(?<![\\p{L}])(ai|a\\.i\\.|tech|technology|software|app|apps|chatbot|model|models|startup|coding|code|digital|internet|computer|robot|chip|cloud|tool|tools|agent|agents)(?![\\p{L}])")

    /**
     * Marks every brand each scene names (3.27: every tool and company gets its logo, none skipped): the first one
     * becomes the scene's brand, the others go into its extra brands. Returns how many it added.
     */
    fun mark(scenes: List<Scene>, context: String = ""): Int {
        var n = 0
        val tech = TECH.containsMatchIn(context + " " + scenes.joinToString(" ") { it.say })
        for (s in scenes) {
            if (s.type == "logo") continue
            val found = (findAll(s.text, tech) + findAll(s.say, tech)).distinctBy { it.first }
                // Names that are also everyday words (Apple, Amazon, Meta...) only when the video is about that brand,
                // or (AI tools like Gemini, Claude) when the video is about tech.
                .filter { (name, _) -> name !in AMBIGUOUS || context.contains(name, ignoreCase = true) || (tech && name in TECH_AMBIGUOUS) }
            for ((name, domain) in found) {
                val known = s.brand.equals(name, true) || s.brands.any { it.substringBefore('|').equals(name, true) }
                if (known) continue
                if (s.brand.isBlank()) { s.brand = name; s.domain = domain } else if (s.brands.size < 4) s.brands = s.brands + "$name|$domain"
                n++
            }
        }
        return n
    }

    /** Every brand named in [text], in order (sentence-start everyday words allowed in tech videos for AI tools). */
    fun findAll(text: String, tech: Boolean = false): List<Pair<String, String>> {
        if (text.isBlank()) return emptyList()
        val starts = sentenceStarts(text)
        val out = ArrayList<Pair<Int, Pair<String, String>>>()
        val taken = ArrayList<IntRange>()
        for ((name, domain) in BRANDS.entries.sortedByDescending { it.key.length }) {
            val re = Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(name) + "(?![\\p{L}\\p{N}])")
            for (m in re.findAll(text)) {
                if (taken.any { it.first <= m.range.last && m.range.first <= it.last }) continue // part of a longer name
                if (name in AMBIGUOUS && !(tech && name in TECH_AMBIGUOUS) && !ambiguousOk(text, m.range.first, name, starts)) continue
                taken += m.range; out += m.range.first to (name to domain)
                break
            }
        }
        return out.sortedBy { it.first }.map { it.second }.distinctBy { it.second + "|" + it.first }
    }

    private fun sentenceStarts(text: String) = HashSet<Int>().apply { add(0); Regex("[.!?:]\\s+").findAll(text).forEach { add(it.range.last + 1) } }

    /** An everyday-word brand counts only mid-sentence and not in its everyday sense (Nikola Tesla, apple pie...). */
    private fun ambiguousOk(text: String, at: Int, name: String, sentenceStarts: Set<Int>): Boolean {
        if (at in sentenceStarts || text.substring(0, at).isBlank()) return false
        val before = text.substring(0, at).trimEnd()
        if (name == "Tesla" && before.endsWith("Nikola")) return false
        if (name == "Ford" && Regex("(Henry|Harrison|Gerald)$").containsMatchIn(before)) return false
        if (name == "Amazon" && Regex("(?i)\\b(the)$").containsMatchIn(before) && Regex("^Amazon\\s+(river|rainforest|basin|jungle)", RegexOption.IGNORE_CASE).containsMatchIn(text.substring(at))) return false
        if (name == "Apple" && Regex("^Apple\\s+(pie|tree|juice|seed)", RegexOption.IGNORE_CASE).containsMatchIn(text.substring(at))) return false
        if (name == "WHO" && text == text.uppercase()) return false
        return true
    }

    /** The first brand named in [text], with its domain. */
    fun find(text: String): Pair<String, String>? {
        if (text.isBlank()) return null
        val sentenceStarts = HashSet<Int>().apply {
            add(0)
            Regex("[.!?:]\\s+").findAll(text).forEach { add(it.range.last + 1) }
        }
        var best: Triple<Int, String, String>? = null
        for ((name, domain) in BRANDS.entries.sortedByDescending { it.key.length }) {
            val re = Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(name) + "(?![\\p{L}\\p{N}])")
            for (m in re.findAll(text)) {
                val at = m.range.first
                if (name in AMBIGUOUS && !ambiguousOk(text, at, name, sentenceStarts)) continue
                if (best == null || at < best.first) best = Triple(at, name, domain)
                break
            }
        }
        return best?.let { it.second to it.third }
    }
}
