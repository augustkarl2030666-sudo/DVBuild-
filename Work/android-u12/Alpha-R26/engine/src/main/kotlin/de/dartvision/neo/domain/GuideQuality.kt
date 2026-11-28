package de.dartvision.neo.domain

/** The established camera quality checks, not a measure of physical device motion. */
enum class GuideImageQuality {
    DARK, BRIGHT, LOW_DETAIL, BRIGHTNESS_CHANGE, USABLE, UNAVAILABLE;

    companion object {
        fun measure(mean: Double, variance: Double, brightnessDelta: Double): GuideImageQuality = when {
            !mean.isFinite() || !variance.isFinite() || !brightnessDelta.isFinite() -> UNAVAILABLE
            mean < 42 -> DARK
            mean > 228 -> BRIGHT
            variance < 170 -> LOW_DETAIL
            brightnessDelta > 15 -> BRIGHTNESS_CHANGE
            else -> USABLE
        }
    }
}

/** One next action for the current image, independent of the scoring decision. */
enum class GuideInstruction(val message: String) {
    ADD_LIGHT("Mach mehr Licht an der Scheibe an."),
    REDUCE_GLARE("Richte das Licht etwas zur Seite, wenn es blendet."),
    CHECK_FOCUS("Halte das Handy ruhig, damit die Kamera scharfstellen kann."),
    HOLD_STEADY("Halte das Handy ruhig und warte kurz."),
    CHECK_CAMERA("Prüfe, ob die Kameralinse frei ist."),
    FRAME_BOARD("Scheibe noch nicht erkannt. Ist sie klein im Bild? Zoome heran. Alle Zahlen müssen sichtbar bleiben."),
    FRAME_ONE_BOARD("Richte die Kamera auf eine einzige Scheibe."),
    KEEP_POSITION("Scheibe gefunden. Halte das Handy ruhig. Lass alle Zahlen sichtbar."),
    READ_NUMBERS("Lass den ganzen Zahlenring im Bild. Warte kurz, bis die Zahlen scharf sind."),
    SHOW_SECTOR_LINES("Die Trennlinien sind noch nicht klar. Halte das Handy ruhig und vermeide Spiegelungen."),
    SHOW_COLORED_RINGS("Die farbigen Ringe sind noch nicht klar. Richte blendendes Licht etwas zur Seite."),
    SHOW_BULL("Die Mitte ist noch nicht klar. Halte das Handy ruhig, damit die Kamera scharfstellen kann."),
    CHECK_CENTER_AND_RINGS("Zahlen erkannt. Die Kamera prüft Mitte und Ringe. Halte das Handy ruhig."),
    CHECK_GEOMETRY("Die Kamera prüft die Scheibe. Warte kurz."),
    WAIT_FOR_PREVIEW("Lass rund um den Zahlenring Platz. Zoome bei Bedarf etwas raus."),
    GEOMETRY_VISIBLE("Die Scheibe passt. Lass das Handy stehen."),
    DETECTOR_UNAVAILABLE("Die Kamera kann die Scheibe gerade nicht prüfen.");

    companion object {
        fun from(
            image: GuideImageQuality,
            candidate: BoardCandidateState,
            proposedCalibration: Boolean,
            stableCalibration: Boolean,
            visibleGrid: Boolean,
            commonProjection: Boolean = false,
            numbersSupported: Boolean = false,
            missingMeasurement: BoardCalibrationMeasurement.Missing? = null,
        ): GuideInstruction = when (image) {
            GuideImageQuality.DARK -> ADD_LIGHT
            GuideImageQuality.BRIGHT -> REDUCE_GLARE
            GuideImageQuality.LOW_DETAIL -> CHECK_FOCUS
            GuideImageQuality.BRIGHTNESS_CHANGE -> HOLD_STEADY
            GuideImageQuality.UNAVAILABLE -> CHECK_CAMERA
            GuideImageQuality.USABLE -> when {
                stableCalibration && visibleGrid -> GEOMETRY_VISIBLE
                stableCalibration -> WAIT_FOR_PREVIEW
                candidate == BoardCandidateState.ENGINE_UNAVAILABLE -> DETECTOR_UNAVAILABLE
                candidate == BoardCandidateState.AMBIGUOUS -> FRAME_ONE_BOARD
                candidate == BoardCandidateState.CANDIDATE && proposedCalibration -> CHECK_GEOMETRY
                candidate == BoardCandidateState.CANDIDATE && missingMeasurement != null -> when (missingMeasurement) {
                    BoardCalibrationMeasurement.Missing.SECTOR_LINES -> SHOW_SECTOR_LINES
                    BoardCalibrationMeasurement.Missing.NUMBERS -> READ_NUMBERS
                    BoardCalibrationMeasurement.Missing.RING_COLORS -> SHOW_COLORED_RINGS
                    BoardCalibrationMeasurement.Missing.BULL -> SHOW_BULL
                    BoardCalibrationMeasurement.Missing.FINAL_PROJECTION -> CHECK_GEOMETRY
                    else -> KEEP_POSITION
                }
                candidate == BoardCandidateState.CANDIDATE && numbersSupported -> CHECK_CENTER_AND_RINGS
                candidate == BoardCandidateState.CANDIDATE && commonProjection -> READ_NUMBERS
                candidate == BoardCandidateState.CANDIDATE -> KEEP_POSITION
                else -> FRAME_BOARD
            }
        }
    }
}

/** Per-indicator evidence only. Never authorizes scoring or claims a clear surround. */
enum class GuideSignal(val symbol: String, val description: String) {
    UNKNOWN("?", "noch offen"),
    CHECK("~", "Prüfung läuft"),
    ISSUE("!", "bitte prüfen"),
    CONFIRMED("✓", "passt")
}

data class GuideQuality(val sight: GuideSignal, val perspective: GuideSignal, val light: GuideSignal, val stillness: GuideSignal) {
    companion object {
        val UNKNOWN = GuideQuality(GuideSignal.UNKNOWN, GuideSignal.UNKNOWN, GuideSignal.UNKNOWN, GuideSignal.UNKNOWN)

        fun from(image: GuideImageQuality, uniqueCandidate: Boolean, commonProjection: Boolean, stableGeometry: Boolean): GuideQuality {
            if (image == GuideImageQuality.UNAVAILABLE) return UNKNOWN
            val usable = image == GuideImageQuality.USABLE
            val confirmed = usable && stableGeometry
            val light = when (image) {
                GuideImageQuality.DARK, GuideImageQuality.BRIGHT -> GuideSignal.ISSUE
                GuideImageQuality.BRIGHTNESS_CHANGE, GuideImageQuality.LOW_DETAIL -> GuideSignal.CHECK
                GuideImageQuality.USABLE -> GuideSignal.CONFIRMED
                GuideImageQuality.UNAVAILABLE -> GuideSignal.UNKNOWN
            }
            val sight = when {
                confirmed -> GuideSignal.CONFIRMED
                uniqueCandidate -> GuideSignal.CHECK
                else -> GuideSignal.ISSUE
            }
            val perspective = when {
                confirmed || usable && commonProjection -> GuideSignal.CONFIRMED
                uniqueCandidate -> GuideSignal.ISSUE
                else -> GuideSignal.CHECK
            }
            // A constant global mean is not motion evidence. Only the existing multi-frame
            // calibration/registration chain can supply a positive geometry-stability signal.
            val stillness = when {
                confirmed -> GuideSignal.CONFIRMED
                image == GuideImageQuality.BRIGHTNESS_CHANGE -> GuideSignal.CHECK
                usable || uniqueCandidate || commonProjection -> GuideSignal.CHECK
                else -> GuideSignal.UNKNOWN
            }
            return GuideQuality(sight, perspective, light, stillness)
        }
    }
}
