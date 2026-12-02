package com.zinhao.kikoeru.eq

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** 用 SharedPreferences 保存均衡器开关、当前设置和自定义预设。界面和播放服务通过它同步。 */
class EqStore(context: Context) {
    val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("asmr_eq", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(v) = prefs.edit().putBoolean(KEY_ENABLED, v).apply()

    var current: EqPreset
        get() = prefs.getString(KEY_CURRENT, null)
            ?.let { runCatching { EqPreset.fromJson(JSONObject(it)) }.getOrNull() }
            ?: EqPreset.FLAT
        set(v) = prefs.edit().putString(KEY_CURRENT, v.toJson().toString()).apply()

    var customPresets: List<EqPreset>
        get() = prefs.getString(KEY_CUSTOM, null)?.let { s ->
            runCatching {
                val arr = JSONArray(s)
                (0 until arr.length()).map { EqPreset.fromJson(arr.getJSONObject(it)) }
            }.getOrNull()
        } ?: emptyList()
        set(v) = prefs.edit()
            .putString(KEY_CUSTOM, JSONArray().apply { v.forEach { put(it.toJson()) } }.toString())
            .apply()

    fun allPresets(): List<EqPreset> = EqPreset.BUILT_IN + customPresets

    /** 保存（同名覆盖）一个自定义预设。 */
    fun saveCustom(preset: EqPreset) {
        val list = customPresets.filterNot { it.name == preset.name }.toMutableList()
        list.add(preset.copy(builtIn = false))
        customPresets = list
    }

    fun deleteCustom(name: String) {
        customPresets = customPresets.filterNot { it.name == name }
    }

    companion object {
        const val KEY_ENABLED = "enabled"
        const val KEY_CURRENT = "current"
        const val KEY_CUSTOM = "custom"
    }
}
