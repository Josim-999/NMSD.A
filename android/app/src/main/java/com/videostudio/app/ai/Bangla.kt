package com.videostudio.app.ai

import com.videostudio.app.data.Project
import com.videostudio.app.data.Scene
import java.text.Normalizer
import java.util.Locale

/**
 * 3.58, owner: "update this one with Bengali language... only the language should be changed" (speaking, captions and
 * everything on screen). Everything that is special about Bangla lives here: the note for the script writer, the script
 * check, digits, fixed on-screen words, and the English hints that keep pictures, logos and 3D working when the spoken
 * lines are in Bengali script. Nothing here runs for a video in another language.
 */
object Bangla {
    const val NAME = "Bangla"
    const val CODE = "bn"

    fun has(s: String): Boolean = s.any { it in '\u0980'..'\u09FF' }
    fun isOn(p: Project): Boolean = p.language == NAME

    /** A line counts as Bangla when most of its letters are ("ChatGPT এখন ছবি আঁকে" is, "ChatGPT draws (ছবি)" is not). */
    fun line(s: String): Boolean {
        val bn = s.count { it in '\u0980'..'\u09FF' }
        return bn > 0 && bn >= s.count { it in 'a'..'z' || it in 'A'..'Z' }
    }

    /** Same letters, same bytes: "য়" and "ড়" can be written two ways, and the voice may answer with the other one. */
    fun nfc(s: String): String = if (has(s)) Normalizer.normalize(s, Normalizer.Form.NFC) else s

    /** Bangla digits to 0-9, for every place that reads a number. */
    fun ascii(s: String): String = if (s.none { it in '০'..'৯' }) s else String(CharArray(s.length) { if (s[it] in '০'..'৯') '0' + (s[it] - '০') else s[it] })

    /**
     * 0-9 to ০-৯ for the screen, with Bangladeshi grouping (1,200,000 is ১২,০০,০০০). A number that belongs to a Latin
     * name stays ("GPT-4", "iPhone 16", "5G", "3D").
     */
    fun digits(s: String): String {
        if (s.none { it in '0'..'9' }) return s
        return NUMBER.replace(s) { m ->
            val before = s.substring(0, m.range.first).trimEnd(' ', '-')
            val after = s.getOrNull(m.range.last + 1)
            if (before.lastOrNull().latin() || after.latin()) m.value
            else group(m.value).map { if (it in '0'..'9') '০' + (it - '0') else it }.joinToString("")
        }
    }
    private val NUMBER = Regex("[0-9]+(?:[,.][0-9]+)*")
    private fun Char?.latin() = this != null && (this in 'a'..'z' || this in 'A'..'Z')
    private fun group(n: String): String {
        if (!Regex("[0-9]{1,3}(?:,[0-9]{3})+(?:\\.[0-9]+)?").matches(n)) return n
        val whole = n.substringBefore('.').replace(",", "")
        val head = whole.dropLast(3)
        val pairs = head.reversed().chunked(2).joinToString(",").reversed()
        return pairs + "," + whole.takeLast(3) + if ('.' in n) "." + n.substringAfter('.') else ""
    }

    /** Cuts at a word, never inside a letter with its vowel sign. */
    fun cut(s: String, max: Int): String {
        if (s.length <= max) return s
        val at = s.take(max + 1).lastIndexOf(' ')
        return if (at >= max / 3) s.take(at).trimEnd() else s
    }

    /** Everyday words that say nothing about a topic. */
    private val COMMON = setOf("কেন", "কীভাবে", "কিভাবে", "আসল", "আসলে", "সত্যি", "সত্য", "রহস্য", "গোপন", "মানুষ", "মানুষের", "আপনার", "আপনি", "সবচেয়ে", "জানেন", "জানুন", "কিছু", "একটা", "একটি", "এখন",
        "এটাই", "যেভাবে", "ঘটনা", "করে", "করবেন", "করতে", "হয়", "হলে", "যায়", "থেকে", "নিয়ে", "জন্য", "দিয়ে", "এবং", "কিন্তু", "এই", "সেই", "যখন", "আমাদের", "তাদের", "কোন", "কোনো", "হবে", "আছে", "নেই", "কাজ", "সম্পর্কে", "বিষয়ে", "তৈরি", "উপায়").map(::nfc).toSet()

    /** The words that carry a Bangla topic, without the endings that stick to them ("চাঁদের" -> "চাঁদ"). */
    fun topicWords(text: String): List<String> = Regex("[\\p{L}\\p{M}\\u200C\\u200D]+").findAll(nfc(text)).map { it.value }
        .filter { has(it) && it.length >= 3 && it !in COMMON }.map(::stem).distinct().toList()
    fun stem(w: String): String {
        val cut = w.replace(STEM_END, "")
        return if (cut.length >= 3) cut else w
    }
    private val STEM_END by lazy { Regex(nfc("(?:গুলোর|গুলো|টার|টির|টা|টি|ের|এর|র|ে|কে)$")) }

    // ---------------- For the writer ----------------

    /** What stands behind "Language:" in the prompt. The rest of the locked prompt is word for word the same. */
    const val PROMPT = "Bangla (Bengali script, Bangladesh). Every \"say\", on-screen text, item, label, verdict, comment question, title, " +
        "teaser and description is in Bangla; \"emphasis\" and \"highlight\" are copied exactly from the Bangla line; \"query\", \"wiki\", \"place\", " +
        "\"brand\", \"domain\", \"type\" and \"mood\" stay in English. Do not translate: think and write like a popular Dhaka creator talking to a " +
        "friend, in everyday চলিত Bangla. Call the viewer আপনি. Short lines, natural word order, everyday English words written in Bangla letters where people " +
        "really say them (মোবাইল, ব্যাটারি, ফেসবুক), never bookish words (উল্লেখ্য, প্রকৃতপক্ষে, গুরুত্বপূর্ণ ভূমিকা). End each sentence with । or ?. Large numbers " +
        "in হাজার, লাখ, কোটি, converted exactly (1 million = ১০ লাখ, 1 billion = ১০০ কোটি)"

    fun promptLanguage(p: Project): String = if (isOn(p)) PROMPT else p.language

    /** For the editors that get a finished draft: the same rule in one line. Empty for a draft in another language. */
    fun editNote(draft: String): String = if (!has(draft)) "" else "The script is in Bangla (Bangladesh) and must stay in natural spoken Bangla; " +
        "only query, wiki, place, brand, domain, type and mood are in English.\n"

    // ---------------- Tidying what came back ----------------

    /** One spelling of every letter, and plain 0-9 in the fields the charts and counters read. Returns true when something changed. */
    fun prepare(p: Project): Boolean {
        if (!isOn(p)) return false
        var changed = false
        fun fix(s: String, num: Boolean) = (if (num) ascii(nfc(s)) else nfc(s)).also { if (it != s) changed = true }
        for (s in p.scenes) {
            s.say = fix(s.say, false); s.emphasis = fix(s.emphasis, false); s.highlight = fix(s.highlight, true)
            s.text = fix(s.text, true); s.value = fix(s.value, true); s.label = fix(s.label, true)
            s.left = fix(s.left, true); s.leftText = fix(s.leftText, true); s.right = fix(s.right, true); s.rightText = fix(s.rightText, true)
            s.items = s.items.map { fix(it, true) }
        }
        return changed
    }

    /** Spoken lines that are not in Bangla although the video is. */
    fun foreignLines(p: Project): List<Int> = if (!isOn(p)) emptyList() else p.scenes.indices.filter { i -> p.scenes[i].say.any(Char::isLetter) && !line(p.scenes[i].say) }

    // ---------------- The script check (the same playbook as ScriptCheck, in Bangla) ----------------

    private val OPENERS = listOf("আপনি কি জানেন", "আপনি জানেন কি", "তুমি কি জানো", "আজকের ভিডিও", "এই ভিডিও", "আজ আমরা", "আজকে আমরা", "হ্যালো বন্ধুরা", "হাই বন্ধুরা", "চলুন জেনে", "স্বাগত")
    private val BOOKISH = listOf("উল্লেখ্য", "পরিশেষে", "প্রকৃতপক্ষে", "বলা বাহুল্য", "আধুনিক যুগে", "গুরুত্বপূর্ণ ভূমিকা", "বৈপ্লবিক", "অত্যাধুনিক", "যুগান্তকারী",
        "করিতে", "হইতে", "হইয়া", "তাহার", "যাহা", "ইহার", "অতএব", "সুতরাং").map(::nfc)
    private val SIGN_OFFS = listOf("সাবস্ক্রাইব", "ফলো করুন", "ফলো দিন", "লাইক দিন", "লাইক করুন", "শেয়ার করুন", "কমেন্টে জানান", "কমেন্ট করুন", "দেখার জন্য ধন্যবাদ", "ধন্যবাদ সবাইকে", "আল্লাহ হাফেজ", "আজ এ পর্যন্ত").map(::nfc)
    private val REHOOK = Regex("কিন্তু|অথচ|আসল|মজার|চমক|দাঁড়ান|থামুন|অপেক্ষা করুন|কেউ বলে না|বেশিরভাগ মানুষ|টুইস্ট|এখানেই শেষ না|তবে".let(::nfc))
    private val VIEWER = Regex("আপনি|আপনার|আপনাকে|আপনারা|তুমি|তোমার|তোমাকে|নিজের")
    private val STRONG = Regex("[0-9০-৯]|এক|দুই|তিন|চার|পাঁচ|দশ|শত|হাজার|লাখ|কোটি|কখনো|কেউ|ভুল|বন্ধ|গোপন|ফ্রি|শতাংশ|কেন|[A-Za-z]{3,}")

    private fun split(s: String) = s.split(Regex("\\s+")).filter { it.isNotBlank() }

    fun check(scenes: List<Scene>, lengthSec: Int, research: String, sources: List<String>): ScriptCheck.Result {
        if (scenes.isEmpty()) return ScriptCheck.Result(0, listOf("The script is empty."))
        val issues = ArrayList<String>(); var score = 100
        fun fail(points: Int, why: String) { score -= points; issues += why }
        val all = nfc(scenes.joinToString(" ") { it.say })
        val hook = nfc(scenes.first().say.trim())

        val foreign = scenes.count { !line(it.say) }
        if (foreign > 0) fail(if (foreign > scenes.size / 3) 60 else 12 * foreign, "$foreign spoken line(s) are not in Bangla. Write every \"say\" and all on-screen text in natural spoken Bangla (Bengali script).")
        val cards = scenes.map { it.text }.filter { t -> t.any(Char::isLetter) }
        val latinCards = cards.count { !has(it) && split(it).size > 2 }
        if (latinCards > 0) fail(minOf(15, 5 * latinCards), "$latinCards on-screen text(s) are not in Bangla.")

        val hw = split(hook).size
        if (hw > 13) fail(15, "The hook has $hw words; make it 5-10 punchy Bangla words.")
        if (hw < 3) fail(10, "The hook is too short to say anything; 5-10 words.")
        OPENERS.firstOrNull { hook.startsWith(nfc(it)) }?.let { fail(15, "The hook starts with \"$it\": open with the claim or question itself.") }
        if (!STRONG.containsMatchIn(hook)) fail(8, "The hook is vague: add a number, a name or a strong word.")

        BOOKISH.filter { all.contains(it) }.takeIf { it.isNotEmpty() }?.let { fail(minOf(20, 5 * it.size), "Remove bookish or translated words: ${it.joinToString()}. Say it the way people in Dhaka talk.") }
        val sentences = all.split(Regex("(?<=[.!?।])\\s+")).filter { it.isNotBlank() }
        val avg = if (sentences.isEmpty()) 0.0 else sentences.sumOf { split(it).size }.toDouble() / sentences.size
        if (avg > 13) fail(10, String.format(Locale.US, "Sentences average %.0f words; keep them at 4-10.", avg))
        val specifics = Regex("[0-9০-৯][0-9০-৯,.%]*").findAll(all).count() + Regex("শতাংশ|হাজার|লাখ|কোটি|শত|মিলিয়ন|বিলিয়ন".let(::nfc)).findAll(all).count() +
            scenes.count { it.brand.isNotBlank() || it.wiki.isNotBlank() }
        if (specifics < 3) fail(12, "Only $specifics specific numbers or names; use at least 3 (numbers, named tools, real examples).")

        val range = Prompts.wordRange(lengthSec, NAME)
        val total = split(all).size
        if (total < range.first) fail(if (total < range.first * 0.85) 25 else 15, "Only $total words: the video would be under ${Prompts.MIN_SEC} s. Write ${range.first}-${range.last} words by adding 2-4 concrete scenes.")
        if (total > range.last + 8) fail(10, "$total words is over ${Prompts.MAX_SEC} s; cut to ${range.first}-${range.last} words.")
        val middle = scenes.drop(2).dropLast(2)
        if (middle.size >= 4 && middle.none { REHOOK.containsMatchIn(nfc(it.say)) }) fail(8, "No re-hook in the middle: add a line like \"কিন্তু আসল চমকটা এখানেই।\"")
        val ending = nfc(scenes.takeLast(2).joinToString(" ") { it.say })
        SIGN_OFFS.firstOrNull { ending.contains(it) }?.let { fail(10, "Remove the sign-off \"$it\": end with a complete sentence that leads back into the hook.") }

        val nums = ScriptCheck.numbers(scenes)
        if (nums.isNotEmpty() && research.isBlank() && sources.isEmpty()) fail(10, "Numbers without any source (${nums.take(4).joinToString()}): give a source for each or say it without the number.")
        else unsourced(scenes, research + " " + sources.joinToString(" ")).takeIf { it.isNotEmpty() }
            ?.let { fail(minOf(18, 6 * it.size), "These numbers are not in the research or sources: ${it.take(4).joinToString()}. Use only sourced numbers (1 million = 10 লাখ, 1 billion = 100 কোটি).") }
        if (VIEWER.findAll(all).count() < 2) fail(6, "Talk to the viewer: use আপনি and আপনার.")
        val openers = scenes.map { split(it.say).firstOrNull() ?: "" }
        if (openers.zipWithNext().count { (a, b) -> a.isNotBlank() && a == b } >= 2) fail(4, "Several lines in a row start with the same word.")
        return ScriptCheck.Result(score.coerceIn(0, 100), issues)
    }

    // ---------------- Numbers: "৭০ লাখ" is the source's "7 million" ----------------

    private val SCALE = linkedMapOf("হাজার" to 1e3, "লাখ" to 1e5, "লক্ষ" to 1e5, "কোটি" to 1e7, "মিলিয়ন" to 1e6, "বিলিয়ন" to 1e9, "ট্রিলিয়ন" to 1e12,
        "thousand" to 1e3, "lakh" to 1e5, "crore" to 1e7, "million" to 1e6, "billion" to 1e9, "trillion" to 1e12, "bn" to 1e9, "k" to 1e3, "m" to 1e6, "b" to 1e9)
        .mapKeys { nfc(it.key) }
    private val AMOUNT = Regex("([0-9]+(?:[,.][0-9]+)*)\\s*(%|শতাংশ|" + SCALE.keys.sortedByDescending { it.length }.joinToString("|") { if (has(it)) it else "$it(?![a-z])" } + ")?")

    private data class Amount(val raw: String, val unit: String, val value: Double)
    private fun amounts(s: String): List<Amount> = AMOUNT.findAll(ascii(nfc(s)).lowercase(Locale.ROOT)).mapNotNull { m ->
        val raw = m.groupValues[1].replace(",", "")
        val unit = m.groupValues[2]
        raw.toDoubleOrNull()?.let { Amount(raw, unit, it * (SCALE[unit] ?: 1.0)) }
    }.toList()

    /** The value of a chart item: "70 লাখ" -> 7000000, "45%" -> 45. */
    fun amount(s: String): Double? = amounts(s).firstOrNull()?.let { a -> if (Regex("-\\s*[0-9]").containsMatchIn(ascii(s).take(4))) -a.value else a.value }

    /** Numbers in the script that the research does not hold, also after changing million to lakh (a slip of ten is caught). */
    fun unsourced(scenes: List<Scene>, evidence: String): List<String> {
        val plain = ascii(evidence).replace(",", "")
        val known by lazy { amounts(evidence).map { it.value } }
        return scenes.flatMap { listOf(it.say, it.value, it.label, it.text) + it.items }.flatMap { amounts(it) }
            .filter { a -> a.unit.isNotEmpty() || a.raw.count(Char::isDigit) >= 2 }
            .filter { a -> if (a.unit in SCALE) known.none { k -> kotlin.math.abs(k - a.value) <= a.value * 0.02 } else !plain.contains(a.raw) }
            .map { (it.raw + " " + it.unit).trim() }.distinct()
    }

    // ---------------- Fixed lines of a post ----------------

    const val NOT_MEDICAL = "শুধু তথ্যের জন্য, চিকিৎসার পরামর্শ নয়।"
    const val NOT_FINANCIAL = "শুধু তথ্যের জন্য, আর্থিক পরামর্শ নয়।"
    const val PAID = "এই ভিডিওতে পেইড প্রমোশন আছে।"
    fun credits(line: String) = line.replaceFirst("Pictures: ", "ছবি: ").replace("; and more", "; এবং আরও")
    /** The app's own AI note in Bangla; a text the owner wrote stays as written. */
    fun aiLabel(text: String) = if (text.trim() == "Made with AI tools (script and voice). Facts are sourced below.") "এআই টুল দিয়ে তৈরি (স্ক্রিপ্ট ও কণ্ঠ)। তথ্যের সূত্র নিচে দেওয়া আছে।" else text.trim()

    // ---------------- Fixed words on the screen ----------------

    private val EXPLAINER_LABELS: Map<String, String> = mapOf(
        "AIR SACS (ALVEOLI)" to "বায়ুথলি", "ANODE" to "অ্যানোড", "BANK" to "ব্যাংক", "BATTERY CELL" to "ব্যাটারির সেল", "BATTERY PACK" to "ব্যাটারি প্যাক", "BLOOD IN" to "রক্ত ঢোকে", "BRAIN" to "মস্তিষ্ক",
        "CATHODE" to "ক্যাথোড", "CHIP" to "চিপ", "CLEAN BLOOD OUT" to "পরিষ্কার রক্ত", "CO2 OUT" to "কার্বন ডাই-অক্সাইড", "COLD AIR IN" to "ঠান্ডা বাতাস", "CONNECTIONS" to "সংযোগ", "COOLING" to "ঠান্ডা রাখার ব্যবস্থা",
        "CRUST" to "ভূত্বক", "DATA AS LIGHT" to "আলোয় ছোটে ডেটা", "DATA CENTER" to "ডেটা সেন্টার", "DEPOSITS" to "জমা টাকা", "EARTH" to "পৃথিবী", "ELECTRIC CAR" to "ইলেকট্রিক গাড়ি", "ELECTRIC SIGNALS" to "বৈদ্যুতিক সংকেত",
        "ELECTRICITY" to "বিদ্যুৎ", "ENERGY TO THE WHEELS" to "শক্তি যায় চাকায়", "FILTERS" to "ছাঁকনি", "FUEL" to "জ্বালানি", "GLASS FIBRES" to "কাচের তন্তু", "HEART" to "হৃৎপিণ্ড", "HOT AIR OUT" to "গরম বাতাস", "INNER CORE" to "ভেতরের কেন্দ্র",
        "INTEREST" to "সুদ", "KIDNEY" to "কিডনি", "LITHIUM IONS MOVE" to "লিথিয়াম আয়ন ছোটে", "LOANS" to "ঋণ", "LUNGS" to "ফুসফুস", "MAKES COPIES" to "কপি বানায়", "MANTLE" to "ম্যান্টল", "MOTOR" to "মোটর", "NEURAL NETWORK LAYERS" to "নিউরাল নেটওয়ার্কের স্তর",
        "NEURONS" to "নিউরন", "NEXT WORD OUT" to "পরের শব্দ", "OUTER CORE" to "বাইরের কেন্দ্র", "OXIDISER" to "অক্সিডাইজার", "OXYGEN IN" to "অক্সিজেন ঢোকে", "OXYGEN-POOR BLOOD" to "কম অক্সিজেনের রক্ত", "OXYGEN-RICH BLOOD" to "অক্সিজেন ভরা রক্ত",
        "PATTERNS LEARNED" to "শেখা প্যাটার্ন", "POWERS THE HOME" to "ঘরে বিদ্যুৎ", "PUMPS TO THE BODY" to "শরীরে পাম্প করে", "ROCKET" to "রকেট", "SERVER RACKS" to "সার্ভারের সারি", "SILICON DIE" to "সিলিকন ডাই", "SMARTPHONE" to "স্মার্টফোন",
        "SOLAR PANEL" to "সোলার প্যানেল", "SPIKE PROTEINS" to "স্পাইক প্রোটিন", "STEEL ARMOUR" to "স্টিলের আবরণ", "SUNLIGHT" to "সূর্যের আলো", "SWITCH ON / OFF" to "অন / অফ হয়", "THRUST" to "ধাক্কা", "TRANSISTORS" to "ট্রানজিস্টর",
        "UNDERSEA CABLE" to "সাগরতলের ক্যাবল", "URINE" to "প্রস্রাব", "VIRUS" to "ভাইরাস", "WORDS IN (TOKENS)" to "শব্দ ঢোকে (টোকেন)", "YOUR CELL" to "আপনার কোষ",
        "BACK" to "পেছন", "BATTERY" to "ব্যাটারি", "LOGIC BOARD" to "মাদারবোর্ড", "FRAME" to "ফ্রেম", "DISPLAY" to "ডিসপ্লে", "GLASS" to "কাচ",
    )

    /** The app's own on-screen words (3D labels, stamps, cards) in Bangla. */
    val LABELS: Map<String, String> = mapOf(
        "Myth" to "ভুল ধারণা", "Fact" to "আসল সত্য", "MYTH" to "ভুল ধারণা", "FACT" to "আসল সত্য", "Source" to "সূত্র", "SOURCE" to "সূত্র",
        "New comment" to "নতুন কমেন্ট", "now" to "এখন", "Add a comment…" to "কমেন্ট লিখুন…", "Comment A or B 👇" to "কমেন্টে লিখুন A নাকি B 👇", "You be the judge 👀" to "বিচারক এবার আপনি 👀",
        "COMMENT BELOW 👇" to "কমেন্টে জানান 👇", "SALE" to "অফার", "TOTAL" to "মোট", "YOU" to "আপনি", "STORE" to "দোকান", "RANKING" to "র‍্যাংকিং", "LEADERBOARD" to "লিডারবোর্ড", "WAITING LIST" to "অপেক্ষার তালিকা", "TRANSPLANT LIST" to "প্রতিস্থাপন তালিকা",
        "FIRED" to "ছাঁটাই", "HIRED" to "চাকরি হলো", "APPROVED" to "অনুমোদিত", "DENIED" to "না-মঞ্জুর", "REJECTED" to "বাতিল", "BANNED" to "নিষিদ্ধ", "TRANSFER" to "বদলি", "SIGNED" to "চুক্তি সই", "GUILTY" to "দোষী",
        "SOLD" to "বিক্রি শেষ", "PAID" to "পরিশোধ", "CANCELLED" to "বাতিল", "ACCEPTED" to "গৃহীত", "SUED" to "মামলা", "VERIFIED" to "যাচাই করা",
        "JAN" to "জানু", "FEB" to "ফেব্রু", "MAR" to "মার্চ", "APR" to "এপ্রিল", "MAY" to "মে", "JUN" to "জুন", "JUL" to "জুলাই", "AUG" to "আগস্ট", "SEP" to "সেপ্টে", "OCT" to "অক্টো", "NOV" to "নভে", "DEC" to "ডিসে",
        "DAYS" to "দিন", "WEEKS" to "সপ্তাহ", "MONTHS" to "মাস", "YEARS" to "বছর",
    ) + EXPLAINER_LABELS

    /** A fixed word in Bangla, or the text itself with Bangla digits. */
    fun label(s: String): String = LABELS[s] ?: Regex("TOP ([0-9]+)").matchEntire(s)?.let { "সেরা " + digits(it.groupValues[1]) } ?: digits(s)

    /** A price on a 3D tag: "$৭ কোটি", "৳১,২০০". */
    fun money(v: Double, sym: String): String {
        fun n(x: Double) = if (x == Math.floor(x)) x.toLong().toString() else String.format(Locale.US, "%.1f", x)
        return sym + when {
            v < 0 -> "-" + money(-v, "")
            v >= 1e7 -> digits(n(v / 1e7)) + " কোটি"
            v >= 1e5 -> digits(n(v / 1e5)) + " লাখ"
            else -> digits(String.format(Locale.US, if (v == Math.floor(v)) "%,.0f" else "%,.2f", v))
        }
    }

    // ---------------- English hints: pictures, logos and 3D are chosen by English words ----------------

    /** Start of a Bangla word -> the English word the 3D, burst and logo tables know. */
    private val HINTS: List<Pair<String, String>> = listOf(
        "হৃৎপিণ্ড" to "heart", "হৃদপিণ্ড" to "heart", "হৃদয়" to "heart", "হার্ট" to "heart", "রক্ত" to "blood", "মস্তিষ্ক" to "brain", "ব্রেইন" to "brain", "ব্রেন" to "brain", "স্মৃতি" to "memory", "ফুসফুস" to "lungs", "শ্বাস" to "breath", "নিশ্বাস" to "breath",
        "কিডনি" to "kidney", "ভাইরাস" to "virus", "ব্যাকটেরিয়া" to "bacteria", "ব্যাটারি" to "battery", "চার্জ" to "charging", "সোলার" to "solar", "সৌর" to "solar", "রকেট" to "rocket", "মহাকাশ" to "space", "চাঁদ" to "moon", "মঙ্গল গ্রহ" to "mars",
        "সূর্য" to "sun", "পৃথিবী" to "earth", "বিশ্ব" to "world", "দেশ" to "country", "ভূমিকম্প" to "earthquake", "আগ্নেয়গিরি" to "volcano", "লাভা" to "lava", "চিপ" to "chip", "প্রসেসর" to "processor", "ডেটা সেন্টার" to "data center", "সার্ভার" to "server",
        "রোবট" to "robot", "চ্যাটবট" to "chatbot", "কৃত্রিম বুদ্ধিমত্তা" to "ai model", "ইন্টারনেট" to "internet", "ওয়াইফাই" to "wifi", "মোবাইল" to "phone", "ফোন" to "phone", "কম্পিউটার" to "computer", "ল্যাপটপ" to "laptop", "ক্যামেরা" to "camera",
        "পাসওয়ার্ড" to "password", "হ্যাক" to "hacked", "নিরাপদ" to "secure", "নিরাপত্তা" to "security", "ব্যাংক" to "bank", "ঋণ" to "loan", "সুদ" to "interest rate", "টাকা" to "money", "ডলার" to "dollars", "দাম" to "price", "খরচ" to "cost", "আয়" to "income", "বেতন" to "salary", "লাভ" to "profit",
        "সোনা" to "gold", "হীরা" to "diamond", "ধনী" to "rich", "কোটিপতি" to "rich", "গাড়ি" to "car", "বিমান" to "airplane", "প্লেন" to "airplane", "বাড়ি" to "house", "ঘর" to "house", "দোকান" to "store", "বাজার" to "market", "কোম্পানি" to "company", "ছাড়" to "discount",
        "ছাঁটাই" to "layoffs", "চাকরি" to "job", "অফিস" to "office", "কাজ" to "work", "নিষিদ্ধ" to "banned", "অনুমোদন" to "approved", "মামলা" to "lawsuit", "চুক্তি" to "contract", "আদালত" to "court",
        "ঘণ্টা" to "hours", "মিনিট" to "minutes", "সেকেন্ড" to "seconds", "সময়" to "time", "শতাংশ" to "percent", "অর্ধেক" to "half of",
        "মানুষ" to "people", "ঘুম" to "sleep", "বই" to "book", "পড়া" to "study", "পড়াশোনা" to "study", "শিক্ষার্থী" to "students", "স্কুল" to "school", "আইডিয়া" to "idea", "আবিষ্কার" to "discovered", "গোপন" to "secret", "রহস্য" to "mystery",
        "বাড়ছে" to "grow", "বেড়ে" to "grew", "বাড়ে" to "grow", "দ্বিগুণ" to "double", "কমে" to "fell", "কমছে" to "fall", "আগুন" to "fire", "গরম" to "hot", "বিস্ফোরণ" to "explosion", "বোমা" to "bomb", "ধাক্কা" to "hit", "যুদ্ধ" to "war", "আক্রমণ" to "attack",
        "সেরা" to "best", "সবচেয়ে বড়" to "biggest", "প্রথম" to "first", "রেকর্ড" to "record", "জয়" to "win", "জিতে" to "won", "লক্ষ্য" to "goal", "ডিএনএ" to "dna", "কোষ" to "cells", "ওষুধ" to "medicine", "রোগ" to "disease", "ডাক্তার" to "doctor", "শরীর" to "body", "স্বাস্থ্য" to "health",
    ).map { nfc(it.first) to it.second }

    /** Case endings that stick to a Bangla noun ("ব্যাটারি" + "র"); "জিনিস" is never "জিন". */
    private val ENDING = nfc("(?:গুলোর|গুলো|টাকে|টার|টির|দের|ের|এর|টা|টি|তে|কে|রা|য়|র|ে|ও|ই)?")
    private val HINT_RE: List<Pair<Regex, String>> by lazy { HINTS.map { (bn, en) -> Regex("(?<![\\p{L}\\p{M}])" + Regex.escape(bn) + ENDING + "(?![\\p{L}\\p{M}])") to en } }

    /** The English words a Bangla text calls for ("ব্যাটারির চার্জ" -> battery, charging). */
    fun hints(text: String): List<String> {
        if (!has(text)) return emptyList()
        val t = nfc(text)
        return HINT_RE.filter { it.first.containsMatchIn(t) }.map { it.second }.distinct()
    }

    /** A line as the 3D engine reads it: 0-9 digits, "৭০ লাখ" as 7000000, % for শতাংশ, "12 months", and the English hints. */
    fun forMatching(text: String): String {
        if (!has(text)) return text
        var t = ascii(nfc(text)).replace(Regex("([0-9])\\s*শতাংশ"), "$1%")
        t = Regex("([0-9]+(?:[,.][0-9]+)*)\\s*(হাজার|লাখ|লক্ষ|কোটি)").replace(t) { m ->
            val v = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: return@replace m.value
            java.math.BigDecimal(v * SCALE.getValue(m.groupValues[2])).setScale(0, java.math.RoundingMode.HALF_UP).toPlainString()
        }
        t = Regex("([0-9]+)\\s*(দিন|সপ্তাহ|মাস|বছর)").replace(t) { m -> m.groupValues[1] + " " + mapOf("দিন" to "days", "সপ্তাহ" to "weeks", "মাস" to "months", "বছর" to "years").getValue(m.groupValues[2]) }
        return t + " " + hints(text).filter { it != "percent" }.joinToString(" ")
    }

    /** Company and tool names as Bangladeshis write them, with the name the logo table knows. */
    val BRANDS: Map<String, String> = mapOf(
        "ফেসবুক" to "Facebook", "ইউটিউব" to "YouTube", "গুগল" to "Google", "চ্যাটজিপিটি" to "ChatGPT", "ওপেনএআই" to "OpenAI", "জেমিনি" to "Gemini", "মাইক্রোসফট" to "Microsoft", "হোয়াটসঅ্যাপ" to "WhatsApp",
        "ইনস্টাগ্রাম" to "Instagram", "টিকটক" to "TikTok", "আইফোন" to "iPhone", "স্যামসাং" to "Samsung", "এনভিডিয়া" to "Nvidia", "টেসলা" to "Tesla", "স্পেসএক্স" to "SpaceX", "স্টারলিংক" to "Starlink", "নাসা" to "NASA",
        "নেটফ্লিক্স" to "Netflix", "অ্যান্ড্রয়েড" to "Android", "টেলিগ্রাম" to "Telegram", "লিংকডইন" to "LinkedIn", "ডিপসিক" to "DeepSeek", "ক্যানভা" to "Canva", "ফটোশপ" to "Photoshop", "জিমেইল" to "Gmail", "উবার" to "Uber", "স্পটিফাই" to "Spotify",
        "শাওমি" to "Xiaomi", "হুয়াওয়ে" to "Huawei", "সনি" to "Sony", "পারপ্লেক্সিটি" to "Perplexity", "ক্লড" to "Claude", "অ্যাপল" to "Apple", "অ্যামাজন" to "Amazon", "মেটা" to "Meta", "ইনটেল" to "Intel",
    ).mapKeys { nfc(it.key) }

    /** Names in a Bangla line, with their place. Endings stick to the name ("ফেসবুকের", "গুগলে"). */
    fun brandsIn(text: String): List<Pair<Int, String>> {
        if (!has(text)) return emptyList()
        val t = nfc(text)
        return BRANDS.entries.mapNotNull { (bn, en) -> Regex("(?<![\\p{L}\\p{M}])" + Regex.escape(bn) + ENDING + "(?![\\p{L}\\p{M}])").find(t)?.let { it.range.first to en } }.sortedBy { it.first }
    }

    /** True when a spoken Bangla word is this company's name ("ফেসবুকের" for Facebook). */
    fun names(word: String, brand: String): Boolean = brandsIn(word).any { it.second.equals(brand.trim(), true) }
}
