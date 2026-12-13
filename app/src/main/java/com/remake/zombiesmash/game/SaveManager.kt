package com.remake.zombiesmash.game

import android.content.Context

class SaveManager(context: Context) {
    private val prefs = context.getSharedPreferences("zombiesmash_save_v1", Context.MODE_PRIVATE)

    var bestDay: Int
        get() = prefs.getInt("best_day", 1)
        set(value) = prefs.edit().putInt("best_day", value).apply()

    var highScore: Int
        get() = prefs.getInt("high_score", 0)
        set(value) = prefs.edit().putInt("high_score", value).apply()

    var coins: Int
        get() = prefs.getInt("coins", 50)
        set(value) = prefs.edit().putInt("coins", value).apply()

    var houseArmorLevel: Int
        get() = prefs.getInt("house_armor_lvl", 1)
        set(value) = prefs.edit().putInt("house_armor_lvl", value).apply()

    var weaponCooldownLevel: Int
        get() = prefs.getInt("weapon_cd_lvl", 1)
        set(value) = prefs.edit().putInt("weapon_cd_lvl", value).apply()

    var stompDamageLevel: Int
        get() = prefs.getInt("stomp_dmg_lvl", 1)
        set(value) = prefs.edit().putInt("stomp_dmg_lvl", value).apply()
}
