package com.goodpractice.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Small JSON-in-SharedPreferences store. Everything runs in one process, so the flows stay in sync. */
object Store {
    private const val KEY_PLANS = "plans"
    private const val KEY_RULES = "rules"
    private const val KEY_NEXT_ID = "next_id"
    private const val KEY_DAILY = "daily"
    private const val KEY_DAY_SETTINGS = "day_settings"
    private const val KEY_DAILY_LAST_CHECK = "daily_last_check"

    private lateinit var prefs: SharedPreferences
    private val _plans = MutableStateFlow<List<Plan>>(emptyList())
    private val _rules = MutableStateFlow<List<BlockRule>>(emptyList())
    val plans: StateFlow<List<Plan>> = _plans
    val rules: StateFlow<List<BlockRule>> = _rules
    private val _daily = MutableStateFlow<List<DailyItem>>(emptyList())
    private val _daySettings = MutableStateFlow(DaySettings())
    val daily: StateFlow<List<DailyItem>> = _daily
    val daySettings: StateFlow<DaySettings> = _daySettings

    @Synchronized
    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences("store", Context.MODE_PRIVATE)
        _plans.value = readPlans()
        _rules.value = readRules()
        _daily.value = readDaily()
        _daySettings.value = readDaySettings()
    }

    @Synchronized
    fun nextId(): Int {
        val id = prefs.getInt(KEY_NEXT_ID, 1)
        prefs.edit().putInt(KEY_NEXT_ID, id + 1).commit()
        return id
    }

    // ---- Plans ----

    fun plan(id: Int): Plan? = _plans.value.firstOrNull { it.id == id }

    @Synchronized
    fun upsertPlan(plan: Plan) {
        val list = _plans.value.filterNot { it.id == plan.id } + plan
        savePlans(list)
    }

    @Synchronized
    fun deletePlan(id: Int) = savePlans(_plans.value.filterNot { it.id == id })

    // ---- Block rules ----

    fun rule(id: Int): BlockRule? = _rules.value.firstOrNull { it.id == id }

    @Synchronized
    fun upsertRule(rule: BlockRule) = saveRules(_rules.value.filterNot { it.id == rule.id } + rule)

    @Synchronized
    fun deleteRule(id: Int) = saveRules(_rules.value.filterNot { it.id == id })

    // ---- Daily list ----

    @Synchronized
    fun upsertDaily(item: DailyItem) = saveDaily(_daily.value.filterNot { it.id == item.id } + item)

    @Synchronized
    fun deleteDaily(id: Int) = saveDaily(_daily.value.filterNot { it.id == id })

    @Synchronized
    fun saveDaySettings(settings: DaySettings) {
        val json = JSONObject().apply {
            put("mode", settings.mode.name)
            put("fixedMin", settings.fixedMin)
            put("lat", settings.lat ?: JSONObject.NULL)
            put("lon", settings.lon ?: JSONObject.NULL)
        }
        prefs.edit().putString(KEY_DAY_SETTINGS, json.toString()).commit()
        _daySettings.value = settings
    }

    var dailyLastCheck: Long
        get() = prefs.getLong(KEY_DAILY_LAST_CHECK, 0L)
        set(value) { prefs.edit().putLong(KEY_DAILY_LAST_CHECK, value).commit() }

    private fun saveDaily(list: List<DailyItem>) {
        val arr = JSONArray()
        list.forEach { d ->
            arr.put(JSONObject().apply {
                put("id", d.id); put("title", d.title); put("note", d.note)
                put("remindMin", d.remindMin ?: JSONObject.NULL)
                put("doneKey", d.doneKey ?: JSONObject.NULL)
                put("attachments", JSONArray().apply {
                    d.attachments.forEach { a ->
                        put(JSONObject().apply { put("file", a.file); put("name", a.name); put("mime", a.mime) })
                    }
                })
            })
        }
        prefs.edit().putString(KEY_DAILY, arr.toString()).commit()
        _daily.value = list
    }

    private fun readDaily(): List<DailyItem> = parseArray(KEY_DAILY) { o ->
        DailyItem(
            id = o.getInt("id"),
            title = o.getString("title"),
            note = o.optString("note"),
            remindMin = if (o.isNull("remindMin")) null else o.getInt("remindMin").coerceIn(0, 1439),
            doneKey = if (o.isNull("doneKey")) null else o.getString("doneKey"),
            attachments = o.optJSONArray("attachments")?.let { arr ->
                (0 until arr.length()).mapNotNull { i ->
                    val a = arr.optJSONObject(i) ?: return@mapNotNull null
                    Attachment(a.optString("file"), a.optString("name"), a.optString("mime"))
                        .takeIf { Attachments.isValidFileName(it.file) }
                }
            }.orEmpty(),
        )
    }

    private fun readDaySettings(): DaySettings {
        val raw = prefs.getString(KEY_DAY_SETTINGS, null) ?: return DaySettings()
        return runCatching {
            val o = JSONObject(raw)
            val lat = if (o.isNull("lat")) null else o.getDouble("lat").takeIf { it in -90.0..90.0 }
            val lon = if (o.isNull("lon")) null else o.getDouble("lon").takeIf { it in -180.0..180.0 }
            DaySettings(
                mode = runCatching { CutoffMode.valueOf(o.getString("mode")) }.getOrDefault(CutoffMode.SUNSET),
                fixedMin = o.optInt("fixedMin", 4 * 60).coerceIn(0, 1439),
                lat = if (lat != null && lon != null) lat else null,
                lon = if (lat != null && lon != null) lon else null,
            )
        }.getOrDefault(DaySettings())
    }

    // ---- JSON ----

    private fun savePlans(list: List<Plan>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id); put("title", p.title); put("note", p.note)
                put("remindAt", p.remindAt); put("endAt", p.endAt ?: JSONObject.NULL)
                put("repeat", p.repeat.name); put("enabled", p.enabled)
                put("ringing", p.ringing); put("lastFiredAt", p.lastFiredAt)
            })
        }
        prefs.edit().putString(KEY_PLANS, arr.toString()).commit()
        _plans.value = list
    }

    private fun readPlans(): List<Plan> = parseArray(KEY_PLANS) { o ->
        Plan(
            id = o.getInt("id"),
            title = o.getString("title"),
            note = o.optString("note"),
            remindAt = o.getLong("remindAt"),
            endAt = if (o.isNull("endAt")) null else o.getLong("endAt"),
            repeat = runCatching { Repeat.valueOf(o.getString("repeat")) }.getOrDefault(Repeat.ONCE),
            enabled = o.getBoolean("enabled"),
            ringing = o.optBoolean("ringing"),
            lastFiredAt = o.optLong("lastFiredAt"),
        )
    }

    private fun saveRules(list: List<BlockRule>) {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id); put("name", r.name)
                put("packages", JSONArray(r.packages))
                put("startMin", r.startMin); put("endMin", r.endMin)
                put("enabled", r.enabled)
            })
        }
        prefs.edit().putString(KEY_RULES, arr.toString()).commit()
        _rules.value = list
    }

    private fun readRules(): List<BlockRule> = parseArray(KEY_RULES) { o ->
        val pk = o.getJSONArray("packages")
        BlockRule(
            id = o.getInt("id"),
            name = o.optString("name"),
            packages = (0 until pk.length()).map { pk.getString(it) },
            startMin = o.getInt("startMin").coerceIn(0, 1439),
            endMin = o.getInt("endMin").coerceIn(0, 1439),
            enabled = o.getBoolean("enabled"),
        )
    }

    private fun <T> parseArray(key: String, map: (JSONObject) -> T): List<T> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> runCatching { map(arr.getJSONObject(i)) }.getOrNull() }
        }.getOrDefault(emptyList())
    }
}
