package com.nmsd.clipforge.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nmsd.clipforge.data.CaptionLine
import com.nmsd.clipforge.data.EmojiMoment
import com.nmsd.clipforge.data.ProjectSettings
import com.nmsd.clipforge.data.Word
import com.nmsd.clipforge.media.CaptionStyle
import com.nmsd.clipforge.media.GraphicsSpec
import com.nmsd.clipforge.media.MotionGraphicsPainter
import com.nmsd.clipforge.ui.theme.BrandGradient
import com.nmsd.clipforge.ui.theme.Muted
import com.nmsd.clipforge.ui.theme.Surface2

@Composable
fun SectionCard(title: String? = null, icon: ImageVector? = null, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp)) {
            if (title != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (icon != null) { Icon(icon, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
                    Text(title, style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(12.dp))
            }
            content()
        }
    }
}

@Composable
fun GradientButton(text: String, icon: ImageVector? = null, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (enabled) BrandGradient else Brush.linearGradient(listOf(Surface2, Surface2)))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { Icon(icon, null, tint = Color.White); Spacer(Modifier.width(8.dp)) }
            Text(text, color = if (enabled) Color.White else Muted, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }
    }
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.18f)).padding(horizontal = 10.dp, vertical = 4.dp)) {
        Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun ScoreBadge(score: Int, modifier: Modifier = Modifier) {
    val c = when { score >= 85 -> Color(0xFF22C55E); score >= 70 -> Color(0xFFF59E0B); else -> Color(0xFF9CA3AF) }
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.65f)).padding(horizontal = 8.dp, vertical = 4.dp)) {
        Text("🔥 $score", color = c, fontWeight = FontWeight.Black, fontSize = 13.sp)
    }
}

@Composable
fun SelectableChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .then(if (selected) Modifier.background(BrandGradient) else Modifier.background(Surface2))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, textAlign = TextAlign.Center) }
}

@Composable
fun Hint(text: String) = Text(text, color = Muted, fontSize = 12.sp, lineHeight = 16.sp)

@Composable
fun RowScope.Weighted(content: @Composable () -> Unit) = Box(Modifier.weight(1f)) { content() }

private fun sampleWords(lang: String): List<String> = when (lang) {
    "hi" -> listOf("यह", "सब", "कुछ", "बदल", "देगा")
    "ar" -> listOf("هذا", "سيغير", "كل", "شيء", "حرفيًا")
    "ur" -> listOf("یہ", "سب", "کچھ", "بدل", "دے گا")
    "es" -> listOf("ESTO", "LO", "CAMBIA", "TODO", "HOY")
    "bn" -> listOf("এটা", "সব", "কিছু", "বদলে", "দেবে")
    "zh" -> listOf("这", "会", "改变", "一切", "真的")
    "ja" -> listOf("これで", "全部", "変わる", "本当に", "すごい")
    "fr" -> listOf("ÇA", "CHANGE", "TOUT", "VRAIMENT", "AUJOURD'HUI")
    else -> listOf("This", "changes", "EVERYTHING", "you", "know")
}

/** Live animated preview of a caption style + motion graphics, drawn by the exact same painter the exporter uses. */
@Composable
fun StylePreview(style: CaptionStyle, settings: ProjectSettings, lang: String, width: Dp, modifier: Modifier = Modifier) {
    val words = sampleWords(lang)
    val spec = remember(style, settings, lang) {
        val ws = words.mapIndexed { i, w -> Word(w, 0.2 + i * 0.42, 0.2 + (i + 1) * 0.42, emphasis = i == 2) }
        val lines = com.nmsd.clipforge.ai.CaptionService.buildLines(ws, style.maxWords, lang)
        GraphicsSpec(lines, listOf(EmojiMoment(1.0, "🔥")), if (lang == "hi") "सबसे बड़ा राज़" else if (lang == "ar") "السر الأكبر" else "The real secret",
            8.0, settings.copy(endCta = false), style, lang)
    }
    val painter = remember(spec) { MotionGraphicsPainter(spec) }
    val anim = rememberInfiniteTransition(label = "preview")
    val t by anim.animateFloat(0f, 2.6f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "t")
    Box(
        modifier
            .width(width)
            .aspectRatio(9f / 16f)
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF334155), Color(0xFF0F172A))))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
    ) {
        Canvas(Modifier.fillMaxSize()) {
            // Silhouette "speaker" so the preview reads like a real Short.
            drawCircle(Color(0xFF475569), radius = size.width * 0.18f, center = androidx.compose.ui.geometry.Offset(size.width / 2, size.height * 0.42f))
            drawRoundRect(Color(0xFF475569), topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.2f, size.height * 0.56f),
                size = androidx.compose.ui.geometry.Size(size.width * 0.6f, size.height * 0.5f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.width * 0.2f))
            drawIntoCanvas { c ->
                val nc = c.nativeCanvas
                val scale = size.width / 1080f
                nc.save(); nc.scale(scale, scale)
                painter.draw(nc, 1080, 1920, t.toDouble() + 0.15)
                nc.restore()
            }
        }
    }
}

fun fmtDuration(sec: Double): String {
    val s = sec.toInt()
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}

@Suppress("unused") val Spacing = Arrangement.spacedBy(12.dp)
