package de.dartvision.neo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.SystemClock
import android.util.Base64
import de.dartvision.neo.domain.*
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal object BoardNumberReader {
    private const val GLYPH_WIDTH = 24
    private const val GLYPH_HEIGHT = 28
    private data class Shape(val inkBits: LongArray, val ink: Int, val aspect: Double)
    private val templates by lazy(::loadTemplates)
    private data class WireShape(val shape: Shape, val expandedInk: LongArray)
    private data class DigitMatch(val value: Int, val similarity: Double, val margin: Double)
    private val wireTemplates by lazy { loadWireTemplates() }
    private val detachedTemplates by lazy {
        loadWireTemplates(listOf(
            Imgproc.FONT_HERSHEY_SIMPLEX, Imgproc.FONT_HERSHEY_PLAIN,
            Imgproc.FONT_HERSHEY_DUPLEX, Imgproc.FONT_HERSHEY_TRIPLEX,
        ))
    }
    private val wholeNumberWireTemplates by lazy { wireTemplates.filterKeys { it != 0 } }
    private val digitWireTemplates by lazy {
        wireTemplates.filterKeys { it < 10 }.toMutableMap().apply {
            val upright = BooleanArray(12 * 40) { it % 12 in 4..6 && it / 12 in 4..35 }
            this[1] = getValue(1) + wireShape(checkNotNull(shape(upright, 12, 40)))
        }
    }

    fun read(
        sourceRgba: Mat, width: Int, height: Int, projection: ColorBandProjectionCheck?,
        sectors: RectifiedSectorEvidence?, toBuffer: (FramePoint) -> FramePoint,
        uprightRotationDegrees: Int, diagnostic: ((String) -> Unit)? = null,
        retryOutwardRail: Boolean = false,
    ): BoardNumberOrientation? {
        if (sectors?.state != RectifiedSectorState.ALL_TWENTY_SUPPORTED) return null
        val model = projection?.model ?: return null
        val start = diagnostic?.let { SystemClock.elapsedRealtimeNanos() }
        val windows = prepareWindows(sourceRgba, width, height, model, sectors, uprightRotationDegrees, 1024)
            ?: return null
        val afterPreparation = start?.let { SystemClock.elapsedRealtimeNanos() }
        if (diagnostic != null) exportDetachedDigitWindows(windows, model, sectors, toBuffer, diagnostic)
        val radial = (0 until 20).map { slot -> windows.sample(slot, BoardNumberLayout.RADIAL) }
        val readings = mapOf(
            BoardNumberLayout.UPRIGHT to (0 until 20).mapNotNull { slot ->
                windows.sample(slot, BoardNumberLayout.UPRIGHT)?.let { recognize(slot, it) }
            },
            BoardNumberLayout.RADIAL to radial.mapIndexedNotNull { slot, pixels -> pixels?.let { recognize(slot, it) } },
        )
        val printed = BoardNumberOrientationFinder.resolve(model, sectors, readings, toBuffer)
        val initial = if (printed.state == BoardOrientationState.SUPPORTED) printed else {
            readWireNumbers(radial, model, sectors, toBuffer, printed, diagnostic, "initial")
        }
        val orientation = if (retryOutwardRail && initial.state == BoardOrientationState.INSUFFICIENT_READINGS &&
            initial.wireRail?.let { !BoardNumberRail.isDistributed(it.windows) } == true
        ) {
            val outward = if (max(sourceRgba.cols(), sourceRgba.rows()) <= 1024) windows else {
                prepareWindows(sourceRgba, width, height, model, sectors, uprightRotationDegrees, 1280)
            }
            val fallback = outward?.let {
                readWireNumbers(
                    (0 until 20).map(it::sampleOutwardRail), model, sectors, toBuffer, printed, diagnostic, "outward",
                )
            }
            if (fallback != null) {
                val rail = fallback.wireRail
                diagnostic?.invoke(
                    "board outward rail state=${fallback.state} rail=${rail?.windows?.size} " +
                        "glyphs=${rail?.glyphWindows} wire=${rail?.readings?.size} " +
                        "attached=${rail?.attachedReadings?.size} split=${rail?.splitReadings?.size}",
                )
            }
            if (diagnostic != null && outward != null && fallback != null) {
                val farther = readWireNumbers(
                    (0 until 20).map(outward::sampleFartherOutwardRail),
                    model, sectors, toBuffer, printed, null, "farther",
                )
                fun outcome(value: BoardNumberOrientation): String {
                    val rail = value.wireRail
                    val distributed = rail?.let { BoardNumberRail.isDistributed(it.windows) } == true
                    val point = value.d20CenterInBuffer?.let { "${it.x},${it.y}" } ?: "none"
                    return "${value.state}:${rail?.windows?.size ?: 0}:$distributed:${rail?.glyphWindows ?: 0}:$point"
                }
                diagnostic("board outward comparison near=${outcome(fallback)} farther=${outcome(farther)}")
            }
            if (fallback?.state == BoardOrientationState.SUPPORTED) fallback else initial
        } else initial
        if (start != null && afterPreparation != null) {
            val elapsed = SystemClock.elapsedRealtimeNanos() - start
            diagnostic?.invoke("board number preparation nanos=${afterPreparation - start}")
            diagnostic?.invoke("board number orientation nanos=$elapsed")
            val readingsByLayout = readings.mapValues { (_, values) -> values.size }
            val rail = orientation.wireRail
            diagnostic?.invoke(
                "board number evidence state=${orientation.state} printed=$readingsByLayout " +
                    "rail=${rail?.windows?.size} glyphs=${rail?.glyphWindows} wire=${rail?.readings?.size} " +
                    "attached=${rail?.attachedReadings?.size} split=${rail?.splitReadings?.size}",
            )
        }
        return orientation
    }

    private fun exportDetachedDigitWindows(
        windows: BoardNumberWindows, model: UnorientedRingModel, sectors: RectifiedSectorEvidence,
        toBuffer: (FramePoint) -> FramePoint, diagnostic: (String) -> Unit,
    ) {
        val centers = (0 until 20).map { slot ->
            BoardNumberOrientationFinder.outerSectorCenter(model, sectors, slot)?.let(toBuffer) ?: return
        }
        diagnostic("detached digits centers=" + centers.joinToString(";") { "${it.x},${it.y}" })
        for (inside in listOf(false, true)) {
            val raw = (0 until 20).map { windows.sampleDetachedDigit(it, inside) }
            val start = SystemClock.elapsedRealtimeNanos()
            val phase = DetachedBoardNumbers.probe(raw) { mask, digits, ranks ->
                val glyph = shape(mask, BoardNumberWindows.SIDE, BoardNumberWindows.SIDE) ?: return@probe
                val observed = wireShape(glyph)
                for (number in if (digits == 1) 1..9 else 10..20) {
                    val score = detachedTemplates.getValue(number).maxOf { wireSimilarity(observed, it) }
                    ranks[number - 1] = max(ranks[number - 1], score)
                }
            }
            diagnostic("detached native inside=$inside phase=${phase ?: "none"} nanos=${SystemClock.elapsedRealtimeNanos() - start}")
            val encoded = raw.joinToString(",") { it?.let { p -> Base64.encodeToString(p, Base64.NO_WRAP) } ?: "-" }
            diagnostic("detached digits inside=$inside windows=$encoded")
        }
    }

    private fun prepareWindows(
        sourceRgba: Mat, width: Int, height: Int, model: UnorientedRingModel, sectors: RectifiedSectorEvidence,
        uprightRotationDegrees: Int, maxSide: Int,
    ): BoardNumberWindows? {
        val factor = min(1.0, maxSide.toDouble() / max(sourceRgba.cols(), sourceRgba.rows()))
        val sampleWidth = max(1, (sourceRgba.cols() * factor).roundToInt())
        val sampleHeight = max(1, (sourceRgba.rows() * factor).roundToInt())
        val gray = ByteArray(sampleWidth * sampleHeight)
        val resized = Mat()
        val luma = Mat()
        try {
            val sample = if (factor < 1) {
                Imgproc.resize(sourceRgba, resized, Size(sampleWidth.toDouble(), sampleHeight.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
                resized
            } else sourceRgba
            Imgproc.cvtColor(sample, luma, Imgproc.COLOR_RGBA2GRAY)
            if (luma.get(0, 0, gray) != gray.size) return null
        } finally {
            luma.release()
            resized.release()
        }
        return BoardNumberWindows(sampleWidth, sampleHeight, gray, width, height, model, sectors, uprightRotationDegrees)
    }

    private fun readWireNumbers(
        radial: List<ByteArray?>, model: UnorientedRingModel, sectors: RectifiedSectorEvidence,
        toBuffer: (FramePoint) -> FramePoint, printed: BoardNumberOrientation,
        diagnostic: ((String) -> Unit)?, pass: String,
    ): BoardNumberOrientation {
        val rail = radial.mapIndexedNotNull { slot, pixels -> pixels?.let { BoardNumberRail.measure(slot, it) } }
        if (!BoardNumberRail.isDistributed(rail)) {
            return printed.withWireRail(BoardNumberRailEvidence(BoardOrientationState.INSUFFICIENT_READINGS, rail, 0, emptyList()))
        }
        if (diagnostic != null) {
            val centers = (0 until 20).map { slot ->
                BoardNumberOrientationFinder.outerSectorCenter(model, sectors, slot)?.let(toBuffer)
            }
            if (centers.all { it != null }) {
                diagnostic("wire rank centers pass=$pass " + centers.filterNotNull().joinToString(";") { "${it.x},${it.y}" })
                logWireRanks(radial, rail, pass, diagnostic)
            }
        }
        val masks = rail.mapNotNull { window ->
            val pixels = BoardNumberRail.keepInside(checkNotNull(radial[window.slot]), window)
            val mask = numberMask(pixels, wire = true) ?: return@mapNotNull null
            window to mask
        }
        val glyphs = masks.mapNotNull { (window, mask) -> wireGlyph(window.slot, mask) }
        val wireReadings = recognizeWire(glyphs)
        val wire = BoardNumberOrientationFinder.resolve(model, sectors, mapOf(BoardNumberLayout.RADIAL to wireReadings), toBuffer)
        if (wire.state == BoardOrientationState.SUPPORTED) {
            return wire.withWireRail(BoardNumberRailEvidence(wire.state, rail, glyphs.size, wireReadings))
        }
        val attachedMasks = masks.mapNotNull { (window, mask) ->
            BoardNumberRail.keepAttachedGlyphs(mask, window)?.let { window.slot to it }
        }
        val attachedGlyphs = attachedMasks.mapNotNull { (slot, mask) -> wireGlyph(slot, mask) }
        val attachedReadings = recognizeWire(attachedGlyphs)
        val attached = BoardNumberOrientationFinder.resolve(
            model, sectors, mapOf(BoardNumberLayout.RADIAL to attachedReadings), toBuffer,
        )
        if (attached.state == BoardOrientationState.SUPPORTED) {
            return attached.withWireRail(BoardNumberRailEvidence(
                attached.state, rail, glyphs.size, wireReadings, attachedGlyphs.size, attachedReadings,
            ))
        }
        val splitMasks = attachedMasks.mapNotNull { (slot, mask) ->
            BoardNumberGlyphs.splitDigits(mask)?.let { slot to it }
        }
        val splitReadings = splitMasks.mapNotNull { (slot, masks) -> recognizeSplitNumber(slot, masks) }
        val split = BoardNumberOrientationFinder.resolve(
            model, sectors, mapOf(BoardNumberLayout.RADIAL to splitReadings), toBuffer,
        )
        val evidence = BoardNumberRailEvidence(
            if (split.state == BoardOrientationState.SUPPORTED) split.state else wire.state,
            rail, glyphs.size, wireReadings, attachedGlyphs.size, attachedReadings,
            splitMasks.size, splitReadings,
        )
        return (if (split.state == BoardOrientationState.SUPPORTED) split else printed).withWireRail(evidence)
    }

    private fun logWireRanks(
        radial: List<ByteArray?>, rail: List<BoardNumberRailWindow>, pass: String,
        diagnostic: (String) -> Unit,
    ) {
        for (window in rail) {
            val pixels = BoardNumberRail.keepInside(checkNotNull(radial[window.slot]), window)
            for (contrastPercent in listOf(50, 60)) {
                val mask = numberMask(pixels, wire = true, wireContrastPercent = contrastPercent) ?: continue
                val attached = BoardNumberRail.keepAttachedGlyphs(mask, window) ?: continue
                val (_, shapes) = wireGlyph(window.slot, attached) ?: continue
                val values = rankWire(shapes).joinToString(",") { (number, score) -> "$number:$score" }
                diagnostic("wire rank pass=$pass threshold=$contrastPercent slot=${window.slot} scores=$values")
            }
        }
    }

    private fun wireGlyph(slot: Int, mask: BooleanArray): Pair<Int, List<WireShape>>? {
        val upright = shape(mask, BoardNumberWindows.SIDE, BoardNumberWindows.SIDE) ?: return null
        val rotated = shape(mask.reversedArray(), BoardNumberWindows.SIDE, BoardNumberWindows.SIDE)
        return slot to listOfNotNull(upright, rotated).map(::wireShape)
    }

    private fun recognizeWire(glyphs: List<Pair<Int, List<WireShape>>>): List<BoardNumberReading> =
        glyphs.mapNotNull { (slot, shapes) ->
            accept(slot, rankWire(shapes), .66, .065)
        }

    private fun rankWire(shapes: List<WireShape>): List<Pair<Int, Double>> =
        wholeNumberWireTemplates.map { (number, candidates) ->
            number to shapes.maxOf { observed -> candidates.maxOf { wireSimilarity(observed, it) } }
        }.sortedByDescending { it.second }

    private fun recognizeSplitNumber(slot: Int, masks: Pair<BooleanArray, BooleanArray>): BoardNumberReading? {
        fun read(left: BooleanArray, right: BooleanArray): BoardNumberReading? {
            val tens = recognizeDigit(left) ?: return null
            val ones = recognizeDigit(right) ?: return null
            val number = tens.value * 10 + ones.value
            if (number !in 10..20) return null
            return BoardNumberReading(slot, number, min(tens.similarity, ones.similarity), min(tens.margin, ones.margin))
        }
        val (left, right) = masks
        val upright = read(left, right)
        val inverted = read(right.reversedArray(), left.reversedArray())
        if (upright != null && inverted != null && upright.number != inverted.number) return null
        return listOfNotNull(upright, inverted).maxByOrNull { it.similarity }
    }

    private fun recognizeDigit(mask: BooleanArray): DigitMatch? {
        val glyph = shape(mask, BoardNumberWindows.SIDE, BoardNumberWindows.SIDE) ?: return null
        val observed = wireShape(glyph)
        val ranked = digitWireTemplates.map { (digit, shapes) ->
            digit to shapes.maxOf { wireSimilarity(observed, it) }
        }.sortedByDescending { it.second }
        val (digit, confidence) = ranked.first()
        val margin = confidence - ranked[1].second
        return if (confidence >= .70 && margin >= .065) DigitMatch(digit, confidence, margin) else null
    }

    private fun recognize(slot: Int, pixels: ByteArray): BoardNumberReading? {
        val mask = numberMask(pixels, wire = false) ?: return null
        val observed = shape(mask, BoardNumberWindows.SIDE, BoardNumberWindows.SIDE) ?: return null
        val ranking = templates.map { (number, shapes) -> number to shapes.maxOf { similarity(observed, it) } }
            .sortedByDescending { it.second }
        return accept(slot, ranking, .68, .055)
    }

    private fun accept(slot: Int, ranking: List<Pair<Int, Double>>, minimum: Double, minimumMargin: Double): BoardNumberReading? {
        val (number, best) = ranking[0]
        val margin = best - ranking[1].second
        return if (best >= minimum && margin >= minimumMargin) BoardNumberReading(slot, number, best, margin) else null
    }

    private fun numberMask(pixels: ByteArray, wire: Boolean, wireContrastPercent: Int = 50): BooleanArray? {
        val histogram = IntArray(256)
        for (pixel in pixels) histogram[pixel.toInt() and 255]++
        val dark = intensityAtRank(histogram, pixels.size * 3 / 10)
        val bright = intensityAtRank(histogram, pixels.size * (if (wire) 98 else 96) / 100)
        val contrast = bright - dark
        if (contrast < if (wire) 34 else 45) return null
        val threshold = dark + if (wire) max(27, contrast * wireContrastPercent / 100) else max(40, contrast * 6 / 10)
        return BoardNumberGlyphs.keepUnclipped(BooleanArray(pixels.size) { (pixels[it].toInt() and 255) >= threshold })
    }

    private fun intensityAtRank(histogram: IntArray, rank: Int): Int {
        var count = 0
        for (intensity in histogram.indices) {
            count += histogram[intensity]
            if (count > rank) return intensity
        }
        error("Intensity rank exceeds the number of pixels")
    }

    private fun shape(mask: BooleanArray, width: Int, height: Int): Shape? {
        var left = width
        var right = -1
        var top = height
        var bottom = -1
        for (i in mask.indices) {
            if (!mask[i]) continue
            val x = i % width
            val y = i / width
            left = min(left, x)
            right = max(right, x)
            top = min(top, y)
            bottom = max(bottom, y)
        }
        val boxWidth = right - left + 1
        val boxHeight = bottom - top + 1
        if (boxWidth < 2 || boxHeight < 9 || boxHeight >= height - 1) return null
        val inkBits = LongArray((GLYPH_WIDTH * GLYPH_HEIGHT + 63) / 64)
        var ink = 0
        for (row in 0 until GLYPH_HEIGHT) {
            val y = top + ((row + .5) * boxHeight / GLYPH_HEIGHT).toInt()
            for (col in 0 until GLYPH_WIDTH) {
                val x = left + ((col + .5) * boxWidth / GLYPH_WIDTH).toInt()
                if (mask[y * width + x]) {
                    val bit = row * GLYPH_WIDTH + col
                    inkBits[bit / 64] = inkBits[bit / 64] or (1L shl (bit % 64))
                    ink++
                }
            }
        }
        return Shape(inkBits, ink, boxWidth.toDouble() / boxHeight)
    }

    private fun similarity(a: Shape, b: Shape): Double {
        val overlap = a.inkBits.indices.sumOf { (a.inkBits[it] and b.inkBits[it]).countOneBits() }
        return 2.0 * overlap / (a.ink + b.ink) - .20 * abs(ln(a.aspect / b.aspect))
    }

    private fun wireShape(shape: Shape): WireShape {
        val expanded = LongArray(shape.inkBits.size)
        for (i in 0 until GLYPH_WIDTH * GLYPH_HEIGHT) {
            if ((shape.inkBits[i / 64] and (1L shl (i % 64))) == 0L) continue
            val x = i % GLYPH_WIDTH
            val y = i / GLYPH_WIDTH
            for (row in max(0, y - 1)..min(GLYPH_HEIGHT - 1, y + 1)) {
                for (col in max(0, x - 1)..min(GLYPH_WIDTH - 1, x + 1)) {
                    val bit = row * GLYPH_WIDTH + col
                    expanded[bit / 64] = expanded[bit / 64] or (1L shl (bit % 64))
                }
            }
        }
        return WireShape(shape, expanded)
    }

    private fun wireSimilarity(a: WireShape, b: WireShape): Double {
        val nearbyInk = a.expandedInk.indices.sumOf { index ->
            (a.expandedInk[index] and b.shape.inkBits[index]).countOneBits() +
                (b.expandedInk[index] and a.shape.inkBits[index]).countOneBits()
        }
        val nearby = nearbyInk.toDouble() / (a.shape.ink + b.shape.ink)
        return .25 * similarity(a.shape, b.shape) + .75 * nearby - .16 * abs(ln(a.shape.aspect / b.shape.aspect))
    }

    private fun loadWireTemplates(
        fonts: List<Int> = listOf(Imgproc.FONT_HERSHEY_SIMPLEX, Imgproc.FONT_HERSHEY_PLAIN),
    ): Map<Int, List<WireShape>> {
        val width = 96
        val height = 56
        val image = Mat(height, width, CvType.CV_8UC1)
        val pixels = ByteArray(width * height)
        try {
            return (0..20).associateWith { number ->
                fonts.flatMap { font ->
                    (1..2).map { thickness ->
                        image.setTo(Scalar(0.0))
                        val scale = Imgproc.getFontScaleFromHeight(font, 32, thickness)
                        Imgproc.putText(image, number.toString(), Point(4.0, 44.0), font, scale, Scalar(255.0), thickness)
                        check(image.get(0, 0, pixels) == pixels.size)
                        wireShape(checkNotNull(shape(BooleanArray(pixels.size) { pixels[it] != 0.toByte() }, width, height)))
                    }
                }
            }
        } finally {
            image.release()
        }
    }

    private fun loadTemplates(): Map<Int, List<Shape>> {
        val typefaces = listOf(
            Typeface.create("sans-serif", Typeface.BOLD),
            Typeface.create("sans-serif", Typeface.NORMAL),
            Typeface.create("sans-serif-condensed", Typeface.BOLD),
            Typeface.create("sans-serif-condensed", Typeface.NORMAL),
        )
        val width = 72
        val height = 56
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 42f }
        val pixels = IntArray(width * height)
        try {
            return (1..20).associateWith { number ->
                typefaces.map { font ->
                    bitmap.eraseColor(Color.BLACK)
                    paint.typeface = font
                    canvas.drawText(number.toString(), 5f, 46f, paint)
                    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
                    checkNotNull(shape(BooleanArray(pixels.size) { Color.red(pixels[it]) >= 128 }, width, height))
                }
            }
        } finally {
            bitmap.recycle()
        }
    }
}
