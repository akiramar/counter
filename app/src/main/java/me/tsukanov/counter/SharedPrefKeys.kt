package me.tsukanov.counter

/** Settings that are kept in backups. The ones that aren't text are switches. */
enum class SharedPrefKeys(
    val key: String,
    val isText: Boolean = false,
) {
    ACTIVE_COUNTER("activeKey", isText = true),

    /** The ID of the group whose counters are shown together. Without it, the active counter is shown. */
    ACTIVE_GROUP("activeGroup", isText = true),
    KEEP_SCREEN_ON("keepScreenOn"),
    HIDE_LAST_UPDATE("hideLastUpdate"),
    HARDWARE_BTN_CONTROL_ON("hardControlOn"),
    VIBRATION_ON("vibrationOn"),
    SOUNDS_ON("soundsOn"),
    THEME("theme", isText = true),
    OVERVIEW_BY_COUNTER("overviewByCounter"),
    WHOLE_RATIOS("wholeRatios"),
    SHOW_NOTES("showNotes"),
    COUNT_PERIOD("countPeriod", isText = true),
    CHART_UNIT("chartUnit", isText = true),
    FIRST_WEEKDAY("firstWeekday", isText = true),
    RECORD_GROUPING("recordGrouping", isText = true),

    /** The folder isn't kept in backups, because another phone wouldn't let the app use it. */
    AUTO_BACKUP("autoBackup"),
}
