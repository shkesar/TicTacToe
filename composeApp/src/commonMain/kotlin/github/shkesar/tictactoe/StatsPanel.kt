package github.shkesar.tictactoe

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** All-time stats over a dimmed backdrop. Tapping the backdrop closes it. */
@Composable
fun StatsPanel(stats: Stats, initialVariant: Variant, onReset: () -> Unit, onClose: () -> Unit) {
    var variant by remember { mutableStateOf(initialVariant) }
    var confirmReset by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(24.dp)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(20.dp)
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(Neon.Card)
                .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
                // Swallow taps so they don't reach the backdrop.
                .clickable(remember { MutableInteractionSource() }, indication = null) {}
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                "STATS",
                style = TextStyle(brush = Neon.title, fontSize = 24.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp),
            )
            SegmentedControl(
                options = Variant.entries.map { it.label },
                selected = variant.ordinal,
                onSelect = { variant = Variant.entries[it] },
                compact = true,
            )

            SectionLabel("vs AI")
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TableRow(header = true, "", "W", "L", "D", "Win%", "Streak", "Best")
                for (d in Difficulty.entries) {
                    val r = stats.vsAi(variant, d)
                    TableRow(
                        header = false,
                        d.label, "${r.wins}", "${r.losses}", "${r.draws}",
                        r.winPercent?.let { "$it%" } ?: "–", "${r.streak}", "${r.bestStreak}",
                    )
                }
            }

            SectionLabel("2 Players")
            val two = stats.twoPlayer(variant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MiniStat("X wins", two.wins, Neon.Cyan, Modifier.weight(1f))
                MiniStat("Draws", two.draws, Neon.Text, Modifier.weight(1f))
                MiniStat("O wins", two.losses, Neon.Magenta, Modifier.weight(1f))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton(
                    if (confirmReset) "Tap to confirm" else "Reset stats",
                    onClick = {
                        if (confirmReset) {
                            onReset()
                            confirmReset = false
                        } else {
                            confirmReset = true
                        }
                    },
                )
                PillButton("Close", onClick = onClose, primary = true)
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        color = Neon.Muted,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.5.sp,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun TableRow(header: Boolean, label: String, vararg values: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Cell(label, header, Modifier.weight(1.6f), TextAlign.Start, if (header) Neon.Muted else Neon.Text)
        values.forEachIndexed { i, v ->
            val color = when {
                header -> Neon.Muted
                i == 0 -> Neon.Cyan     // wins
                i == 1 -> Neon.Magenta  // losses
                else -> Neon.Text
            }
            Cell(v, header, Modifier.weight(1f), TextAlign.Center, color)
        }
    }
}

@Composable
private fun RowScope.Cell(text: String, header: Boolean, modifier: Modifier, align: TextAlign, color: Color) {
    Text(
        text,
        modifier = modifier,
        color = color,
        textAlign = align,
        fontSize = if (header) 11.sp else 15.sp,
        fontWeight = if (header) FontWeight.Bold else FontWeight.Black,
        maxLines = 1,
    )
}

@Composable
private fun MiniStat(label: String, value: Int, accent: Color, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier.clip(shape).background(Color.White.copy(alpha = 0.04f)).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, color = Neon.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text("$value", color = accent, fontSize = 22.sp, fontWeight = FontWeight.Black)
    }
}
