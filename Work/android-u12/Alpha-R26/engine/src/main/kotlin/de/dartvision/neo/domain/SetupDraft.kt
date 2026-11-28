package de.dartvision.neo.domain

enum class SetupStep { COUNT, NAMES, MODES }

/** Unfinished input is independent of a committed game. Hidden player slots are retained. */
data class SetupDraft(
    val playerCount: Int = 2,
    val rawNames: List<String> = List(8) { "Spieler ${it + 1}" },
    val mode: GameMode = GameMode.X501,
    val step: SetupStep = SetupStep.COUNT,
    val inProgress: Boolean = false
) {
    init {
        require(playerCount in 1..8)
        require(rawNames.size == 8)
        require(inProgress || step == SetupStep.COUNT)
    }
    fun withPlayerCount(count: Int) = copy(playerCount = count)
    fun withName(index: Int, value: String): SetupDraft {
        require(index in 0..7)
        return copy(rawNames = rawNames.mapIndexed { i, old -> if(i == index) value else old })
    }
    fun withVisibleNames(values: List<String>): SetupDraft {
        require(values.size == playerCount)
        return copy(rawNames = rawNames.mapIndexed { i, old -> values.getOrNull(i) ?: old })
    }
    fun at(step: SetupStep) = copy(step = step, inProgress = true)
    fun completed() = copy(step = SetupStep.COUNT, inProgress = false)
    fun gameSettings() = GameSettings(mode, rawNames.take(playerCount).mapIndexed { i, name ->
        name.trim().ifBlank { "Spieler ${i + 1}" }
    }, doubleIn = false, outRule = if(mode.kind == Kind.X01) OutRule.DOUBLE else OutRule.STRAIGHT)
}
