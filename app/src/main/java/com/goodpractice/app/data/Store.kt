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

    private lateinit var prefs: SharedPreferences
    private val _plans = MutableStateFlow<List<Plan>>(emptyList())
    private val _rules = MutableStateFlow<List<BlockRule>>(emptyList())
    val plans: StateFlow<List<Plan>> = _plans
    val rules: StateFlow<List<BlockRule>> = _rules

    @Synchronized
    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences("store", Context.MODE_PRIVATE)
        _plans.value = readPlans()
        _rules.value = readRules()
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

    /**
     * Saves a rule. A locked rule may only become stricter: stay enabled, keep its times,
     * keep every app (new apps may be added) and keep or extend its lock.
     * @return false if the change was refused.
     */
    @Synchronized
    fun upsertRule(rule: BlockRule): Boolean {
        val old = rule(rule.id)
        if (old != null && old.isLocked()) {
            val stricter = rule.enabled &&
                rule.startMin == old.startMin &&
                rule.endMin == old.endMin &&
                rule.packages.containsAll(old.packages) &&
                rule.lockedUntil >= old.lockedUntil
            if (!stricter) return false
        }
        saveRules(_rules.value.filterNot { it.id == rule.id } + rule)
        return true
    }

    @Synchronized
    fun deleteRule(id: Int): Boolean {
        if (rule(id)?.isLocked() == true) return false
        saveRules(_rules.value.filterNot { it.id == id })
        return true
    }

    fun anyLockActive(now: Long = System.currentTimeMillis()) = _rules.value.any { it.isLocked(now) }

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
                put("enabled", r.enabled); put("lockedUntil", r.lockedUntil)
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
            lockedUntil = o.optLong("lockedUntil"),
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
