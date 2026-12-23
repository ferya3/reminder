package ir.daroyar.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import ir.daroyar.app.app
import ir.daroyar.app.data.MedForm
import ir.daroyar.app.data.Medicine
import ir.daroyar.app.logic.Jalali
import ir.daroyar.app.logic.WEEKDAYS_SHORT
import ir.daroyar.app.logic.fa
import ir.daroyar.app.logic.weekdayIndex

val MED_COLORS = listOf(
    Color(0xFF0F8A80), Color(0xFF3B7DD8), Color(0xFFD9534F), Color(0xFFE08A1E),
    Color(0xFF8E5BC7), Color(0xFFD1578F), Color(0xFF5B8C3A), Color(0xFF6B7785),
)

fun medColor(i: Int) = MED_COLORS[i.mod(MED_COLORS.size)]

@Composable
fun MedIcon(form: MedForm, color: Color, modifier: Modifier = Modifier) = Canvas(modifier) {
    val w = size.minDimension
    val pale = color.copy(alpha = .5f)
    when (form) {
        MedForm.TABLET, MedForm.OTHER -> {
            drawCircle(color, w * .42f)
            drawLine(Color.White, Offset(w * .3f, w * .7f), Offset(w * .7f, w * .3f), w * .06f)
        }
        MedForm.CAPSULE -> rotate(45f) {
            val r = CornerRadius(w * .2f)
            drawRoundRect(pale, Offset(w * .3f, w * .05f), Size(w * .4f, w * .9f), r)
            drawPath(Path().apply {
                moveTo(w * .3f, w * .5f); lineTo(w * .3f, w * .25f)
                quadraticTo(w * .3f, w * .05f, w * .5f, w * .05f); quadraticTo(w * .7f, w * .05f, w * .7f, w * .25f)
                lineTo(w * .7f, w * .5f); close()
            }, color)
        }
        MedForm.DROPS -> drawPath(Path().apply {
            moveTo(w * .5f, w * .05f)
            cubicTo(w * .8f, w * .4f, w * .85f, w * .55f, w * .85f, w * .62f)
            cubicTo(w * .85f, w * .82f, w * .7f, w * .95f, w * .5f, w * .95f)
            cubicTo(w * .3f, w * .95f, w * .15f, w * .82f, w * .15f, w * .62f)
            cubicTo(w * .15f, w * .55f, w * .2f, w * .4f, w * .5f, w * .05f)
        }, color)
        MedForm.INJECTION -> rotate(45f) {
            drawRect(pale, Offset(w * .47f, w * .72f), Size(w * .06f, w * .28f))
            drawRoundRect(color, Offset(w * .36f, w * .24f), Size(w * .28f, w * .5f), CornerRadius(w * .05f))
            drawRect(pale, Offset(w * .46f, w * .06f), Size(w * .08f, w * .18f))
            drawRoundRect(color, Offset(w * .34f, 0f), Size(w * .32f, w * .08f), CornerRadius(w * .03f))
        }
        MedForm.SACHET -> {
            drawRoundRect(pale, Offset(w * .2f, w * .08f), Size(w * .6f, w * .84f), CornerRadius(w * .06f))
            drawRect(color, Offset(w * .2f, w * .2f), Size(w * .6f, w * .5f))
        }
        MedForm.SYRUP, MedForm.SPRAY, MedForm.OINTMENT -> {
            drawRoundRect(pale, Offset(w * .36f, w * .04f), Size(w * .28f, w * .16f), CornerRadius(w * .04f))
            drawRoundRect(color, Offset(w * .22f, w * .24f), Size(w * .56f, w * .72f), CornerRadius(w * .1f))
            drawRect(Color.White.copy(alpha = .85f), Offset(w * .22f, w * .48f), Size(w * .56f, w * .24f))
        }
    }
}

/** The medicine's own photo, or a drawing of its form. */
@Composable
fun MedPicture(m: Medicine, size: Dp, modifier: Modifier = Modifier, zoomable: Boolean = false) {
    val color = medColor(m.color)
    var zoom by remember { mutableStateOf(false) }
    val box = modifier.size(size).clip(RoundedCornerShape(size / 4))
    if (m.photo == null) {
        Box(box.background(color.copy(alpha = .16f)), Alignment.Center) { MedIcon(m.form, color, Modifier.size(size * .55f)) }
    } else {
        val file = LocalContext.current.app.repo.photos.file(m.photo)
        AsyncImage(
            file, "عکس ${m.name}", (if (zoomable) box.clickable { zoom = true } else box).background(color.copy(alpha = .16f)),
            contentScale = ContentScale.Crop,
        )
        if (zoom) Dialog({ zoom = false }) {
            AsyncImage(
                file, "عکس ${m.name}", Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable { zoom = false },
                contentScale = ContentScale.Fit,
            )
        }
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.surfaceContainerLow, content: @Composable ColumnScope.() -> Unit) =
    Card(modifier.fillMaxWidth(), RoundedCornerShape(20.dp), CardDefaults.cardColors(color)) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp), content = content)
    }

@Composable
fun Confirm(title: String, text: String, yes: String, onDismiss: () -> Unit, onYes: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) }, text = { Text(text) },
    confirmButton = { TextButton({ onDismiss(); onYes() }) { Text(yes) } },
    dismissButton = { TextButton(onDismiss) { Text("انصراف") } },
)

/** Month grid of the Persian calendar, Saturday first. [cell] draws one day. */
@Composable
fun MonthGrid(month: Jalali, onMonth: (Jalali) -> Unit, cell: @Composable (epochDay: Long, day: Int) -> Unit) = Column {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        // In a right-to-left layout the past is on the right.
        IconButton({ onMonth(month.plusMonths(-1)) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "ماه قبل") }
        Text("${month.monthName} ${month.year.fa()}", style = MaterialTheme.typography.titleMedium)
        IconButton({ onMonth(month.plusMonths(1)) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "ماه بعد") }
    }
    Row(Modifier.fillMaxWidth()) {
        WEEKDAYS_SHORT.forEach {
            Text(it, Modifier.weight(1f), MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
        }
    }
    val first = Jalali(month.year, month.month, 1).toEpochDay()
    val lead = weekdayIndex(first)
    val length = month.monthLength()
    for (row in 0 until (lead + length + 6) / 7) Row(Modifier.fillMaxWidth()) {
        for (col in 0 until 7) {
            val day = row * 7 + col - lead + 1
            Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp), Alignment.Center) {
                if (day in 1..length) cell(first + day - 1, day)
            }
        }
    }
}

@Composable
fun DatePick(initial: Long, min: Long? = null, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    var picked by remember { mutableStateOf(initial) }
    var month by remember { mutableStateOf(Jalali.ofEpochDay(initial)) }
    val today = LocalContext.current.app.repo.today()
    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            MonthGrid(month, { month = it }) { epoch, day ->
                val enabled = min == null || epoch >= min
                val selected = epoch == picked
                Box(
                    Modifier.fillMaxSize().clip(CircleShape)
                        .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .clickable(enabled) { picked = epoch },
                    Alignment.Center,
                ) {
                    Text(
                        day.fa(),
                        color = when {
                            selected -> MaterialTheme.colorScheme.onPrimary
                            !enabled -> MaterialTheme.colorScheme.outlineVariant
                            epoch == today -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                        fontWeight = if (epoch == today) FontWeight.Bold else null,
                    )
                }
            }
        },
        confirmButton = { TextButton({ onPick(picked); onDismiss() }) { Text("انتخاب") } },
        dismissButton = { TextButton(onDismiss) { Text("انصراف") } },
    )
}
