package ir.daroyar.app.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import ir.daroyar.app.app
import ir.daroyar.app.data.DoseTime
import ir.daroyar.app.data.Food
import ir.daroyar.app.data.MedForm
import ir.daroyar.app.data.Medicine
import ir.daroyar.app.data.Repeat
import ir.daroyar.app.data.medicineFromJson
import ir.daroyar.app.data.toJson
import ir.daroyar.app.logic.Schedule
import ir.daroyar.app.logic.WEEKDAYS
import ir.daroyar.app.logic.fa
import ir.daroyar.app.logic.faDate
import ir.daroyar.app.logic.faNumber
import ir.daroyar.app.logic.faTime
import ir.daroyar.app.logic.parseAmount
import ir.daroyar.app.logic.toLatinDigits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Text typed into the number fields, kept as typed until saving. */
private data class TimeRow(val minute: Int, val amount: String)

/** Contents of either form. Each form writes back only its own fields. */
private data class Draft(
    val m: Medicine, val rows: List<TimeRow>, val asNeeded: String, val stock: String, val low: String,
    val interval: String, val on: String, val off: String,
) {
    /** The first mistake in the medicine form, or null. */
    fun infoProblem(): String? = when {
        m.name.isBlank() -> "نام دارو را بنویس"
        stock.isNotBlank() && stockValue() == null -> "موجودی درست نیست"
        stock.isNotBlank() && parseAmount(low) == null -> "حد هشدار موجودی درست نیست"
        else -> null
    }

    /** The first mistake in the reminder form, or null. */
    fun reminderProblem(): String? = when {
        m.repeat == Repeat.AS_NEEDED -> if (parseAmount(asNeeded) == null) "مقدار هر بار مصرف درست نیست" else null
        rows.isEmpty() -> "حداقل یک ساعت مصرف اضافه کن"
        rows.any { parseAmount(it.amount) == null } -> "مقدار مصرف یکی از ساعت‌ها درست نیست"
        rows.distinctBy { it.minute }.size != rows.size -> "یک ساعت دو بار وارد شده"
        m.repeat == Repeat.WEEKDAYS && m.weekdays == 0 -> "روزهای هفته را انتخاب کن"
        m.repeat == Repeat.INTERVAL && days(interval) == null -> "فاصلهٔ روزها درست نیست"
        m.repeat == Repeat.CYCLE && (days(on) == null || days(off) == null) -> "روزهای دوره درست نیست"
        m.endDay != null && m.endDay < m.startDay -> "تاریخ پایان قبل از شروع است"
        else -> null
    }

    private fun stockValue() = parseAmount(stock) ?: 0.0.takeIf { toLatinDigits(stock.trim()) == "0" }

    /** [stockEdited] false keeps the row's own stock, which a dose may have lowered meanwhile. */
    fun infoOnto(to: Medicine, stockEdited: Boolean = true) = to.copy(
        name = m.name.trim(), strength = m.strength.trim(), form = m.form, color = m.color, photo = m.photo, doctor = m.doctor.trim(),
        stock = if (!stockEdited) to.stock else if (stock.isBlank()) null else stockValue(), lowStock = parseAmount(low) ?: 5.0,
    )

    fun reminderOnto(to: Medicine) = to.copy(
        repeat = m.repeat, weekdays = m.weekdays, food = m.food, notes = m.notes.trim(), startDay = m.startDay, endDay = m.endDay,
        times = if (m.repeat == Repeat.AS_NEEDED) to.times else rows.map { DoseTime(it.minute, parseAmount(it.amount)!!) }.sortedBy { it.minute },
        asNeededAmount = parseAmount(asNeeded) ?: 1.0,
        intervalDays = days(interval) ?: 2, cycleOn = days(on) ?: 21, cycleOff = days(off) ?: 7,
    )

    fun json(): String = JSONObject().put("m", m.toJson()).put("rows", rows.joinToString("\n") { "${it.minute}|${it.amount}" })
        .put("asNeeded", asNeeded).put("stock", stock).put("low", low).put("interval", interval).put("on", on).put("off", off).toString()

    companion object {
        fun days(s: String): Int? = parseAmount(s)?.takeIf { it % 1 == 0.0 && it <= 365 }?.toInt()

        fun of(m: Medicine) = Draft(
            m, m.times.map { TimeRow(it.minute, faNumber(it.amount)) }, faNumber(m.asNeededAmount),
            m.stock?.let(::faNumber).orEmpty(), faNumber(m.lowStock), m.intervalDays.fa(), m.cycleOn.fa(), m.cycleOff.fa(),
        )

        fun parse(s: String) = JSONObject(s).let { j ->
            Draft(
                medicineFromJson(j.getJSONObject("m")),
                j.getString("rows").lines().filter { it.isNotEmpty() }.map { TimeRow(it.substringBefore('|').toInt(), it.substringAfter('|')) },
                j.getString("asNeeded"), j.getString("stock"), j.getString("low"), j.getString("interval"), j.getString("on"), j.getString("off"),
            )
        }

        /** Survives the process being killed while the camera is open. */
        val saver = Saver<Draft?, String>({ it?.json() ?: "" }, { if (it.isEmpty()) null else parse(it) })
    }
}

/** Step one: what the medicine is. [onNext] saves nothing itself; it opens an empty form for the next medicine. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MedicineForm(id: Long, onClose: () -> Unit, onNext: () -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val scope = rememberCoroutineScope()
    val draftState = rememberSaveable(stateSaver = Draft.saver) { mutableStateOf(if (id == 0L) Draft.of(Medicine(startDay = app.repo.today())) else null) }
    var original by rememberSaveable { mutableStateOf(draftState.value?.json()) }
    LaunchedEffect(id) {
        if (draftState.value == null) app.repo.store.medicine(id)?.let { Draft.of(it) }.let {
            if (it == null) onClose() else { original = it.json(); draftState.value = it }
        }
    }
    val draft = draftState.value ?: return
    val m = draft.m
    fun set(d: Draft) { draftState.value = d }
    fun med(change: Medicine.() -> Medicine) { draftState.value = draftState.value!!.let { it.copy(m = it.m.change()) } }
    var tried by rememberSaveable { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }

    // ---- photo ----
    var cameraFile by rememberSaveable { mutableStateOf<String?>(null) }
    fun usePhoto(uri: Uri, temp: File? = null) {
        scope.launch {
            val name = withContext(Dispatchers.IO) { app.repo.photos.import(uri).also { temp?.delete() } }
            if (name != null) med { copy(photo = name) }
            else Toast.makeText(context, "این عکس خوانده نشد", Toast.LENGTH_LONG).show()
        }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let { uri -> usePhoto(uri) } }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        cameraFile?.let { path -> File(path).let { if (ok) usePhoto(Uri.fromFile(it), it) else it.delete() } }
        cameraFile = null
    }
    fun takePhoto() {
        val file = File(context.cacheDir, "camera").apply { mkdirs() }.resolve("${UUID.randomUUID()}.jpg")
        cameraFile = file.path
        runCatching { camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.files", file)) }
            .onFailure { Toast.makeText(context, "برنامهٔ دوربین پیدا نشد", Toast.LENGTH_LONG).show() }
    }

    fun save(then: () -> Unit) {
        tried = true
        if (draft.infoProblem() != null) return
        val stockEdited = id == 0L || draft.stock != original?.let { Draft.parse(it).stock }
        app.scope.launch {
            app.reminders.edit { if (id == 0L) save(draft.infoOnto(Medicine(startDay = today()))) else edit(id) { draft.infoOnto(it, stockEdited) } }
        }
        then()
    }

    FormPage(
        if (id == 0L) "داروی جدید" else "ویرایش دارو", changed = draft.json() != original, problem = draft.infoProblem().takeIf { tried },
        onClose = onClose, onDelete = if (id == 0L) null else ({ askDelete = true }),
        buttons = {
            Button({ save(onClose) }, Modifier.fillMaxWidth().height(52.dp)) { Text("ذخیره") }
            if (id == 0L) OutlinedButton({
                save { Toast.makeText(context, "«${m.name.trim()}» اضافه شد", Toast.LENGTH_SHORT).show(); onNext() }
            }, Modifier.fillMaxWidth().height(52.dp)) { Text("ذخیره و افزودن داروی بعدی") }
        },
    ) {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MedPicture(m, 96.dp, zoomable = true)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        TextButton({ takePhoto() }) { Text("گرفتن عکس با دوربین") }
                        TextButton({ gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("انتخاب از گالری") }
                        if (m.photo != null) TextButton({ med { copy(photo = null) } }) { Text("حذف عکس", color = MaterialTheme.colorScheme.error) }
                    }
                }
                Field("نام دارو", m.name, isError = tried && m.name.isBlank()) { med { copy(name = it) } }
                Field("قدرت دارو (مثلاً ۵۰۰ میلی‌گرم)", m.strength) { med { copy(strength = it) } }
                Label("نوع")
                Chips(MedForm.entries, m.form, { it.label }) { med { copy(form = it) } }
                Label("رنگ")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MED_COLORS.forEachIndexed { i, c ->
                        Box(
                            Modifier.size(36.dp).clip(CircleShape)
                                .then(if (i == m.color) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                                .clickable(onClickLabel = "رنگ ${(i + 1).fa()}") { med { copy(color = i) } }.padding(5.dp).clip(CircleShape).background(c),
                        )
                    }
                }
            }

            Panel {
                Text("موجودی", style = MaterialTheme.typography.titleMedium)
                Text("اگر تعداد را بنویسی، با هر مصرف کم می‌شود و قبل از تمام شدن خبرت می‌کنم. (اختیاری)", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Number("الان چند ${m.form.unit} داری؟", draft.stock, Modifier.weight(1f)) { set(draft.copy(stock = it)) }
                    Number("هشدار وقتی رسید به", draft.low, Modifier.weight(1f)) { set(draft.copy(low = it)) }
                }
            }

            Panel { Field("نام پزشک (اختیاری)", m.doctor) { med { copy(doctor = it) } } }
    }
    if (askDelete) Confirm(
        "حذف ${m.name}", "دارو، یادآوری و تمام سابقهٔ مصرفش پاک می‌شود. اگر فقط می‌خواهی زنگ نزند، یادآوری‌اش را در صفحهٔ «یادآوری» متوقف یا حذف کن.", "حذف کن", { askDelete = false },
    ) { app.scope.launch { app.reminders.edit { delete(id) } }; onClose() }
}

/** Step two: how the chosen medicine must be taken. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReminderForm(id: Long, onClose: () -> Unit) {
    val app = LocalContext.current.app
    val draftState = rememberSaveable(stateSaver = Draft.saver) { mutableStateOf<Draft?>(null) }
    var original by rememberSaveable { mutableStateOf<String?>(null) }
    var isNew by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(id) {
        if (draftState.value != null) return@LaunchedEffect
        val stored = app.repo.store.medicine(id) ?: return@LaunchedEffect onClose()
        isNew = stored.repeat == Repeat.NONE
        val d = Draft.of(if (isNew) stored.copy(repeat = Repeat.DAILY, startDay = app.repo.today(), endDay = null) else stored)
        original = d.json()
        draftState.value = d
    }
    val draft = draftState.value ?: return
    val m = draft.m
    fun set(d: Draft) { draftState.value = d }
    fun med(change: Medicine.() -> Medicine) { draftState.value = draftState.value!!.let { it.copy(m = it.m.change()) } }
    var tried by rememberSaveable { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }

    FormPage(
        if (isNew) "یادآوری جدید" else "ویرایش یادآوری", changed = draft.json() != original, problem = draft.reminderProblem().takeIf { tried },
        onClose = onClose, onDelete = if (isNew) null else ({ askDelete = true }),
        buttons = {
            Button({
                tried = true
                if (draft.reminderProblem() == null) {
                    app.scope.launch { app.reminders.edit { edit(id) { draft.reminderOnto(it) } } }
                    onClose()
                }
            }, Modifier.fillMaxWidth().height(52.dp)) { Text("ذخیرهٔ یادآوری") }
        },
    ) {
            Panel(color = MaterialTheme.colorScheme.primaryContainer) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MedPicture(m, 64.dp, zoomable = true)
                    Spacer(Modifier.width(12.dp))
                    Text(m.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }

            Panel {
                Text("دستور مصرف", style = MaterialTheme.typography.titleMedium)
                Text("هر چه دکتر گفته بنویس؛ موقع زنگ زدن نشانت می‌دهم.", style = MaterialTheme.typography.bodySmall)
                Field("مثلاً «با یک لیوان آب»", m.notes, singleLine = false) { med { copy(notes = it) } }
            }

            Panel {
                Text("برنامهٔ مصرف", style = MaterialTheme.typography.titleMedium)
                Chips(Repeat.entries - Repeat.NONE, m.repeat, { it.label }) { med { copy(repeat = it) } }
                when (m.repeat) {
                    Repeat.WEEKDAYS -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WEEKDAYS.forEachIndexed { i, d ->
                            FilterChip(m.weekdays shr i and 1 == 1, { med { copy(weekdays = weekdays xor (1 shl i)) } }, { Text(d) })
                        }
                    }
                    Repeat.INTERVAL -> Number("هر چند روز یک بار؟", draft.interval) { set(draft.copy(interval = it)) }
                    Repeat.CYCLE -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Number("روزهای مصرف", draft.on, Modifier.weight(1f)) { set(draft.copy(on = it)) }
                        Number("روزهای استراحت", draft.off, Modifier.weight(1f)) { set(draft.copy(off = it)) }
                    }
                    Repeat.AS_NEEDED -> {
                        Text("زنگ نمی‌زند؛ هر وقت مصرف کردی از صفحهٔ امروز ثبتش کن.", style = MaterialTheme.typography.bodySmall)
                        Number("مقدار هر بار (${m.form.unit})", draft.asNeeded) { set(draft.copy(asNeeded = it)) }
                    }
                    Repeat.DAILY, Repeat.NONE -> {}
                }
                if (m.repeat != Repeat.AS_NEEDED) TimesEditor(draft.rows, m.form.unit) { set(draft.copy(rows = it)) }
            }

            Panel {
                Label("نسبت به غذا")
                Chips(Food.entries, m.food, { it.label }) { med { copy(food = it) } }
                if (m.repeat != Repeat.AS_NEEDED) Dates(m) { med(it) }
            }

    }
    if (askDelete) Confirm(
        "حذف یادآوری ${m.name}", "دیگر برای این دارو زنگ نمی‌زند. خود دارو و سابقهٔ مصرفش می‌ماند.", "حذف یادآوری", { askDelete = false },
    ) { app.scope.launch { app.reminders.edit { removeReminder(id) } }; onClose() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FormPage(
    title: String, changed: Boolean, problem: String?, onClose: () -> Unit, onDelete: (() -> Unit)?,
    buttons: @Composable ColumnScope.() -> Unit, content: @Composable ColumnScope.() -> Unit,
) {
    var askDiscard by remember { mutableStateOf(false) }
    val leave = { if (changed) askDiscard = true else onClose() }
    BackHandler(onBack = leave)
    Scaffold(
        Modifier.imePadding(),
        topBar = {
            TopAppBar(
                { Text(title) },
                navigationIcon = { IconButton(leave) { Icon(Icons.Default.Close, "بستن") } },
                actions = { if (onDelete != null) IconButton(onDelete) { Icon(Icons.Default.Delete, "حذف") } },
            )
        },
        bottomBar = {
            Column(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).navigationBarsPadding().padding(16.dp, 10.dp),
                Arrangement.spacedBy(8.dp),
            ) {
                if (problem != null) Text(problem, color = MaterialTheme.colorScheme.error)
                buttons()
            }
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 8.dp),
            Arrangement.spacedBy(12.dp), content = content,
        )
    }
    if (askDiscard) Confirm("ذخیره نشده", "تغییرات دور ریخته شود؟", "دور بریز", { askDiscard = false }, onClose)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimesEditor(rows: List<TimeRow>, unit: String, onChange: (List<TimeRow>) -> Unit) {
    /** Index being edited; rows.size adds a new one. */
    var picking by rememberSaveable { mutableStateOf<Int?>(null) }
    Label("ساعت‌ها")
    rows.forEachIndexed { i, row ->
        key(i) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ picking = i }) { Text(faTime(row.minute), style = MaterialTheme.typography.titleMedium) }
                Number("مقدار ($unit)", row.amount, Modifier.weight(1f)) { v -> onChange(rows.mapIndexed { j, r -> if (j == i) r.copy(amount = v) else r }) }
                IconButton({ onChange(rows - row) }) { Icon(Icons.Default.Close, "حذف ساعت ${faTime(row.minute)}") }
            }
        }
    }
    TextButton({ picking = rows.size }) { Icon(Icons.Default.Add, null); Text("افزودن ساعت") }
    Label("یا پر کردن خودکار از اولین ساعت:")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(4, 6, 8, 12).forEach { h ->
            FilterChip(false, {
                val first = rows.firstOrNull() ?: TimeRow(8 * 60, "۱")
                onChange(Schedule.everyHours(h, first.minute, 1.0).map { TimeRow(it.minute, first.amount) })
            }, { Text("هر ${h.fa()} ساعت") })
        }
    }
    picking?.let { i ->
        TimePick(rows.getOrNull(i)?.minute ?: 20 * 60, { picking = null }) { minute ->
            val new = if (i < rows.size) rows.mapIndexed { j, r -> if (j == i) r.copy(minute = minute) else r }
            else rows + TimeRow(minute, rows.lastOrNull()?.amount ?: "۱")
            onChange(new.sortedBy { it.minute })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePick(initial: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val state = rememberTimePickerState(initial / 60, initial % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ساعت مصرف") },
        text = {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), Alignment.Center) { TimePicker(state) }
            }
        },
        confirmButton = { TextButton({ onPick(state.hour * 60 + state.minute); onDismiss() }) { Text("تأیید") } },
        dismissButton = { TextButton(onDismiss) { Text("انصراف") } },
    )
}

@Composable
private fun Dates(m: Medicine, med: (Medicine.() -> Medicine) -> Unit) {
    var pickStart by remember { mutableStateOf(false) }
    var pickEnd by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text("شروع")
        OutlinedButton({ pickStart = true }) { Text(faDate(m.startDay, year = true)) }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text("تاریخ پایان دارد")
        Switch(m.endDay != null, { on -> med { copy(endDay = if (on) startDay + 6 else null) } })
    }
    if (m.endDay != null) Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text("آخرین روز (${(m.endDay - m.startDay + 1).toInt().coerceAtLeast(0).fa()} روز)")
        OutlinedButton({ pickEnd = true }) { Text(faDate(m.endDay, year = true)) }
    }
    if (pickStart) DatePick(m.startDay, null, { pickStart = false }) { new ->
        // Moving the start keeps the length of the course.
        med { copy(startDay = new, endDay = endDay?.plus(new - startDay)) }
    }
    if (pickEnd) DatePick(m.endDay ?: m.startDay, m.startDay, { pickEnd = false }) { med { copy(endDay = it) } }
}

@Composable
private fun Label(text: String) = Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Field(label: String, value: String, isError: Boolean = false, singleLine: Boolean = true, onChange: (String) -> Unit) =
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = singleLine, isError = isError)

@Composable
private fun Number(label: String, value: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) = OutlinedTextField(
    value, { onChange(it.fa()) }, modifier, label = { Text(label, maxLines = 1) }, singleLine = true,
    isError = value.isNotEmpty() && parseAmount(value) == null && value != "۰",
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Chips(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { FilterChip(it == selected, { onSelect(it) }, { Text(label(it)) }) }
    }
