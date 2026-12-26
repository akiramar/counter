package me.tsukanov.counter

/** Settings that are kept in backups. The ones that aren't text are switches. */
enum class SharedPrefKeys(
    val key: String,
    val isText: Boolean = false,
) {
    ACTIVE_COUNTER("activeKey", isText = true),
    KEEP_SCREEN_ON("keepScreenOn"),
    HIDE_CONTROLS("hideControls"),
    HIDE_LAST_UPDATE("hideLastUpdate"),
    LABEL_CONTROL_ON("labelControlOn"),
    HARDWARE_BTN_CONTROL_ON("hardControlOn"),
    VIBRATION_ON("vibrationOn"),
    SOUNDS_ON("soundsOn"),
    THEME("theme", isText = true),
    OVERVIEW_BY_COUNTER("overviewByCounter"),
}
