package com.videostudio.app.work

import com.videostudio.app.data.Project
import com.videostudio.app.data.Status

/**
 * 3.55 (owner screenshot: three videos on a red "Needs attention" with no reason): what a video that did not finish
 * shows on its card. Waiting (it goes on by itself) is told apart from really stuck, the reason is said in plain
 * Bangla, and one button does the right thing.
 */
data class CardHelp(val waiting: Boolean, val reason: String, val button: String, val fix: Fix) {
    enum class Fix {
        /** Run the parked job now instead of at its planned time. */
        NOW,
        /** The same, and ask Android to stop killing the app in the background. */
        BATTERY,
        /** Write a new script, then make the video. */
        REWRITE,
        /** Make the video from the script that is there. */
        RENDER,
        /** Nothing safe to do by itself (an upload, a missing key): open the video. */
        OPEN,
    }

    companion object {
        const val WAITING = "অপেক্ষা করছে"
        private const val FIX = "ঠিক করুন"
        private const val RUN_NOW = "এখনই চালান"
        private const val LOOK = "খুলে দেখুন"

        /** Null when there is nothing wrong. [entry] is the saved job, if one is still parked for this video. */
        fun of(p: Project, entry: PendingJobs.Entry?, now: Long = System.currentTimeMillis()): CardHelp? {
            if (p.error.isBlank()) return null
            if (entry != null) {
                val at = if (entry.notBefore > now) "${BackgroundJob.localTime(entry.notBefore)}-এ নিজেই আবার চলবে।" else "একটু পরে নিজেই আবার চলবে।"
                return when (entry.waitFor) {
                    "net" -> CardHelp(true, "ইন্টারনেট নেই। নেট এলে নিজেই আবার চলবে।", RUN_NOW, Fix.NOW)
                    "busy" -> CardHelp(true, "ফ্রি AI এখন ব্যস্ত। $at", RUN_NOW, Fix.NOW)
                    "quota" -> CardHelp(true, "ফ্রি AI-এর লিমিট শেষ। $at", RUN_NOW, Fix.NOW)
                    "voice" -> CardHelp(true, "ভয়েস পাওয়া যায়নি। $at", RUN_NOW, Fix.NOW)
                    "rest" -> CardHelp(true, "ফোন অ্যাপটা বন্ধ করে দিচ্ছে। $at", FIX, Fix.BATTERY)
                    else -> CardHelp(true, "একটা সমস্যা হয়েছে। $at", RUN_NOW, Fix.NOW)
                }
            }
            val e = p.error
            // A finished video is never made or posted again by one tap: the owner looks first.
            if (p.status == Status.RENDERED || p.status == Status.POSTED) return CardHelp(false, "ভিডিও তৈরি আছে, পরের কাজটা হয়নি।", LOOK, Fix.OPEN)
            if (e.contains("Settings", true)) return CardHelp(false, "সেটিংসে কিছু ঠিক করতে হবে।", LOOK, Fix.OPEN)
            if (e.contains("to protect your channel", true)) return CardHelp(false, "স্ক্রিপ্ট মান যাচাইয়ে পাস করেনি। নতুন করে লিখতে হবে।", FIX, Fix.REWRITE)
            val make = if (Jobs.needsAiScript(p)) Fix.REWRITE else Fix.RENDER
            return CardHelp(false, when {
                e.contains("natural voice", true) -> "ভয়েস পাওয়া যায়নি।"
                make == Fix.REWRITE -> "AI স্ক্রিপ্ট লিখতে পারেনি।"
                else -> "ভিডিও বানানো শেষ হয়নি।"
            }, FIX, make)
        }
    }
}
