package me.tsukanov.counter.domain

/** The color that the user gave to a counter. It is stored by its name, so that shades can change. */
enum class CounterColor {
    BLUE,
    TEAL,
    GREEN,
    PURPLE,
    PINK,
    TERRACOTTA,
    BROWN,
    GRAY,
    ;

    companion object {
        /** Returns null, which is no color, also for a name that this version doesn't know. */
        fun of(name: String?): CounterColor? = entries.find { it.name == name }
    }
}
