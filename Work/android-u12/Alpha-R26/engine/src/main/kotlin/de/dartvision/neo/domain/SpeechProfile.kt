package de.dartvision.neo.domain

enum class SpeechProfile(val label: String, val description: String) {
    TOURNAMENT("Turnier", "Knappe Trefferansagen"),
    LIVING_ROOM("Wohnzimmer", "Vollständige Trefferansagen"),
    PARTY("Party", "Trefferansagen mit höchstens einem kurzen Spruch pro Aufnahme");

    fun hitLine(hit: Hit, earlierDarts: List<Hit>): String {
        if (this == TOURNAMENT && hit.ring == Ring.SINGLE) return hit.number.toString()
        val call = hit.announce()
        if (this == PARTY && isHighlight(hit) && earlierDarts.none(::isHighlight)) {
            return "$call. Stark!"
        }
        return call
    }

    fun preview(): String = listOf(Hit.single(20), Hit.triple(20))
        .joinToString(". ") { hitLine(it, emptyList()) }

    companion object {
        fun fromStoredLabel(label: String?): SpeechProfile =
            entries.firstOrNull { it.label == label } ?: LIVING_ROOM

        private fun isHighlight(hit: Hit): Boolean =
            hit == Hit.BULLSEYE || hit.ring == Ring.TRIPLE && hit.number == 20
    }
}
