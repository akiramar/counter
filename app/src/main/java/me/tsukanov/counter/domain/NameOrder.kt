package me.tsukanov.counter.domain

import android.icu.text.Collator
import android.icu.text.RuleBasedCollator

/** The alphabet of the phone's language, regardless of case, with numbers in names by their value: 2 before 19. */
class NameOrder : Comparator<String> {
    private val collator =
        Collator.getInstance().apply {
            (this as? RuleBasedCollator)?.numericCollation = true
        }

    // Names that only seem equal to the collator still need an order that is always the same
    override fun compare(a: String, b: String): Int = collator.compare(a, b).takeIf { it != 0 } ?: a.compareTo(b)
}
