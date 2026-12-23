package ir.daroyar.app.data

import org.json.JSONObject

private val converters = Converters()

fun Medicine.toJson(): JSONObject = JSONObject()
    .put("id", id).put("name", name).put("strength", strength).put("form", form.name).put("color", color)
    .put("photo", photo ?: JSONObject.NULL).put("food", food.name).put("doctor", doctor).put("notes", notes)
    .put("repeat", repeat.name).put("weekdays", weekdays).put("intervalDays", intervalDays)
    .put("cycleOn", cycleOn).put("cycleOff", cycleOff).put("times", converters.timesToText(times))
    .put("asNeededAmount", asNeededAmount).put("startDay", startDay).put("endDay", endDay ?: JSONObject.NULL)
    .put("paused", paused).put("stock", stock ?: JSONObject.NULL).put("lowStock", lowStock)
    .put("generatedThrough", generatedThrough)

fun medicineFromJson(j: JSONObject) = Medicine(
    id = j.getLong("id"), name = j.getString("name"), strength = j.getString("strength"),
    form = MedForm.valueOf(j.getString("form")), color = j.getInt("color"),
    photo = if (j.isNull("photo")) null else j.getString("photo"),
    food = Food.valueOf(j.getString("food")), doctor = j.getString("doctor"), notes = j.getString("notes"),
    repeat = Repeat.valueOf(j.getString("repeat")), weekdays = j.getInt("weekdays"),
    intervalDays = j.getInt("intervalDays"), cycleOn = j.getInt("cycleOn"), cycleOff = j.getInt("cycleOff"),
    times = converters.textToTimes(j.getString("times")), asNeededAmount = j.getDouble("asNeededAmount"),
    startDay = j.getLong("startDay"), endDay = if (j.isNull("endDay")) null else j.getLong("endDay"),
    paused = j.getBoolean("paused"), stock = if (j.isNull("stock")) null else j.getDouble("stock"),
    lowStock = j.getDouble("lowStock"), generatedThrough = j.getLong("generatedThrough"),
)

fun Dose.toJson(): JSONObject = JSONObject()
    .put("id", id).put("medId", medId).put("day", day).put("minute", minute).put("amount", amount)
    .put("status", status.name).put("actedAt", actedAt ?: JSONObject.NULL).put("asNeeded", asNeeded)

fun doseFromJson(j: JSONObject) = Dose(
    id = j.getLong("id"), medId = j.getLong("medId"), day = j.getLong("day"), minute = j.getInt("minute"),
    amount = j.getDouble("amount"), status = DoseStatus.valueOf(j.getString("status")),
    actedAt = if (j.isNull("actedAt")) null else j.getLong("actedAt"), asNeeded = j.getBoolean("asNeeded"),
)
