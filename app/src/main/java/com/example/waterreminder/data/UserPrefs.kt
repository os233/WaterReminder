package com.example.waterreminder.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** 轻量用户设置（每日目标、引导与个人资料等），SharedPreferences 存储 */
object UserPrefs {
    private const val PREFS = "user_prefs"
    private const val KEY_DAILY_GOAL = "daily_goal"

    // 引导与个人资料（v0.2 新增 key；既有 key 名是已发布客户端的持久化接口，不得改名）
    private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
    private const val KEY_USER_GENDER = "user_gender"
    private const val KEY_USER_WEIGHT_KG = "user_weight_kg"
    private const val KEY_USER_ACTIVITY_LEVEL = "user_activity_level"

    const val DEFAULT_GOAL = 2000

    fun getDailyGoal(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_DAILY_GOAL, DEFAULT_GOAL)

    fun setDailyGoal(context: Context, goal: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit { putInt(KEY_DAILY_GOAL, goal) }
    }

    fun isOnboardingCompleted(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ONBOARDING_COMPLETED, false)

    fun setOnboardingCompleted(context: Context, completed: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit { putBoolean(KEY_ONBOARDING_COMPLETED, completed) }
    }

    fun getUserGender(context: Context): Gender? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_USER_GENDER, null)
            ?.let { stored -> runCatching { Gender.valueOf(stored) }.getOrNull() }

    fun setUserGender(context: Context, gender: Gender) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit { putString(KEY_USER_GENDER, gender.name) }
    }

    /** 0 表示未填写 */
    fun getUserWeightKg(context: Context): Int? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_USER_WEIGHT_KG, 0)
            .takeIf { it > 0 }

    fun setUserWeightKg(context: Context, weightKg: Int?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit { putInt(KEY_USER_WEIGHT_KG, weightKg ?: 0) }
    }

    fun getUserActivityLevel(context: Context): ActivityLevel? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_USER_ACTIVITY_LEVEL, null)
            ?.let { stored -> runCatching { ActivityLevel.valueOf(stored) }.getOrNull() }

    fun setUserActivityLevel(context: Context, level: ActivityLevel) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit { putString(KEY_USER_ACTIVITY_LEVEL, level.name) }
    }

    internal fun <T> observe(context: Context, read: (Context) -> T) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).observe { read(context.applicationContext) }

    internal fun options(context: Context): DisplayOptions {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return DisplayOptions(
            bay = prefs.getBoolean("bay", false),
            gentle = prefs.getBoolean("gentle", false),
            motion = prefs.getBoolean("motion", true),
            haptic = prefs.getBoolean("haptic", false),
            dynamicColor = prefs.getBoolean("dynamic_color", false),
            theme = prefs.getInt("theme", 0),
            visitor = visitorFromName(prefs.getString("bay_visitor", null)),
            amounts = defaultAmounts.mapIndexed { i, ml -> prefs.getInt("cup_$i", ml) }
        )
    }

    internal fun saveOptions(context: Context, value: DisplayOptions) {
        require(value.amounts.size == 3 && value.amounts.all(::validAmount))
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putBoolean("bay", value.bay)
            putBoolean("gentle", value.gentle)
            putBoolean("motion", value.motion)
            putBoolean("haptic", value.haptic)
            putBoolean("dynamic_color", value.dynamicColor)
            putInt("theme", value.theme)
            putString("bay_visitor", value.visitor.name)
            value.amounts.forEachIndexed { index, ml -> putInt("cup_$index", ml) }
        }
    }
}

internal val defaultAmounts = listOf(200, 350, 500)
internal fun validAmount(value: Int) = value in WaterRecord.MIN_AMOUNT_ML..WaterRecord.MAX_AMOUNT_ML

internal data class DisplayOptions(
    val bay: Boolean = false,
    val gentle: Boolean = false,
    val motion: Boolean = true,
    val haptic: Boolean = false,
    val dynamicColor: Boolean = false,
    val theme: Int = 0,
    val visitor: Visitor = Visitor.RAY,
    val amounts: List<Int> = defaultAmounts
)

internal fun <T> SharedPreferences.observe(read: () -> T) = callbackFlow {
    val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(read()) }
    registerOnSharedPreferenceChangeListener(listener)
    trySend(read())
    awaitClose { unregisterOnSharedPreferenceChangeListener(listener) }
}.distinctUntilChanged()
