package de.dartvision.neo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.dartvision.neo.domain.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.UUID

/** Public CC-BY-2.0 development references. No CameraX IDs or physical-camera claims. */
@RunWith(AndroidJUnit4::class)
class BoardReferenceDeviceTest {
    private val instrumentation=InstrumentationRegistry.getInstrumentation()
    private fun hash(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)}
    private fun asset(path:String)=instrumentation.context.assets.open(path).use{it.readBytes()}
    @Test fun licensedExternalJpegIsDecodedAndAnalyzedWithoutInventingAFrame(){
        analyzeLicensedReference("reference-photos/flickr-3202965544","e8f542abd8801f527346d8cb83aea1157f457b26fb8205ee7fa0dc725c22e4ef")
    }
    @Test fun licensedPartialElectronicReferenceIsDecodedWithUnknownProfileAndNoScoring(){
        analyzeLicensedReference("reference-photos/flickr-400463556","5126272e836b5229ff6834e432367811814296c68274bad6a518bb05e884dab2")
    }
    @Test fun licensedReferenceWithVisibleWireGridIsAnalyzedWithoutScoring() {
        val result = analyzeLicensedReference(
            "reference-photos/flickr-5144219908",
            "473683e8e9864c0c61b69a6e4bbad7532b1622cc3142bdad16df8e5817358b7e",
        )
        val candidate = result.candidate!!
        assertEquals(BoardCandidateMethod.RADIAL_STRUCTURE, candidate.method)
        assertEquals(RingPairState.POLAR_MISMATCH, candidate.ringPair?.state)
        assertEquals(2, candidate.measuredRings.size)
        assertEquals(setOf(ColorBandPosition.INNER, ColorBandPosition.OUTER), candidate.colorBands.map { it.position }.toSet())
        candidate.colorBands.forEach { recovered ->
            assertEquals(ColorBandProposalSource.RADIAL_STRUCTURE, recovered.proposalSource)
            assertEquals("RAW_HSV_MASK_TRANSITIONS", recovered.measurementSource)
            assertTrue(recovered.inside.checkRayCount >= 18)
            assertTrue(recovered.outside.checkRayCount >= 18)
        }
        val geometry = candidate.colorBandGeometry!!
        val projection = geometry.projection!!
        assertEquals(RingPairState.CONSISTENT_UNORIENTED, projection.state)
        assertEquals(4, projection.relativeRadii.size)
        val sectors = geometry.sectorEvidence!!
        assertEquals(RectifiedSectorState.ALL_TWENTY_SUPPORTED, sectors.state)
        assertEquals((0 until 20).toList(), sectors.boundaries.map { it.slot })
        assertEquals(true, sectors.alternatingContrast)
        assertTrue(sectors.maxGapDeviationDegrees!! <= 5.0)
        val rail = geometry.numberOrientation?.wireRail
        assertNotNull("A separate outer rail should be measured on the wire reference", rail)
        assertTrue(rail!!.windows.size >= 18)
        assertTrue(rail.glyphWindows >= 12)
        candidate.measuredRings.forEach { edge ->
            val luma = edge.lumaRidge!!
            assertEquals(320, luma.analysisResolution.bright.sampleWidth)
            assertEquals(1024, luma.higherResolution!!.bright.sampleWidth)
            assertEquals(1013, luma.higherResolution!!.dark.sampleHeight)
        }
        val outer = candidate.measuredRings.last()
        val refinement = outer.lumaRidge!!.brightRefinement!!
        assertEquals(1024, refinement.sampleWidth)
        assertEquals(1013, refinement.sampleHeight)
        assertEquals(72, outer.brightRefinedOutline.size)
        assertTrue(refinement.heldOutRayCount >= 18)
        assertTrue(refinement.baselineMedianAnalysisPixels - refinement.refinedMedianAnalysisPixels >= .25)
        assertTrue(refinement.refinedP95AnalysisPixels <= refinement.baselineP95AnalysisPixels)
        assertEquals("UNKNOWN", candidate.profileId)
        assertFalse(candidate.scoringReady)
        assertNull(result.calibration)
    }

    @Test fun wireGridColorBandsAndSectorsSurviveASmallerFootprintInTheSameImageSize() {
        val bytes = asset("reference-photos/flickr-5144219908/original.jpg")
        val sourceSha = hash(bytes)
        assertEquals("473683e8e9864c0c61b69a6e4bbad7532b1622cc3142bdad16df8e5817358b7e", sourceSha)
        val source = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)!!
        val width = source.width
        val height = source.height
        val rendered = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            Canvas(rendered).apply {
                drawColor(Color.GRAY)
                drawBitmap(source, null, RectF(.10f * width, .10f * height, .90f * width, .90f * height), Paint(Paint.FILTER_BITMAP_FLAG))
            }
            val geometry = FrameGeometry(width, height, FrameCrop(0, 0, width, height), 0)
            val observation = BoardCandidateDetector { android.util.Log.i("NeoReferenceDiagnostics", it) }.detect(rendered, geometry)
            val candidate = observation.candidate
            val bands = candidate?.colorBands.orEmpty()
            val checks = bands.joinToString(",") { "${it.position}:${it.inside.checkRayCount}/${it.outside.checkRayCount}" }
            val sectors = candidate?.colorBandGeometry?.sectorEvidence
            android.util.Log.i("NeoReferenceTest", "scaleProbe sourceSha=$sourceSha transform=centered-0.8 state=${observation.state} method=${candidate?.method} checks=$checks projection=${candidate?.colorBandGeometry?.projection?.state} sectors=${sectors?.state} measuredDirections=${sectors?.boundaries?.size} initialDirections=${sectors?.initialLineSupportedDirections} additionalLines=${sectors?.additionalLineCount} lineDirections=${sectors?.lineSupportedDirections} maxGapDeviation=${sectors?.maxGapDeviationDegrees}")
            assertNotNull(candidate)
            assertEquals(setOf(ColorBandPosition.INNER, ColorBandPosition.OUTER), bands.map { it.position }.toSet())
            assertTrue(bands.all { it.inside.checkRayCount >= 18 && it.outside.checkRayCount >= 18 })
            assertEquals("UNKNOWN", candidate!!.profileId)
            assertEquals(RingPairState.CONSISTENT_UNORIENTED, candidate.colorBandGeometry?.projection?.state)
            assertEquals(RectifiedSectorState.ALL_TWENTY_SUPPORTED, sectors?.state)
            assertEquals(20, sectors!!.boundaries.size)
            assertTrue(sectors.initialLineSupportedDirections < 12 && sectors.additionalLineCount > 0)
            assertTrue(sectors.lineSupportedDirections >= 12)
            assertFalse(candidate.scoringReady)
        } finally {
            rendered.recycle()
            source.recycle()
        }
    }
    @Test fun licensedFullyVisibleReferenceIsDecodedAndAnalyzed(){
        val result = analyzeLicensedReference(
            "reference-photos/flickr-1502289625",
            "74a22d82e6db129640c2998d36dbf86857845a8aab160881bbe7ffa0c28cf14c",
            profileBandRuntime = true,
        )
        val candidate = result.candidate!!
        assertEquals(BoardCandidateMethod.COLOR_ANNULI, candidate.method)
        assertEquals(setOf(ColorBandPosition.INNER, ColorBandPosition.OUTER), candidate.colorBands.map { it.position }.toSet())
        val geometry = candidate.colorBandGeometry!!
        assertEquals("RADIAL_LINE_CONSENSUS", geometry.centerSource)
        assertEquals(1, geometry.eligibleLineCenters)
        assertNotNull(geometry.projectiveCenter)
        val projection = geometry.projection!!
        assertEquals(RingPairState.CONSISTENT_UNORIENTED, projection.state)
        assertEquals(4, projection.relativeRadii.size)
        assertTrue(projection.relativeRadii.zipWithNext().all { (inner, outer) -> inner < outer })
        assertNotNull(geometry.sectorEvidence)
        val orientation = geometry.numberOrientation!!
        assertEquals("Readings: ${orientation.readings}", BoardOrientationState.SUPPORTED, orientation.state)
        assertTrue(orientation.agreeingSlots.size >= 5)
        val d20 = orientation.d20CenterInBuffer!!
        assertTrue(d20.x in 350.0..425.0 && d20.y in 280.0..335.0)
        val roles = geometry.ringRoles!!
        assertEquals(RingBandColorState.MATCHED_ALTERNATING, roles.bandState)
        assertEquals(BoardRingHue.RED, roles.sectorColors[orientation.d20Slot!!].innerBand)
        assertEquals(BoardRingHue.RED, roles.sectorColors[orientation.d20Slot!!].outerBand)
        val bull = roles.bull
        assertNotNull("The smaller Bull needs enough validated source-resolution color samples", bull)
        assertEquals(BullColorSource.REFINED_CROP, bull!!.source)
        assertTrue(bull.innerRadius in .025.. .065 && bull.outerRadius in .065.. .125)
        val calibration = result.calibration!!
        assertEquals(ImagePointVerdict.Located(Hit.BULLSEYE), calibration.inspect(FramePoint(372.0, 540.0), 1.0))
        assertEquals(ImagePointVerdict.Located(Hit.triple(20)), calibration.inspect(FramePoint(380.0, 394.0), 1.0))
        assertEquals(ImagePointVerdict.Located(Hit.double(20)), calibration.inspect(FramePoint(384.0, 304.0), 1.0))
        assertEquals(ImagePointVerdict.NearRingEdge, calibration.inspect(d20, 0.0))
        assertEquals(ImagePointVerdict.OutsideBoard, calibration.inspect(FramePoint(300.0, 150.0), 1.0))
        verifyLiveGridWithRepeatedReference(result)
        verifyLumaChangesOnModifiedReference(result)
        assertEquals(4, geometry.lumaRidges.size)
        geometry.lumaRidges.forEach { ridge ->
            val source = ridge.higherResolution!!
            for (value in listOf(ridge.analysisResolution.bright, ridge.analysisResolution.dark)) {
                assertEquals(240, value.sampleWidth)
                assertEquals(320, value.sampleHeight)
            }
            for (value in listOf(source.bright, source.dark)) {
                assertEquals(768, value.sampleWidth)
                assertEquals(1024, value.sampleHeight)
            }
        }
        for (band in candidate.colorBands) {
            assertEquals("RAW_HSV_MASK_TRANSITIONS", band.measurementSource)
            for (edge in listOf(band.inside, band.outside)) {
                assertTrue(edge.checkRayCount >= 18)
                assertEquals("UNKNOWN", edge.ringIdentity)
                assertEquals(72, edge.outline.size)
            }
        }
    }

    private fun verifyLiveGridWithRepeatedReference(reference: BoardImageObservation) {
        val geometry = reference.geometry
        val calibration = reference.calibration!!
        val tracker = LiveCalibrationTracker()
        val identity = listOf(1.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0)
        fun frame(id: Long, generation: Long): FramePacket {
            val projection = PreviewProjection.fromSensorMatrices(
                identity, identity, geometry, geometry.width, geometry.height, generation,
            )
            return FramePacket("reference-test-sequence", id * 250_000_000, id, generation, geometry, 1.0, projection)
        }
        assertNull(tracker.observe(frame(1, 1), calibration))
        assertNull(tracker.observe(frame(2, 1), calibration))
        val confirmedFrame = frame(3, 1)
        val stable = tracker.observe(confirmedFrame, calibration)!!
        val sample = stable.image.gridInBuffer!!.first()[6]
        val image = Bitmap.createBitmap(geometry.width, geometry.height, Bitmap.Config.ARGB_8888)
        try {
            instrumentation.runOnMainSync {
                val overlay = GuideOverlay(instrumentation.targetContext)
                overlay.layout(0, 0, geometry.width, geometry.height)
                val canvas = Canvas(image)
                fun greenAtGrid(): Int {
                    image.eraseColor(Color.BLACK)
                    overlay.draw(canvas)
                    val x = sample.x.toInt()
                    val y = sample.y.toInt()
                    return (-2..2).sumOf { dy ->
                        (-2..2).count { dx ->
                            val pixel = image.getPixel(x + dx, y + dy)
                            Color.green(pixel) > 70 && Color.green(pixel) > Color.red(pixel) * 2
                        }
                    }
                }
                val observation = BoardObservation(confirmedFrame, reference.state, reference.candidates)
                overlay.showObservation(observation)
                val withoutGrid = greenAtGrid()
                overlay.showObservation(observation, stable)
                assertTrue(greenAtGrid() > withoutGrid)
                val changed = frame(4, 2)
                assertNull(tracker.observe(changed, calibration))
                overlay.showObservation(BoardObservation(changed, reference.state, reference.candidates), stable)
                assertEquals(withoutGrid, greenAtGrid())
            }
        } finally {
            image.recycle()
        }
    }
    private fun verifyLumaChangesOnModifiedReference(reference: BoardImageObservation) {
        val geometry = reference.geometry
        val calibration = reference.calibration!!
        val jpeg = asset("reference-photos/flickr-1502289625/original.jpg")
        val decoded = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)!!
        val luma = try {
            assertEquals(geometry.width, decoded.width)
            assertEquals(geometry.height, decoded.height)
            val pixels = IntArray(decoded.width * decoded.height)
            decoded.getPixels(pixels, 0, decoded.width, 0, 0, decoded.width, decoded.height)
            ByteArray(pixels.size) { i ->
                val p = pixels[i]
                ((77 * Color.red(p) + 150 * Color.green(p) + 29 * Color.blue(p)) / 256).toByte()
            }
        } finally {
            decoded.recycle()
        }
        val altered = luma.copyOf()
        for (y in 445..482) {
            for (x in 366..378) {
                val i = y * geometry.width + x
                altered[i] = (altered[i].toInt() xor 128).toByte()
            }
        }
        val tracker = LiveCalibrationTracker()
        fun frame(id: Long, generation: Long = 1) =
            FramePacket("reference-test-sequence", id * 250_000_000, id, generation, geometry, 1.0)
        tracker.observe(frame(1), calibration)
        tracker.observe(frame(2), calibration)
        var stable = tracker.observe(frame(3), calibration)!!
        val sampler = BoardLumaSampler.create(stable.image)!!
        val detector = BoardImageChangeTracker()
        fun state(id: Long, source: ByteArray): BoardImageChangeObservation {
            val next = frame(id)
            val sample = sampler.read(ByteBuffer.wrap(source), geometry.width, 1, stable, next)!!
            stable = tracker.observe(next, calibration)!!
            return detector.observe(sample)!!
        }
        assertEquals(BoardImageChangeState.BASELINE, state(4, luma).state)
        assertEquals(BoardImageChangeState.TRANSIENT, state(5, altered).state)
        val retained = state(6, altered)
        assertEquals(BoardImageChangeState.PERSISTENT, retained.state)
        assertEquals(1, retained.regions.size)
        assertEquals(BoardImageChangeState.TRANSIENT, state(7, luma).state)
        assertEquals(BoardImageChangeState.RETURNED_TO_REFERENCE, state(8, luma).state)
        assertNull(sampler.read(ByteBuffer.wrap(altered), geometry.width, 1, stable, frame(9, 2)))
    }

    private fun edgeJson(edge: RingEdgeEvidence) = JSONObject()
        .put("ring_identity", edge.ringIdentity)
        .put("analysis_width", edge.analysisWidth)
        .put("analysis_height", edge.analysisHeight)
        .put("fit_rays", edge.fitRayCount)
        .put("check_supported_rays", edge.checkRayCount)
        .put("check_total_rays", edge.totalCheckRays)
        .put("check_median_normal_residual_analysis_px", edge.checkMedianNormalResidualAnalysisPixels)
        .put("check_p95_normal_residual_analysis_px", edge.checkP95NormalResidualAnalysisPixels)
        .put("outline", JSONArray(edge.outline.map { JSONArray(listOf(it.x, it.y)) }))
        .also { json ->
            edge.lumaRidge?.let { luma ->
                json.put("bright_luma_ridge", ridgeJson(luma) { it.bright })
                    .put("dark_luma_ridge", ridgeJson(luma) { it.dark })
                luma.brightRefinement?.let { fit ->
                    json.put("bright_luma_refinement", JSONObject()
                        .put("sample_width", fit.sampleWidth).put("sample_height", fit.sampleHeight)
                        .put("fit_rays", fit.fitRayCount).put("held_out_measured_rays", fit.heldOutRayCount)
                        .put("held_out_inliers", fit.heldOutInlierCount)
                        .put("baseline_median_normal_residual_analysis_px", fit.baselineMedianAnalysisPixels)
                        .put("baseline_p95_normal_residual_analysis_px", fit.baselineP95AnalysisPixels)
                        .put("refined_median_normal_residual_analysis_px", fit.refinedMedianAnalysisPixels)
                        .put("refined_p95_normal_residual_analysis_px", fit.refinedP95AnalysisPixels)
                        .put("outline", JSONArray(edge.brightRefinedOutline.map { JSONArray(listOf(it.x, it.y)) })))
                }
            }
        }

    private fun ridgeJson(ridge: RingLumaRidgeEvidence) = JSONObject()
        .put("width", ridge.sampleWidth).put("height", ridge.sampleHeight)
        .put("sampled_rays", ridge.sampledRays).put("supported_rays", ridge.supportedRays)
        .put("minimum_quadrant_support", ridge.minimumQuadrantSupport).put("distributed", ridge.distributed)
        .put("median_contrast_luma_levels", ridge.medianContrast)
        .put("median_normal_offset_analysis_px", ridge.medianNormalOffsetAnalysisPixels)

    private fun ridgeJson(
        comparisons: List<RingLumaRidgeComparison>,
        select: (RingLumaProfileEvidence) -> RingLumaRidgeEvidence,
    ) = JSONArray(comparisons.map { ridgeJson(it, select) })

    private fun ridgeJson(
        comparison: RingLumaRidgeComparison,
        select: (RingLumaProfileEvidence) -> RingLumaRidgeEvidence,
    ) = JSONObject().put("analysis_resolution", ridgeJson(select(comparison.analysisResolution)))
        .put("higher_resolution", comparison.higherResolution?.let { ridgeJson(select(it)) } ?: JSONObject.NULL)

    private fun sectorJson(sectors: RectifiedSectorEvidence) = JSONObject()
        .put("state", sectors.state.name)
        .put("initial_line_supported_directions", sectors.initialLineSupportedDirections)
        .put("additional_line_count", sectors.additionalLineCount)
        .put("line_supported_directions", sectors.lineSupportedDirections)
        .put("phase_radians_in_unoriented_ring_plane", sectors.phaseRadians)
        .put("max_gap_deviation_from_18_degrees", sectors.maxGapDeviationDegrees)
        .put("alternating_contrast", sectors.alternatingContrast)
        .put("boundaries", JSONArray(sectors.boundaries.map { edge ->
            JSONObject().put("slot", edge.slot).put("angle_radians", edge.angleRadians)
                .put("near_far_difference_degrees", edge.nearFarDifferenceDegrees)
                .put("contrast_rises_clockwise", edge.contrastRisesClockwise)
        }))

    private fun orientationJson(orientation: BoardNumberOrientation) = JSONObject()
        .put("state", orientation.state.name)
        .put("d20_slot", orientation.d20Slot)
        .put("d20_outer_edge_center", orientation.d20CenterInBuffer?.let { JSONArray(listOf(it.x, it.y)) })
        .put("layout", orientation.layout?.name)
        .put("agreeing_slots", JSONArray(orientation.agreeingSlots))
        .put("wire_rail", orientation.wireRail?.let { rail ->
            JSONObject().put("state", rail.state.name)
                .put("glyph_windows", rail.glyphWindows)
                .put("windows", JSONArray(rail.windows.map { window ->
                    JSONObject().put("slot", window.slot).put("middle_row", window.middleRow)
                        .put("slope", window.slope).put("fit_columns", window.fitColumns)
                        .put("check_columns", window.checkColumns)
                }))
                .put("readings", JSONArray(rail.readings.map(::readingJson)))
                .put("attached_glyph_windows", rail.attachedGlyphWindows)
                .put("attached_readings", JSONArray(rail.attachedReadings.map(::readingJson)))
                .put("split_glyph_windows", rail.splitGlyphWindows)
                .put("split_readings", JSONArray(rail.splitReadings.map(::readingJson)))
        })
        .put("readings", JSONObject().also { rows ->
            orientation.readings.forEach { (layout, values) ->
                rows.put(layout.name, JSONArray(values.map(::readingJson)))
            }
        })

    private fun readingJson(value: BoardNumberReading) = JSONObject()
        .put("slot", value.slot).put("number", value.number)
        .put("similarity", value.similarity).put("margin", value.margin)

    private fun ringRoleJson(roles: BoardRingRoleEvidence) = JSONObject()
        .put("band_state", roles.bandState.name)
        .put("matched_sectors", roles.matchedSectors)
        .put("conflicting_sectors", roles.conflictingSectors)
        .put("sector_colors", JSONArray(roles.sectorColors.map { c ->
            JSONObject().put("slot", c.slot).put("inner_band", c.innerBand.name).put("outer_band", c.outerBand.name)
        }))
        .put("bull_color_radii", roles.bull?.let { bull ->
            JSONObject().put("inner_radius", bull.innerRadius).put("outer_radius", bull.outerRadius)
                .put("source", bull.source.name).put("sample_width", bull.sampleWidth).put("sample_height", bull.sampleHeight)
                .put("fit_rays", bull.fitRays).put("check_rays", bull.checkRays)
                .put("check_median_radial_error", bull.checkMedianError).put("check_p95_radial_error", bull.checkP95Error)
        })

    private fun analyzeLicensedReference(base:String,expectedImageSha:String,profileBandRuntime:Boolean=false): BoardImageObservation {
        val metadata=asset("$base/manifest.json");val m=JSONObject(String(metadata))
        val bytes=asset("$base/original.jpg")
        assertEquals(2,m.getInt("schema"));assertEquals("external-board-reference",m.getString("kind"))
        assertEquals("external-reference-photo",m.getString("source_kind"))
        assertEquals("none-published-rendition-jpeg",m.getString("pixel_transform"))
        assertEquals(expectedImageSha,hash(bytes))
        assertEquals(m.getString("image_sha256"),hash(bytes))
        assertEquals(m.getString("source_evidence_sha256"),hash(asset("$base/source-evidence.json")))
        assertEquals(m.getString("attribution_sha256"),hash(asset("$base/ATTRIBUTION.md")))
        assertFalse(m.getBoolean("training_permitted"));assertFalse(m.getBoolean("physical_validation_proof"))
        val options=BitmapFactory.Options().apply{inScaled=false;inPreferredConfig=Bitmap.Config.ARGB_8888}
        val bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.size,options)
        assertNotNull("Actual Android JPEG decode required",bitmap)
        try {
            assertEquals(m.getInt("width"),bitmap!!.width);assertEquals(m.getInt("height"),bitmap.height)
            // A stored-image coordinate space, without a fictional camera/timestamp/frame/generation.
            val geometry=FrameGeometry(bitmap.width,bitmap.height,FrameCrop(0,0,bitmap.width,bitmap.height),0)
            val start=android.os.SystemClock.elapsedRealtimeNanos()
            val observation=BoardCandidateDetector{android.util.Log.i("NeoReferenceDiagnostics",it)}.detect(bitmap,geometry)
            val elapsed=(android.os.SystemClock.elapsedRealtimeNanos()-start)/1_000_000.0
            assertNotEquals(BoardCandidateState.ENGINE_UNAVAILABLE,observation.state)
            observation.candidates.forEach{assertFalse(it.scoringReady);assertFalse(it.orientationKnown);assertEquals("UNKNOWN",it.profileId)}
            val candidates=JSONArray()
            observation.candidates.forEach{c->val row=JSONObject().put("profile_id",c.profileId)
                .put("method",c.method.name)
                .put("orientation_known",false).put("scoring_ready",false)
                .put("outline",JSONArray(c.outline.map{JSONArray(listOf(it.x,it.y))}))
                .put("ring_edges", JSONArray(c.measuredRings.map(::edgeJson)))
                .put("color_bands", JSONArray(c.colorBands.map { band ->
                    JSONObject()
                        .put("position", band.position.name)
                        .put("measurement_source", band.measurementSource)
                        .put("proposal_source", band.proposalSource.name)
                        .put("inside_edge", edgeJson(band.inside))
                        .put("outside_edge", edgeJson(band.outside))
                }))
                c.colorBandGeometry?.let { geometry ->
                    val center = geometry.projectiveCenter
                    val projection = geometry.projection
                    row.put("color_band_geometry", JSONObject()
                        .put("eligible_line_centers", geometry.eligibleLineCenters)
                        .put("center_source", geometry.centerSource)
                        .put("projective_center", center?.let { JSONArray(listOf(it.x, it.y)) } ?: JSONObject.NULL)
                        .put("state", projection?.state?.name ?: if (geometry.eligibleLineCenters == 0) "CENTER_UNAVAILABLE" else "CENTER_AMBIGUOUS")
                        .put("relative_unknown_edge_radii", JSONArray(projection?.relativeRadii ?: emptyList<Double>()))
                        .put("max_normalized_model_radial_error", projection?.maxNormalizedRadialError)
                        .put("minimum_projective_denominator", projection?.minimumDenominator)
                        .put("minimum_denominator_scope", "CONTINUOUS_FITTED_ELLIPSES")
                        .put("model_radial_error_scope", "72_SAMPLES_PER_ELLIPSE")
                        .put("bright_luma_ridges_inside_to_outside", ridgeJson(geometry.lumaRidges) { it.bright })
                        .put("dark_luma_ridges_inside_to_outside", ridgeJson(geometry.lumaRidges) { it.dark })
                        .put("rectified_sectors", geometry.sectorEvidence?.let(::sectorJson))
                        .put("number_orientation", geometry.numberOrientation?.let(::orientationJson))
                        .put("ring_roles", geometry.ringRoles?.let(::ringRoleJson)))
                }
                c.ringPair?.let{pair->row.put("ring_pair",JSONObject().put("state",pair.state.name)
                    .put("center_source",pair.centerSource).put("projective_center",JSONArray(listOf(pair.projectiveCenter.x,pair.projectiveCenter.y)))
                    .put("normalized_polar_mismatch",pair.normalizedPolarMismatch).put("normalized_metric_mismatch",pair.normalizedMetricMismatch)
                    .put("relative_unknown_ring_radius_ratio",pair.radiusRatio).put("max_normalized_model_radial_error",pair.maxNormalizedRadialError)
                    .put("minimum_projective_denominator",pair.minimumDenominator)
                    .put("minimum_denominator_scope","CONTINUOUS_FITTED_ELLIPSES")
                    .put("model_radial_error_scope","72_SAMPLES_PER_ELLIPSE"))}
                candidates.put(row)
            }
            val report=JSONObject().put("kind","external-board-reference-analysis").put("result","ANALYZED")
                .put("reference_id",m.getString("reference_id")).put("image_sha256",hash(bytes)).put("manifest_sha256",hash(metadata))
                .put("publisher_photo_id",m.getJSONObject("source").getString("photo_id"))
                .put("source_kind","external-reference-photo").put("execution_environment","android-emulator")
                .put("predictor_id",BoardCandidateDetector.PREDICTOR_ID).put("state",observation.state.name)
                .put("coordinate_space","jpeg-storage-edge-unrotated").put("width",bitmap.width).put("height",bitmap.height)
                .put("candidates",candidates).put("landmarks",JSONArray()).put("elapsed_ms",elapsed)
                .put("annotation_review","UNLABELLED").put("physical_validation_proof",false)
                .put("calibration_verified",false).put("scoring_validated",false)
            observation.calibration?.let { calibration ->
                val p = calibration.profile
                val center = calibration.toBuffer(BoardPt(0.0, 0.0))!!
                report.put("image_calibration_proposal", JSONObject()
                    .put("d20_slot", calibration.d20Slot)
                    .put("center_in_buffer", JSONArray(listOf(center.x, center.y)))
                    .put("working_radii", JSONArray(listOf(p.bullInner, p.bullOuter, p.tripleInner, p.tripleOuter, p.doubleInner, p.doubleOuter)))
                    .put("ring_margin", calibration.ringMargin).put("bull_margin", calibration.bullMargin))
            }
            if (profileBandRuntime) report.put("band_runtime_profile", measureColorBandRuntime(bitmap, geometry))
            val windows = exportReferenceNumberWindows(bitmap, observation, report.getString("publisher_photo_id"))
            if (windows != null) report.put("number_windows", windows)
            val file=File(instrumentation.targetContext.cacheDir,"board-reference-analysis-${UUID.randomUUID()}.json")
            file.writeText(report.toString(2))
            android.util.Log.i("NeoReferenceTest","analysisFile=${file.name} sha256=${hash(file.readBytes())} state=${observation.state}")
            return observation
        }finally{bitmap?.recycle()}
    }

    private fun exportReferenceNumberWindows(bitmap: Bitmap, observation: BoardImageObservation, photoId: String): JSONObject? {
        val file = File(instrumentation.targetContext.cacheDir, "board-number-windows-$photoId-${UUID.randomUUID()}.bin")
        val summary = writeNumberDiagnosticWindows(bitmap, observation, file) ?: return null
        android.util.Log.i("NeoReferenceTest", "windowFile=${file.name} sha256=${summary.getString("sha256")}")
        return summary
    }

    private fun measureColorBandRuntime(bitmap: Bitmap, geometry: FrameGeometry): JSONObject {
        val stagePrefix = mapOf(
            "inner_band_ns" to "color band measurement INNER nanos=",
            "outer_band_ns" to "color band measurement OUTER nanos=",
            "line_centers_ns" to "color band line centers nanos=",
            "luma_ridges_ns" to "color band luma ridges nanos=",
            "number_preparation_ns" to "board number preparation nanos=",
            "number_orientation_ns" to "board number orientation nanos=",
        )
        val stages = mutableMapOf<String, Long>()
        val detector = BoardCandidateDetector { message ->
            stagePrefix.forEach { (stage, prefix) ->
                if (message.startsWith(prefix)) stages[stage] = message.removePrefix(prefix).toLong()
            }
        }
        repeat(2) { detector.detect(bitmap, geometry) }
        val measured = List(8) {
            stages.clear()
            val start = android.os.SystemClock.elapsedRealtimeNanos()
            val observation = detector.detect(bitmap, geometry)
            val elapsed = android.os.SystemClock.elapsedRealtimeNanos() - start
            assertEquals(2, observation.candidate?.colorBands?.size)
            assertEquals(stagePrefix.keys, stages.keys)
            assertTrue(stages.values.all { it > 0 && it < elapsed })
            assertTrue(stages.getValue("number_preparation_ns") < stages.getValue("number_orientation_ns"))
            JSONObject(stages.toMap()).put("total_ns", elapsed)
        }
        return JSONObject().put("warmup_calls", 2).put("samples", JSONArray(measured))
    }
    @Test fun frameAndImageAdaptersProduceIdenticalOwnedFixtureEvidence(){
        val dataset=JSONObject(String(asset("board-fixtures/dataset.json")))
        val folder=dataset.getJSONArray("samples").getJSONObject(0).getString("capture_dir")
        val pixels=asset("board-fixtures/$folder/image.png")
        val bitmap=BitmapFactory.decodeByteArray(pixels,0,pixels.size)!!
        try{
            val geometry=FrameGeometry(bitmap.width,bitmap.height,FrameCrop(0,0,bitmap.width,bitmap.height),0)
            val frame=FramePacket("owned-synthetic",1,1,1,geometry,null)
            val detector=BoardCandidateDetector();val image=detector.detect(bitmap,geometry);val live=detector.detect(bitmap,frame)
            assertEquals(BoardCandidateState.CANDIDATE,image.state)
            assertEquals(image.state,live.state);assertSame(frame,live.frame)
            assertEquals(image.candidates.map{it.outline},live.candidates.map{it.outline})
            assertEquals(image.candidates.map{it.outerColorCoverage},live.candidates.map{it.outerColorCoverage})
        }finally{bitmap.recycle()}
    }
}
