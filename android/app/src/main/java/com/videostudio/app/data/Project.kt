package com.videostudio.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object Status {
    const val NEW = "new"
    const val SCRIPTED = "scripted"
    const val RENDERED = "rendered"
    const val POSTED = "posted"
}

data class Source(val claim: String, val url: String)

data class Upload(val platform: String, val url: String, val visibility: String, val at: Long)

data class Scene(
    var say: String,
    var type: String = "statement",
    var text: String = "",
    var emoji: String = "",
    var value: String = "",
    var label: String = "",
    var items: List<String> = emptyList(),
    var left: String = "",
    var leftText: String = "",
    var right: String = "",
    var rightText: String = "",
    var highlight: String = "",
    var query: String = "",
    /** Company, product or app named in this scene; its logo is shown. */
    var brand: String = "",
    /** The brand's website, e.g. "nvidia.com" (finds the logo when the name alone does not). */
    var domain: String = "",
    /** 3.27: every other company, app or AI tool the scene names, as "Name|domain", so each one shows its logo. */
    var brands: List<String> = emptyList(),
    /** English Wikipedia article title of the person, place or thing shown, for a real photo. */
    var wiki: String = "",
    /** The one spoken word that gets a zoom punch, colour and a hit sound. */
    var emphasis: String = "",
    /** Picture library hint for photo scenes: "nasa" (space, science), "museum" (art, history), or empty. */
    var library: String = "",
    /** Map scene: the country (English name) and an optional spot (latitude/longitude, 0 = none). */
    var place: String = "",
    var lat: Double = 0.0,
    var lon: Double = 0.0,
    /** Fun skit (3.31): who says this line (index into Project.cast), -1 = narrator. */
    var speaker: Int = -1,
    /** Fun skit: how the speaker acts this line: talk, shock, laugh, angry, sad, proud, point, dance, think, facepalm. */
    var pose: String = "",
    /** Fun skit: where the line happens (classroom, store, office, home, street, doctor, court, plane, park, restaurant...). */
    var setting: String = "",
    /** Fun skit: a "Moments later..." time card opens this line. */
    var cut: Boolean = false,
    /** 3.34 Fun skit: a comedy sound effect on this line (ComedyBook.SFX: rimshot, crickets, gasp, sting, aww...), or "". */
    var sfx: String = "",
) {
    fun toJson(): JSONObject = JSONObject()
        .put("say", say).put("type", type).put("text", text).put("emoji", emoji)
        .put("value", value).put("label", label).put("items", JSONArray(items))
        .put("left", left).put("leftText", leftText).put("right", right).put("rightText", rightText)
        .put("highlight", highlight).put("query", query)
        .put("brand", brand).put("domain", domain).put("brands", JSONArray(brands)).put("wiki", wiki).put("emphasis", emphasis).put("library", library)
        .put("place", place).put("lat", lat).put("lon", lon)
        .put("speaker", speaker).put("pose", pose).put("setting", setting).put("cut", cut).put("sfx", sfx)

    companion object {
        /** Reads both the stored shape and the model's {"say", "visual": {...}} shape. */
        fun fromJson(o: JSONObject): Scene {
            val v = o.optJSONObject("visual") ?: o
            return Scene(
                say = o.optString("say"),
                type = v.optString("type", "statement").ifBlank { "statement" },
                text = v.optString("text"),
                emoji = v.optString("emoji"),
                value = v.optString("value"),
                label = v.optString("label"),
                items = strings(v.optJSONArray("items")),
                left = v.optString("left"),
                leftText = v.optString("leftText"),
                right = v.optString("right"),
                rightText = v.optString("rightText"),
                highlight = v.optString("highlight"),
                query = v.optString("query"),
                brand = v.optString("brand").ifBlank { o.optString("brand") },
                domain = v.optString("domain").ifBlank { o.optString("domain") },
                brands = (v.optJSONArray("brands") ?: o.optJSONArray("brands"))?.let { arr ->
                    (0 until arr.length()).mapNotNull { i ->
                        arr.optJSONObject(i)?.let { b -> b.optString("brand").ifBlank { b.optString("name") }.trim().takeIf { it.isNotBlank() }?.let { n -> "$n|${b.optString("domain").trim()}" } }
                            ?: arr.optString(i).trim().takeIf { it.isNotBlank() }?.let { if ('|' in it) it else "$it|" }
                    }.distinct().take(4)
                } ?: emptyList(),
                wiki = v.optString("wiki").ifBlank { o.optString("wiki") },
                emphasis = o.optString("emphasis").ifBlank { v.optString("emphasis") },
                library = v.optString("library").ifBlank { o.optString("library") }.lowercase().trim()
                    .takeIf { it == "nasa" || it == "museum" } ?: "",
                place = v.optString("place").ifBlank { o.optString("place") },
                lat = v.optDouble("lat", o.optDouble("lat", 0.0)).takeIf { !it.isNaN() && it in -90.0..90.0 } ?: 0.0,
                lon = v.optDouble("lon", o.optDouble("lon", 0.0)).takeIf { !it.isNaN() && it in -180.0..180.0 } ?: 0.0,
                speaker = o.optInt("speaker", v.optInt("speaker", -1)),
                pose = o.optString("pose").ifBlank { v.optString("pose") }.lowercase().trim(),
                setting = o.optString("setting").ifBlank { v.optString("setting") }.lowercase().trim(),
                cut = o.optBoolean("cut", v.optBoolean("cut", false)),
                sfx = o.optString("sfx", v.optString("sfx")).trim().lowercase(),
            )
        }
    }
}

data class Project(
    val id: String,
    var topic: String,
    var audience: String = "",
    var lengthSec: Int = 60,
    var language: String = "English",
    var voice: String = "en-US-AndrewNeural",
    var palette: String = "electric",
    var research: Boolean = true,
    var status: String = Status.NEW,
    var title: String = "",
    var researchNotes: String = "",
    var scenes: MutableList<Scene> = ArrayList(),
    var sources: List<Source> = emptyList(),
    var ytTitle: String = "",
    var description: String = "",
    /** 3.30: the Instagram/Facebook/TikTok first line: the setup, then a tease of the twist (not the answer). */
    var teaser: String = "",
    var hashtags: List<String> = emptyList(),
    var titleOptions: List<String> = emptyList(),
    var commentQuestion: String = "",
    var uploads: MutableList<Upload> = ArrayList(),
    var error: String = "",
    var voiceUsed: String = "",
    var durationSec: Double = 0.0,
    /** The creator's own view, worked into the script (original insight, not a template). */
    var take: String = "",
    /** Mood of the music and pacing, chosen by the script writer: energetic, calm, dramatic, playful. */
    var mood: String = "",
    /** Visual style of this video (captions, transitions, background); -1 = not chosen yet. */
    var style: Int = -1,
    /** COPPA: the video is aimed at children. Must be declared truthfully on YouTube. */
    var madeForKids: Boolean = false,
    /** The video was paid for by a brand (YouTube's paid promotion declaration). */
    var paidPromotion: Boolean = false,
    /** Sensitive area flagged by the script writer: health, finance, news, elections, or empty. */
    var sensitive: String = "",
    /** When the video goes public on YouTube (epoch ms), 0 = not scheduled. */
    var scheduledAt: Long = 0,
    /** Audience time zone the schedule was chosen in, e.g. America/New_York. */
    var scheduleZone: String = "",
    /** Scheduled upload state: "", "queued" (waiting for a connection), "uploaded" (YouTube holds it). */
    var scheduleState: String = "",
    /** Who wrote the script: the AI model, or "built-in writer" when every free AI was busy. */
    var writer: String = "",
    /** The other hooks the writer offered (the best one is scene 1); tap one to use it. */
    var hookOptions: List<String> = emptyList(),
    /** Playbook score of the script, 0-100. */
    var scriptScore: Int = -1,
    /** 3.31: "fun" = a funny animated skit (Fun Video Studio style), "" = the explainer Short. */
    var format: String = "",
    /** Fun skit characters, each "Name|male/female|kid/adult|shirt colour hex". */
    var cast: List<String> = emptyList(),
    /** Fun skit: the white header banner on top of the video ("The definition of real love 😂😂"). */
    var header: String = "",
    /** 3.33: look of the skit characters: "" = cartoon (round white heads, clothes), "stick" = stickman. */
    var toon: String = "",
    val created: Long = System.currentTimeMillis(),
    var updated: Long = System.currentTimeMillis(),
) {
    fun dir(root: File) = File(root, id)
    fun video(root: File) = File(dir(root), "video.mp4")
    fun thumb(root: File) = File(dir(root), "thumb.jpg")
    fun displayTitle(): String = title.ifBlank { topic }
    /** 3.31: a funny animated skit (Fun Video Studio). */
    val isFun: Boolean get() = format == "fun"
    /** 3.33: a desi (Hindi/Hinglish) comedy skit, like the owner's reference page SHOTS pro. */
    val isDesi: Boolean get() = isFun && language.startsWith("Hindi", ignoreCase = true)

    fun toJson(): JSONObject = JSONObject()
        .put("schema", Migrations.CURRENT)
        .put("id", id).put("topic", topic).put("audience", audience).put("lengthSec", lengthSec)
        .put("language", language).put("voice", voice).put("palette", palette).put("research", research)
        .put("status", status).put("title", title).put("researchNotes", researchNotes)
        .put("scenes", JSONArray(scenes.map { it.toJson() }))
        .put("sources", JSONArray(sources.map { JSONObject().put("claim", it.claim).put("url", it.url) }))
        .put("ytTitle", ytTitle).put("description", description).put("teaser", teaser)
        .put("hashtags", JSONArray(hashtags)).put("titleOptions", JSONArray(titleOptions))
        .put("commentQuestion", commentQuestion)
        .put("uploads", JSONArray(uploads.map {
            JSONObject().put("platform", it.platform).put("url", it.url).put("visibility", it.visibility).put("at", it.at)
        }))
        .put("error", error).put("voiceUsed", voiceUsed).put("durationSec", durationSec)
        .put("take", take).put("mood", mood).put("style", style)
        .put("madeForKids", madeForKids).put("paidPromotion", paidPromotion).put("sensitive", sensitive)
        .put("scheduledAt", scheduledAt).put("scheduleZone", scheduleZone).put("scheduleState", scheduleState).put("writer", writer).put("hookOptions", JSONArray(hookOptions)).put("scriptScore", scriptScore)
        .put("format", format).put("cast", JSONArray(cast)).put("header", header).put("toon", toon)
        .put("created", created).put("updated", updated)

    companion object {
        fun fromJson(o: JSONObject) = Project(
            id = o.getString("id"),
            topic = o.optString("topic"),
            audience = o.optString("audience"),
            lengthSec = o.optInt("lengthSec", 60),
            language = o.optString("language", "English"),
            voice = o.optString("voice", "en-US-AndrewNeural"),
            palette = o.optString("palette", "electric"),
            research = o.optBoolean("research", true),
            status = o.optString("status", Status.NEW),
            title = o.optString("title"),
            researchNotes = o.optString("researchNotes"),
            scenes = objects(o.optJSONArray("scenes")).map { Scene.fromJson(it) }.toMutableList(),
            sources = objects(o.optJSONArray("sources")).map { Source(it.optString("claim"), it.optString("url")) },
            ytTitle = o.optString("ytTitle"),
            description = o.optString("description"),
            teaser = o.optString("teaser"),
            hashtags = strings(o.optJSONArray("hashtags")),
            titleOptions = strings(o.optJSONArray("titleOptions")),
            commentQuestion = o.optString("commentQuestion"),
            uploads = objects(o.optJSONArray("uploads")).map {
                Upload(it.optString("platform"), it.optString("url"), it.optString("visibility"), it.optLong("at"))
            }.toMutableList(),
            error = o.optString("error"),
            voiceUsed = o.optString("voiceUsed"),
            durationSec = o.optDouble("durationSec", 0.0),
            take = o.optString("take"),
            mood = o.optString("mood"),
            style = o.optInt("style", -1),
            madeForKids = o.optBoolean("madeForKids", false),
            paidPromotion = o.optBoolean("paidPromotion", false),
            sensitive = o.optString("sensitive"),
            scheduledAt = o.optLong("scheduledAt", 0),
            scheduleZone = o.optString("scheduleZone"),
            scheduleState = o.optString("scheduleState"),
            writer = o.optString("writer"),
            hookOptions = strings(o.optJSONArray("hookOptions")),
            scriptScore = o.optInt("scriptScore", -1),
            format = o.optString("format"),
            cast = strings(o.optJSONArray("cast")),
            header = o.optString("header"),
            toon = o.optString("toon"),
            created = o.optLong("created", System.currentTimeMillis()),
            updated = o.optLong("updated", System.currentTimeMillis()),
        )
    }
}

fun strings(a: JSONArray?): List<String> {
    if (a == null) return emptyList()
    return (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() }
}

fun objects(a: JSONArray?): List<JSONObject> {
    if (a == null) return emptyList()
    return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
}
