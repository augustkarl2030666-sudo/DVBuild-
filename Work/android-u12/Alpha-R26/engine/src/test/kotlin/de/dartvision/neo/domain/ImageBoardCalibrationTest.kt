package de.dartvision.neo.domain

import java.nio.ByteBuffer
import kotlin.math.*
import kotlin.test.*

class ImageBoardCalibrationTest {
    private val analysisWidth = 240
    private val analysisHeight = 200
    private val model = UnorientedRingModel(FramePoint(121.0, 96.0), .0014, -.001, .013, .001, .015)
    private val phase = .13
    private val d20 = 7
    private val sectorStep = PI / 10
    private val sectors = RectifiedSectorEvidence(
        RectifiedSectorState.ALL_TWENTY_SUPPORTED, 19, phase,
        List(20) { slot ->
            val angle = (phase + slot * sectorStep + if (slot == 8) .04 else 0.0) % (2 * PI)
            RectifiedSectorBoundary(slot, angle, .8, slot % 2 == 0)
        }, 2.3, true,
    )
    private val projection = ColorBandProjectionCheck(
        RingPairState.CONSISTENT_UNORIENTED, listOf(.57, .625, .944, 1.0), .008, .76, model,
    )
    private val roles = BoardRingRoleEvidence(
        RingBandColorState.MATCHED_ALTERNATING, 20, 0,
        List(20) { slot ->
            val hue = if ((slot - d20) % 2 == 0) BoardRingHue.RED else BoardRingHue.GREEN
            SectorBandColors(slot, hue, hue)
        },
        BullColorRadii(.04, .094, 33, 31, .006, .012, BullColorSource.REFINED_CROP, 82, 75),
    )
    private fun frame(rotation: Int) = FrameGeometry(670, 500, FrameCrop(23, 21, 623, 461), rotation)

    private fun orientation(geometry: FrameGeometry): BoardNumberOrientation {
        val start = sectors.boundaries[d20].angleRadians
        val end = sectors.boundaries[(d20 + 1) % 20].angleRadians
        val d20Point = rawPoint(geometry, (start + end) / 2, 1.0)
        return BoardNumberOrientation(
            BoardOrientationState.SUPPORTED, d20Point, d20, BoardNumberLayout.UPRIGHT,
            listOf(1, 5, 7, 10, 13, 17), emptyMap(),
        )
    }

    private fun proposal(geometry: FrameGeometry, ringModel: UnorientedRingModel = model,
                         sectors: RectifiedSectorEvidence = this.sectors): ImageBoardCalibration {
        val candidateProjection = ColorBandProjectionCheck(
            RingPairState.CONSISTENT_UNORIENTED, projection.relativeRadii, .008, .76, ringModel,
        )
        val resolved = BoardNumberOrientationFinder.resolve(
            ringModel, sectors, mapOf(BoardNumberLayout.UPRIGHT to listOf(1, 5, 7, 10, 13, 17).map {
                BoardNumberReading(it, BoardScoring.numbers[(it - d20 + 20) % 20], .9, .12)
            }),
        ) { p ->
            FramePoint(geometry.crop.left + (p.x + .5) * geometry.crop.width / analysisWidth,
                geometry.crop.top + (p.y + .5) * geometry.crop.height / analysisHeight)
        }
        return assertNotNull(ImageBoardCalibration.create(
            geometry, analysisWidth, analysisHeight, candidateProjection, sectors, resolved, roles,
        ))
    }

    @Test fun localAnalysisRegionKeepsItsRawImageCoordinatesInTheFullCameraFrame() {
        val geometry = frame(90)
        val measurementCrop = FrameCrop(100, 90, 560, 420)
        val measurement = geometry.copy(crop = measurementCrop)
        val original = proposal(measurement)
        val remapped = assertNotNull(ImageBoardCalibration.create(
            geometry, analysisWidth, analysisHeight, projection, sectors, orientation(measurement), roles, measurementCrop,
        ))
        assertEquals(geometry, remapped.geometry)
        val target = BoardPt(.25, -.48)
        assertEquals(original.toBuffer(target), remapped.toBuffer(target))
        val recovered = assertNotNull(remapped.toBoard(assertNotNull(remapped.toBuffer(target))))
        assertTrue(hypot(recovered.x - target.x, recovered.y - target.y) < 1e-8)
        assertNull(remapped.toBoard(FramePoint(45.0, 45.0)))
        assertNull(ImageBoardCalibration.create(
            geometry, analysisWidth, analysisHeight, projection, sectors, orientation(measurement), roles, FrameCrop(0, 0, 560, 420),
        ))
    }

    @Test fun samplesCalibratedLumaWithPaddedRowsAndAMovedBufferPosition() {
        val geometry = frame(90)
        val pose = proposal(geometry)
        val rowStride = geometry.width * 2 + 13
        val bytes = ByteBuffer.allocate(rowStride * geometry.height + 7).apply { position(7) }
        for (y in 0 until geometry.height) {
            for (x in 0 until geometry.width) bytes.put(7 + y * rowStride + x * 2, 91.toByte())
        }
        val sampler = assertNotNull(BoardLumaSampler.create(pose))
        val sourceFrame = FramePacket("test-camera", 10, 5, 4, geometry, 1.0)
        val lease = LiveBoardCalibration(pose, sourceFrame, 1, 3, 3)
        val incoming = sourceFrame.copy(frameId = 6, timestampNs = 20)
        val sample = assertNotNull(sampler.read(bytes, rowStride, 2, lease, incoming))
        assertEquals(91, sample.luma(BoardLumaSampler.SIDE * BoardLumaSampler.SIDE / 2 + BoardLumaSampler.SIDE / 2))
        assertEquals(7, bytes.position())
        assertNull(sampler.read(bytes.duplicate().apply { limit(200) }, rowStride, 2, lease, incoming))
        assertNull(sampler.read(bytes, rowStride, 2, lease, incoming.copy(generationId = 5)))
    }

    @Test fun samplesTheExactFrameThatConfirmedTheCalibration() {
        val geometry = frame(90)
        val pose = proposal(geometry)
        val frame = FramePacket("test-camera", 900_000_000, 3, 1, geometry, 1.0)
        val tracker = LiveCalibrationTracker()
        assertNull(tracker.observe(frame.copy(frameId = 1, timestampNs = 400_000_000), pose))
        assertNull(tracker.observe(frame.copy(frameId = 2, timestampNs = 650_000_000), pose))
        val calibration = assertNotNull(tracker.observe(frame, pose))
        val sampler = assertNotNull(BoardLumaSampler.create(pose))
        val bytes = ByteBuffer.wrap(ByteArray(geometry.width * geometry.height) { 81 }).asReadOnlyBuffer()
        assertNull(sampler.read(bytes, geometry.width, 1, calibration, frame))
        val sample = assertNotNull(sampler.readConfirmedFrame(bytes, geometry.width, 1, calibration, frame))
        assertEquals(frame.frameId, sample.frameId)
        assertEquals(frame.timestampNs, sample.timestampNs)
        assertEquals(calibration.revision, sample.calibrationRevision)
        assertEquals(81, sample.luma(BoardLumaSampler.SIDE * BoardLumaSampler.SIDE / 2 + BoardLumaSampler.SIDE / 2))
        assertNull(sampler.readConfirmedFrame(bytes, geometry.width, 1, calibration, frame.copy(frameId = 4)))
        assertNull(sampler.readConfirmedFrame(bytes, geometry.width, 1, calibration, frame.copy(timestampNs = 901_000_000)))
        assertNull(sampler.readConfirmedFrame(bytes, geometry.width, 1, calibration, frame.copy(generationId = 2)))
        assertNull(sampler.readConfirmedFrame(bytes, geometry.width, 1, calibration, frame.copy(zoomStateRatio = 1.1)))
        assertNull(sampler.readConfirmedFrame(bytes.duplicate().apply { limit(200) }, geometry.width, 1, calibration, frame))
    }

    @Test fun liveCalibrationRequiresStableFreshFramesAndDiscardsMotionOrGenerationChanges() {
        val geometry = frame(90)
        fun frameAt(id: Long, generation: Long = 1, zoom: Double = 1.0, millis: Long = id * 250) =
            FramePacket("test-camera", millis * 1_000_000, id, generation, geometry, zoom)
        val proposal = proposal(geometry)
        val tracker = LiveCalibrationTracker()
        assertNull(tracker.observe(frameAt(1), proposal))
        assertEquals("first_full_frame", tracker.acquisitionProgress)
        assertNull(tracker.observe(frameAt(2), proposal))
        assertEquals("waiting_for_matching_frames", tracker.acquisitionProgress)
        assertNull(tracker.observe(frameAt(2), proposal))
        val locked = assertNotNull(tracker.observe(frameAt(3), proposal))
        assertEquals(1, locked.firstFrameId)
        assertEquals(3, locked.evidenceFrames)
        assertNull(tracker.currentFor(frameAt(2)))
        assertSame(locked, tracker.currentFor(frameAt(3)))

        val movedModel = UnorientedRingModel(FramePoint(126.0, 96.0), .0014, -.001, .013, .001, .015)
        val moved = proposal(geometry, movedModel)
        var reason: String? = null
        assertNull(tracker.observe(frameAt(4), moved) { reason = it })
        assertEquals("proposal_disagrees_with_geometry:center", reason)
        assertNull(tracker.currentFor(frameAt(3)))
        assertNull(tracker.observe(frameAt(5), moved))
        val rechecked = assertNotNull(tracker.observe(frameAt(6), moved))
        assertTrue(rechecked.revision > locked.revision)
        assertNull(tracker.observe(frameAt(7, generation = 2, zoom = 1.4), moved))
        assertNull(tracker.observe(frameAt(8, generation = 1), proposal))
        assertNull(tracker.observe(frameAt(9, generation = 2, zoom = 1.4, millis = 4_000), moved))
        assertNull(tracker.currentFor(frameAt(6)))
    }

    @Test fun liveOverlayMovesWithAnAcceptedSmallGeometryChange() {
        val geometry = frame(90)
        val original = proposal(geometry)
        val moved = proposal(geometry, UnorientedRingModel(FramePoint(121.8, 96.3), .0014, -.001, .013, .001, .015))
        val tracker = LiveCalibrationTracker()
        fun packet(id: Long) = FramePacket("test-camera", id * 250_000_000L, id, 1, geometry, 1.0)
        tracker.observe(packet(1), original)
        tracker.observe(packet(2), original)
        val locked = assertNotNull(tracker.observe(packet(3), original))
        val refreshed = assertNotNull(tracker.observe(packet(4), moved))
        assertEquals(locked.revision, refreshed.revision)
        assertSame(original, refreshed.image)
        assertSame(moved, refreshed.displayImage)
        assertNotEquals(locked.displayImage.toBuffer(BoardPt(0.0, 0.0)), refreshed.displayImage.toBuffer(BoardPt(0.0, 0.0)))
        assertNotEquals(locked.displayImage.gridInBuffer, refreshed.displayImage.gridInBuffer)
        tracker.invalidate()
        assertNull(tracker.currentFor(packet(4)))
    }

    @Test fun automaticFramingKeepsTheNumberRingAndCapsZoom() {
        val geometry = frame(90)
        assertNull(proposal(geometry).automaticZoomFactor())
        val small = proposal(geometry, UnorientedRingModel(FramePoint(121.0, 96.0), .0014, -.001, .026, .001, .030))
        assertEquals(1.25, small.automaticZoomFactor())
        val nearEdge = proposal(geometry, UnorientedRingModel(FramePoint(171.0, 96.0), .0014, -.001, .026, .001, .030))
        assertNull(nearEdge.automaticZoomFactor())
    }

    @Test fun framingCanUseVerifiedRingsBeforeNumberOrientation() {
        val geometry = frame(90)
        val crop = geometry.crop
        val outline = List(72) { i -> rawPoint(geometry, i * PI / 36, .55) }
        val ring = RingEdgeEvidence(outline, analysisWidth, analysisHeight, 24, 24, .2, .6)
        val bands = ColorBandPosition.entries.map { ColorBandEvidence(it, ring, ring) }
        fun observe(center: Double, ringRoles: BoardRingRoleEvidence?) : BoardImageObservation {
            val measured = UnorientedRingModel(FramePoint(center, 96.0), .0014, -.001, .026, .001, .030)
            val check = ColorBandProjectionCheck(
                RingPairState.CONSISTENT_UNORIENTED, projection.relativeRadii, .008, .76, measured,
            )
            val evidence = ColorBandGeometryEvidence(1, FramePoint(
                crop.left + (center + .5) * crop.width / analysisWidth,
                crop.top + 96.5 * crop.height / analysisHeight,
            ), check, sectorEvidence = sectors, ringRoles = ringRoles)
            val candidate = BoardCandidate(outline, ColorAnnulusSupport(.9, .9),
                colorBands = bands, colorBandGeometry = evidence)
            return BoardImageObservation(geometry, BoardCandidateState.CANDIDATE, listOf(candidate))
        }

        val unnumbered = observe(121.0, roles)
        assertNull(unnumbered.calibration)
        assertEquals(1.25, unnumbered.unorientedFramingZoomFactor())
        assertNull(observe(171.0, roles).unorientedFramingZoomFactor())
        assertNull(observe(121.0, null).unorientedFramingZoomFactor())
    }

    @Test fun onlyRecentFramesFromTheSameCameraMayRecoverAfterAShake() {
        val geometry = frame(90)
        val original = FramePacket("camera", 500_000_000, 3, 1, geometry, 1.25)
        val lease = LiveBoardCalibration(proposal(geometry), original, 1, 1, 3)
        val next = original.copy(frameId = 4, timestampNs = 850_000_000)
        assertTrue(lease.canRecheckAfterShake(next, 600_000_000))
        assertFalse(lease.canRecheckAfterShake(next.copy(timestampNs = 1_000_000_001), 600_000_000))
        assertFalse(lease.canRecheckAfterShake(next.copy(zoomStateRatio = 1.5), 600_000_000))
        assertFalse(lease.canRecheckAfterShake(next.copy(generationId = 2), 600_000_000))
        assertFalse(lease.canRecheckAfterShake(original, 500_000_000))
    }

    @Test fun imageReferenceOnlySurvivesAShortMatchingRecalibration() {
        val geometry = frame(90)
        val original = proposal(geometry)
        val moved = proposal(geometry, UnorientedRingModel(FramePoint(126.0, 96.0), .0014, -.001, .013, .001, .015))
        fun lease(id: Long, revision: Long = 1, generation: Long = 1, zoom: Double = 1.0,
                  pose: ImageBoardCalibration = original): LiveBoardCalibration {
            val packet = FramePacket("test-camera", id * 200_000_000, id, generation, geometry, zoom)
            return LiveBoardCalibration(pose, packet, revision, id - 2, 3)
        }
        fun sample(live: LiveBoardCalibration, mark: Boolean = false, shift: Int = 0,
                   sampledPose: ImageBoardCalibration = live.image): BoardLumaSample {
            val side = BoardLumaSampler.SIDE
            val bytes = ByteArray(side * side) { index ->
                val x = index % side
                val y = index / side
                when {
                    mark && x in 55..58 && y in 55..65 -> 120
                    ((x + shift) / 8 + y / 8) % 2 == 0 -> 39
                    else -> 192
                }.toByte()
            }
            return BoardLumaSample(live.revision, live.frame.frameId, live.frame.timestampNs, bytes, sampledPose)
        }
        fun primed(): Pair<BoardImageChangeTracker, List<BoardChangeRegion>> {
            val tracker = BoardImageChangeTracker()
            for (id in 1L..2) {
                val live = lease(id)
                tracker.observe(sample(live, mark = id == 2L), live)
            }
            val occupied = lease(3)
            val added = assertNotNull(tracker.observe(sample(occupied, mark = true), occupied)).addedRegions
            assertEquals(1, added.size)
            return tracker to added
        }

        val (tracker, added) = primed()
        tracker.suspendUntilRecalibrated()
        val recovered = lease(18, revision = 2)
        val first = assertNotNull(tracker.observe(sample(recovered), recovered))
        assertEquals(BoardImageChangeState.TRANSIENT, first.state)
        assertEquals(BoardReferenceRecheck.MATCHED, first.referenceRecheck)
        assertTrue(first.removedRegions.isEmpty())
        val confirmed = lease(19, revision = 2)
        val result = assertNotNull(tracker.observe(sample(confirmed), confirmed))
        assertEquals(BoardImageChangeState.RETURNED_TO_REFERENCE, result.state)
        assertEquals(added, result.removedRegions)
        val next = lease(20, revision = 2)
        assertTrue(assertNotNull(tracker.observe(sample(next), next)).removedRegions.isEmpty())

        val resetCases = listOf(
            lease(18, revision = 1) to 0,
            lease(18, revision = 2, generation = 2) to 0,
            lease(18, revision = 2, zoom = 1.2) to 0,
            lease(18, revision = 2, pose = moved) to 0,
            lease(18, revision = 2) to 2,
            lease(36, revision = 2) to 0,
        )
        for ((candidate, shift) in resetCases) {
            val (reset, _) = primed()
            reset.suspendUntilRecalibrated()
            val observed = assertNotNull(reset.observe(sample(candidate, shift = shift), candidate))
            assertEquals(BoardImageChangeState.BASELINE, observed.state)
            assertTrue(observed.removedRegions.isEmpty())
        }

        val (fixed, _) = primed()
        fixed.suspendUntilRecalibrated()
        val refit = lease(18, revision = 2, pose = moved)
        val refitStart = assertNotNull(fixed.observe(sample(refit, shift = 2), refit, sample(refit, sampledPose = original)))
        assertEquals(BoardReferenceRecheck.MATCHED, refitStart.referenceRecheck)
        val refitNext = lease(19, revision = 2, pose = moved)
        val refitReturn = assertNotNull(fixed.observe(sample(refitNext, shift = 2), refitNext, sample(refitNext, sampledPose = original)))
        assertEquals(BoardImageChangeState.RETURNED_TO_REFERENCE, refitReturn.state)
    }

    @Test fun weakEvidenceAndLongGapsBreakTheStableSequence() {
        val geometry = frame(0)
        val pose = proposal(geometry)
        val tracker = LiveCalibrationTracker()
        fun frameAt(id: Long) = FramePacket("test-camera", id * 250_000_000, id, 1L, geometry, 1.0)
        tracker.observe(frameAt(1), pose)
        tracker.observe(frameAt(2), pose)
        assertNotNull(tracker.observe(frameAt(3), pose))
        assertNull(tracker.observe(frameAt(4), null))
        assertNull(tracker.currentFor(frameAt(3)))
        assertNull(tracker.observe(frameAt(5), pose))
        assertNull(tracker.observe(frameAt(10), pose))
        assertNull(tracker.observe(frameAt(11), pose))
        assertNotNull(tracker.observe(frameAt(12), pose))
        tracker.invalidate()
        assertNull(tracker.currentFor(frameAt(12)))
        assertNull(tracker.observe(frameAt(12), pose))
    }

    @Test fun onlyFreshMatchingRegistrationCanRetainAnEstablishedPose() {
        val geometry = frame(0)
        val pose = proposal(geometry)
        val tracker = LiveCalibrationTracker()
        fun at(id: Long, generation: Long = 1) = FramePacket("test-camera", id * 250_000_000, id, generation, geometry, 1.0)
        fun registration(frame: FramePacket, revision: Long) =
            BoardRegistrationEvidence(revision, frame.frameId, frame.timestampNs)
        assertNull(tracker.observe(at(1), null, registration(at(1), 1)))
        tracker.observe(at(2), pose)
        tracker.observe(at(3), pose)
        val stable = assertNotNull(tracker.observe(at(4), pose))
        val continued = assertNotNull(tracker.observe(at(5), null, registration(at(5), stable.revision)))
        assertSame(stable.image, continued.image)
        assertEquals(stable.evidenceFrames, continued.evidenceFrames)
        assertEquals(stable.revision, continued.revision)
        assertNull(tracker.observe(at(6), null, registration(at(5), stable.revision)))
        assertNull(tracker.observe(at(7), null, registration(at(7), stable.revision)))

        tracker.observe(at(8), pose)
        tracker.observe(at(9), pose)
        val recovered = assertNotNull(tracker.observe(at(10), pose))
        assertTrue(recovered.revision > stable.revision)
        assertNull(tracker.observe(at(11, generation = 2), null, registration(at(11, generation = 2), recovered.revision)))
    }

    @Test fun onePartialMeasurementCanBridgeThreeFullProposals() {
        val geometry = frame(0)
        val pose = proposal(geometry)
        val tracker = LiveCalibrationTracker()
        fun at(id: Long) = FramePacket("test-camera", id * 250_000_000, id, 1, geometry, 1.0)

        assertNull(tracker.observe(at(1), pose))
        val partial = partialWithoutBull(pose)
        assertNull(partial.calibration)
        assertNull(tracker.observe(at(2), null, partial = partial))
        assertNull(tracker.currentFor(at(2)))
        assertNull(tracker.observe(at(3), pose))
        val confirmed = assertNotNull(tracker.observe(at(4), pose))
        assertEquals(3, confirmed.evidenceFrames)
        assertEquals(1L, confirmed.firstFrameId)
        assertEquals(at(4), confirmed.frame)
    }

    @Test fun partialFrameCannotReplaceEitherOfTheTwoFollowingCompleteProposals() {
        val geometry = frame(0)
        val pose = proposal(geometry)
        val partial = partialWithoutBull(pose)
        val tracker = LiveCalibrationTracker()
        fun at(id: Long) = FramePacket("test-camera", id * 250_000_000, id, 1, geometry, 1.0)

        assertNull(tracker.observe(at(1), pose))
        assertNull(tracker.observe(at(2), pose))
        assertNull(tracker.observe(at(3), null, partial = partial))
        assertNull(tracker.observe(at(4), pose))
        val confirmed = assertNotNull(tracker.observe(at(5), pose))
        assertEquals(4, confirmed.evidenceFrames)
        assertNull(tracker.observe(at(6), null, partial = partial))
        assertNull(tracker.currentFor(at(5)))
    }

    @Test fun anUnconfirmedPoseDoesNotBridgeUnknownOrConflictingEvidence() {
        val geometry = frame(0)
        val pose = proposal(geometry)
        val partial = partialWithoutBull(pose)
        val inconsistent = partialWithoutBull(pose, BoardPt(.08, 0.0))
        fun at(id: Long, nanos: Long = id * 250_000_000) =
            FramePacket("test-camera", nanos, id, 1, geometry, 1.0)
        val cases = listOf(
            listOf(at(2) to inconsistent),
            listOf(at(2) to null),
            listOf(at(2).copy(generationId = 2, zoomStateRatio = 1.25) to partial),
            listOf(at(2) to partial, at(3) to partial),
            listOf(at(2, 1_550_000_000) to partial),
        )
        for (loss in cases) {
            val tracker = LiveCalibrationTracker()
            assertNull(tracker.observe(at(1), pose))
            for ((packet, evidence) in loss) assertNull(tracker.observe(packet, null, partial = evidence))
            val last = loss.last().first
            fun next(step: Long) = last.copy(
                frameId = last.frameId + step, timestampNs = last.timestampNs + step * 250_000_000,
            )
            assertNull(tracker.observe(next(1), pose))
            assertNull(tracker.observe(next(2), pose))
            assertEquals(next(1).frameId, assertNotNull(tracker.observe(next(3), pose)).firstFrameId)
        }
    }

    @Test fun partialWindowExpiresAndAContradictoryFullProposalStartsOver() {
        val geometry = frame(0)
        val pose = proposal(geometry)
        val conflicting = proposal(geometry,
            UnorientedRingModel(FramePoint(126.0, 96.0), .0014, -.001, .013, .001, .015))
        val partial = partialWithoutBull(pose)
        fun at(id: Long, millis: Long) = FramePacket("test-camera", millis * 1_000_000, id, 1, geometry, 1.0)
        val expired = LiveCalibrationTracker()
        expired.observe(at(1, 100), pose)
        expired.observe(at(2, 1000), null, partial = partial)
        assertNull(expired.observe(at(3, 2000), pose))
        assertNull(expired.observe(at(4, 2600), pose))
        assertNull(expired.observe(at(5, 2850), pose))
        assertEquals(4L, assertNotNull(expired.observe(at(6, 3100), pose)).firstFrameId)

        val changed = LiveCalibrationTracker()
        changed.observe(at(1, 100), pose)
        changed.observe(at(2, 350), null, partial = partial)
        assertNull(changed.observe(at(3, 600), conflicting))
        assertNull(changed.observe(at(4, 850), conflicting))
        assertEquals(3L, assertNotNull(changed.observe(at(5, 1100), conflicting)).firstFrameId)
    }

    private fun partialWithoutBull(pose: ImageBoardCalibration, center: BoardPt = BoardPt(0.0, 0.0)): BoardImageObservation {
        fun ring(radius: Double): RingEdgeEvidence {
            val outline = List(72) { step ->
                val angle = step * PI / 36
                checkNotNull(pose.toBuffer(BoardPt(radius * cos(angle), radius * sin(angle))))
            }
            return RingEdgeEvidence(outline, analysisWidth, analysisHeight, 24, 24, .2, .6)
        }
        val triple = ColorBandEvidence(ColorBandPosition.INNER, ring(pose.profile.tripleInner), ring(pose.profile.tripleOuter))
        val double = ColorBandEvidence(ColorBandPosition.OUTER, ring(pose.profile.doubleInner), ring(pose.profile.doubleOuter))
        val evidence = ColorBandGeometryEvidence(
            1, checkNotNull(pose.toBuffer(center)), projection,
            sectorEvidence = sectors, numberOrientation = orientation(pose.geometry),
            ringRoles = BoardRingRoleEvidence(roles.bandState, roles.matchedSectors, roles.conflictingSectors, roles.sectorColors, null),
        )
        return BoardImageObservation(pose.geometry, BoardCandidateState.CANDIDATE,
            listOf(BoardCandidate(double.outside.outline, ColorAnnulusSupport(.9, .9),
                colorBands = listOf(triple, double), colorBandGeometry = evidence)))
    }

    @Test fun requiresFreshRegistrationToBridgeOneConflictingProposal() {
        val geometry = frame(0)
        val original = proposal(geometry)
        val moved = proposal(geometry, UnorientedRingModel(FramePoint(126.0, 96.0), .0014, -.001, .013, .001, .015))
        fun at(id: Long) = FramePacket("test-camera", id * 250_000_000, id, 1, geometry, 1.0)
        fun registration(id: Long, revision: Long) = BoardRegistrationEvidence(revision, id, at(id).timestampNs)
        val tracker = LiveCalibrationTracker()
        tracker.observe(at(1), original)
        tracker.observe(at(2), original)
        val stable = assertNotNull(tracker.observe(at(3), original))
        val retained = assertNotNull(tracker.observe(at(4), moved, registration(4, stable.revision)))
        assertSame(original, retained.image)
        assertEquals(stable.revision, retained.revision)
        assertEquals(stable.evidenceFrames, retained.evidenceFrames)
        val confirmed = assertNotNull(tracker.observe(at(5), original))
        assertEquals(stable.revision, confirmed.revision)
        assertNotNull(tracker.observe(at(6), moved, registration(6, stable.revision)))
        assertNotNull(tracker.observe(at(7), null, registration(7, stable.revision)))
        assertNull(tracker.observe(at(8), moved, registration(8, stable.revision)))

        tracker.observe(at(9), original)
        tracker.observe(at(10), original)
        val renewed = assertNotNull(tracker.observe(at(11), original))
        assertNull(tracker.observe(at(12), moved, registration(11, renewed.revision)))
    }

    @Test fun preservesRegisteredPoseBrieflyForLocalSectorJitterOnly() {
        val geometry = frame(0)
        val original = proposal(geometry)
        fun shifted(change: (Int) -> Double) = proposal(geometry, sectors = RectifiedSectorEvidence(
            RectifiedSectorState.ALL_TWENTY_SUPPORTED, 19, phase,
            sectors.boundaries.map { it.copy(angleRadians = it.angleRadians + change(it.slot)) }, 2.3, true,
        ))
        val jitter = shifted { if (it == 10) PI / 90 else 0.0 }
        val rotation = shifted { PI / 90 }
        assertEquals(ImageBoardCalibration.Disagreement.SECTOR_ANGLES, original.disagreementWith(jitter))
        assertTrue(original.hasLocalSectorJitter(jitter))
        assertFalse(original.hasLocalSectorJitter(rotation))
        fun at(id: Long) = FramePacket("test-camera", id * 250_000_000, id, 1, geometry, 1.0)
        val tracker = LiveCalibrationTracker()
        tracker.observe(at(1), original)
        tracker.observe(at(2), original)
        val stable = assertNotNull(tracker.observe(at(3), original))
        fun registration(id: Long) = BoardRegistrationEvidence(stable.revision, id, at(id).timestampNs)
        for (id in 4L..11L) {
            val retained = assertNotNull(tracker.observe(at(id), jitter, registration(id)))
            assertSame(original, retained.displayImage)
            assertEquals(stable.revision, retained.revision)
            assertEquals(stable.evidenceFrames, retained.evidenceFrames)
        }
        assertNull(tracker.observe(at(12), null, registration(12)))
        tracker.observe(at(13), original)
        tracker.observe(at(14), original)
        val renewed = assertNotNull(tracker.observe(at(15), original))
        assertNotNull(tracker.observe(at(16), rotation, BoardRegistrationEvidence(renewed.revision, 16, at(16).timestampNs)))
        assertNull(tracker.observe(at(17), rotation, BoardRegistrationEvidence(renewed.revision, 17, at(17).timestampNs)))
    }

    @Test fun unresolvedConflictExpiresDespiteRegisteredIntermediateFrames() {
        val geometry = frame(0)
        val original = proposal(geometry)
        val moved = proposal(geometry, UnorientedRingModel(FramePoint(126.0, 96.0), .0014, -.001, .013, .001, .015))
        fun at(id: Long) = FramePacket("test-camera", id * 250_000_000, id, 1, geometry, 1.0)
        val tracker = LiveCalibrationTracker()
        tracker.observe(at(1), original)
        tracker.observe(at(2), original)
        val stable = assertNotNull(tracker.observe(at(3), original))
        fun registration(id: Long) = BoardRegistrationEvidence(stable.revision, id, at(id).timestampNs)
        assertNotNull(tracker.observe(at(4), moved, registration(4)))
        for (id in 5L..8L) assertNotNull(tracker.observe(at(id), null, registration(id)))
        assertNull(tracker.observe(at(9), null, registration(9)))
    }

    private fun rawPoint(geometry: FrameGeometry, angle: Double, radius: Double): FramePoint {
        val p = model.toImageCoordinates(FramePoint(cos(angle) * radius, sin(angle) * radius))!!
        return FramePoint(
            geometry.crop.left + (p.x + .5) * geometry.crop.width / analysisWidth,
            geometry.crop.top + (p.y + .5) * geometry.crop.height / analysisHeight,
        )
    }

    @Test fun mapsObservedSectorsAndRadialZonesThroughCroppedAndRotatedImages() {
        for (rotation in listOf(0, 90, 180, 270)) {
            val geometry = frame(rotation)
            val calibration = assertNotNull(ImageBoardCalibration.create(
                geometry, analysisWidth, analysisHeight, projection, sectors, orientation(geometry), roles,
            ))
            val expectedAngles = sectors.boundaries.map { it.angleRadians }
            for (offset in 0 until 20) {
                val slot = (d20 + offset) % 20
                val first = expectedAngles[slot]
                val end = expectedAngles[(slot + 1) % 20]
                val mid = first + ((end - first + 2 * PI) % (2 * PI)) / 2
                val number = BoardScoring.numbers[offset]
                for ((radius, hit) in listOf(.25 to Hit.single(number), .595 to Hit.triple(number), .975 to Hit.double(number))) {
                    val raw = rawPoint(geometry, mid, radius)
                    val upright = assertNotNull(geometry.toUpright(raw))
                    val board = assertNotNull(calibration.toBoardFromUpright(upright))
                    val back = assertNotNull(calibration.toBuffer(board))
                    assertEquals(raw.x, back.x, 1e-8)
                    assertEquals(raw.y, back.y, 1e-8)
                    assertEquals(ImagePointVerdict.Located(hit), calibration.inspect(raw, .4))
                    if (offset == 0) assertEquals(BoardPt(0.0, -1.0).x, board.x, 1e-8)
                }
            }
        }
    }

    @Test fun separatesVisibleOutsideBoardFromUncertainAndGuardsMeasuredEdges() {
        val geometry = frame(90)
        val calibration = assertNotNull(ImageBoardCalibration.create(
            geometry, analysisWidth, analysisHeight, projection, sectors, orientation(geometry), roles,
        ))
        val edge = sectors.boundaries[8].angleRadians
        assertEquals(ImagePointVerdict.NearSectorEdge, calibration.inspect(rawPoint(geometry, edge, .45), 0.0))
        assertEquals(ImagePointVerdict.NearRingEdge, calibration.inspect(rawPoint(geometry, edge + .10, .625), 0.0))
        assertEquals(ImagePointVerdict.NearRingEdge, calibration.inspect(rawPoint(geometry, edge + .10, .04), 0.0))
        assertEquals(ImagePointVerdict.NearRingEdge, calibration.inspect(rawPoint(geometry, edge + .10, .644), 6.0))
        assertEquals(ImagePointVerdict.Located(Hit.BULLSEYE), calibration.inspect(rawPoint(geometry, 0.0, 0.0), .4))
        assertEquals(ImagePointVerdict.Located(Hit.BULL), calibration.inspect(rawPoint(geometry, 0.0, .066), .4))
        assertEquals(ImagePointVerdict.OutsideBoard, calibration.inspect(rawPoint(geometry, 0.0, 1.10), .4))
        assertEquals(ImagePointVerdict.OutsideImage, calibration.inspect(FramePoint(0.0, 0.0), 0.0))
        assertEquals(ImagePointVerdict.InvalidUncertainty, calibration.inspect(FramePoint(100.0, 100.0), -1.0))
    }

    @Test fun requiresNumberingAndMeasuredNonContradictoryRingRoles() {
        val geometry = frame(0)
        val unoriented = BoardNumberOrientation(BoardOrientationState.INSUFFICIENT_READINGS, null, null, null, emptyList(), emptyMap())
        assertNull(ImageBoardCalibration.create(geometry, analysisWidth, analysisHeight, projection, sectors, unoriented, roles))
        assertEquals(BoardCalibrationMeasurement.Missing.RING_PAIR,
            ImageBoardCalibration.measure(geometry, analysisWidth, analysisHeight, null, null, null, null, geometry.crop))
        assertEquals(BoardCalibrationMeasurement.Missing.SECTOR_LINES,
            ImageBoardCalibration.measure(geometry, analysisWidth, analysisHeight, projection, null, unoriented, roles, geometry.crop))
        assertEquals(BoardCalibrationMeasurement.Missing.NUMBERS,
            ImageBoardCalibration.measure(geometry, analysisWidth, analysisHeight, projection, sectors, unoriented, roles, geometry.crop))
        val noBull = BoardRingRoleEvidence(RingBandColorState.MATCHED_ALTERNATING, 20, 0, roles.sectorColors, null)
        assertNull(ImageBoardCalibration.create(geometry, analysisWidth, analysisHeight, projection, sectors, orientation(geometry), noBull))
        assertEquals(BoardCalibrationMeasurement.Missing.BULL, ImageBoardCalibration.measure(
            geometry, analysisWidth, analysisHeight, projection, sectors, orientation(geometry), noBull, geometry.crop))
        val contradiction = BoardRingRoleEvidence(RingBandColorState.CONTRADICTORY, 19, 1, roles.sectorColors, roles.bull)
        assertNull(ImageBoardCalibration.create(geometry, analysisWidth, analysisHeight, projection, sectors, orientation(geometry), contradiction))
    }

    @Test fun sparseQualitySamplingRejectsMissingLastCropPixelWithoutRequiringPadding() {
        val crop = FrameCrop(2, 1, 12, 11)
        val rowStride = 27
        val position = 5
        val last = position + (crop.bottom - 1) * rowStride + (crop.right - 1) * 2
        val buffer = ByteBuffer.allocate(last + 19).apply { position(position); limit(last + 1) }
        val expected = assertNotNull(LumaStatistics.sample(buffer, rowStride, 2, crop, 8))
        assertEquals(4, expected.samples)
        assertEquals(position, buffer.position())
        buffer.limit(last)
        assertNull(LumaStatistics.sample(buffer, rowStride, 2, crop, 8))
    }

    @Test fun calibratedSamplingRejectsMissingCropTailEvenOutsideBoardAperture() {
        for (rotation in listOf(0, 90, 180, 270)) {
            val geometry = frame(rotation)
            val pose = proposal(geometry)
            val sampler = assertNotNull(BoardLumaSampler.create(pose))
            val source = FramePacket("test-camera", 10, 5, 4, geometry, 1.0)
            val lease = LiveBoardCalibration(pose, source, 1, 3, 3)
            val incoming = source.copy(frameId = 6, timestampNs = 20)
            val rowStride = geometry.width * 2 + 13
            val start = 7
            val last = start + (geometry.crop.bottom - 1) * rowStride + (geometry.crop.right - 1) * 2
            val buffer = ByteBuffer.allocate(last + 1).apply { position(start) }
            assertNotNull(sampler.read(buffer, rowStride, 2, lease, incoming))
            val newLease = LiveBoardCalibration(pose, incoming, 2, 4, 3)
            val next = incoming.copy(frameId = 7, timestampNs = 30)
            assertNotNull(sampler.readReference(buffer, rowStride, 2, lease, newLease, next))
            buffer.limit(last)
            assertNull(sampler.read(buffer, rowStride, 2, lease, incoming))
            assertNull(sampler.readReference(buffer, rowStride, 2, lease, newLease, next))
        }
    }
    @Test fun publishedGridCannotLoseOrReplaceLines() {
        for (rotation in listOf(0, 90, 180, 270)) {
            val calibration = proposal(frame(rotation))
            val grid = assertNotNull(calibration.gridInBuffer)
            val expected = grid.map { it.toList() }
            assertEquals(26, expected.size)
            try { (grid as MutableList<List<FramePoint>>).clear() } catch (_: UnsupportedOperationException) { } catch (_: ClassCastException) { }
            assertTrue(expected == calibration.gridInBuffer, "outer list mutation")
        }
    }

    @Test fun publishedGridCannotAlterIndividualCoordinates() {
        for (rotation in listOf(0, 90, 180, 270)) {
            val calibration = proposal(frame(rotation))
            val grid = assertNotNull(calibration.gridInBuffer)
            val expected = grid.map { it.toList() }
            for (index in listOf(0, 5, 6, 25)) {
                val line = grid[index]
                try { (line as MutableList<FramePoint>)[0] = FramePoint(0.0, 0.0) } catch (_: UnsupportedOperationException) { } catch (_: ClassCastException) { }
            }
            assertTrue(expected == calibration.gridInBuffer, "inner list mutation")
        }
    }

    @Test fun gridRetainsAllAnalyticRingAndSectorCoordinates() {
        var points = 0
        val radii = listOf(.04, .094, .57, .625, .944, 1.0)
        val axis = (sectors.boundaries[d20].angleRadians + sectors.boundaries[d20 + 1].angleRadians) / 2 + PI / 2
        for (rotation in listOf(0, 90, 180, 270)) {
            val calibration = proposal(frame(rotation))
            val grid = assertNotNull(calibration.gridInBuffer)
            assertEquals(26, grid.size)
            for ((i, line) in grid.withIndex()) {
                assertEquals(if (i < 6) 49 else 2, line.size)
                for ((j, pixel) in line.withIndex()) {
                    val actual = assertNotNull(calibration.toBoard(pixel))
                    val radius = if (i < 6) radii[i] else listOf(.094, 1.0)[j]
                    val angle = if (i < 6) j * 2 * PI / 48 else sectors.boundaries[(d20 + i - 6) % 20].angleRadians - axis
                    assertTrue(hypot(actual.x - radius * cos(angle), actual.y - radius * sin(angle)) < 1e-8,
                        "rotation=$rotation line=$i point=$j")
                    points++
                }
            }
            assertSame(grid, calibration.gridInBuffer)
        }
        assertEquals(1336, points)
        println("GRID_ANALYTIC_POINTS=$points")
    }

    @Test fun rejectedD20ColorCannotBeChangedIntoAnAcceptedCalibration() {
        val geometry = frame(0)
        val colors = roles.sectorColors.toMutableList()
        colors[d20] = SectorBandColors(d20, BoardRingHue.GREEN, BoardRingHue.GREEN)
        val rejected = BoardRingRoleEvidence(roles.bandState, roles.matchedSectors, roles.conflictingSectors, colors, roles.bull)
        fun calibrate() = ImageBoardCalibration.create(geometry, analysisWidth, analysisHeight, projection, sectors, orientation(geometry), rejected)
        assertNull(calibrate())
        colors[d20] = roles.sectorColors[d20]
        assertNull(calibrate())
        runCatching { (rejected.sectorColors as MutableList<SectorBandColors>)[d20] = roles.sectorColors[d20] }
        assertNull(calibrate(), "published evidence must not change the rejected D20 result")
    }
    @Test fun publishedRingRadiiCannotChangeMeasuredScoringGeometry() {
        val geometry = frame(0)
        val original = proposal(geometry)
        val before = projection.relativeRadii.toList()
        runCatching { (projection.relativeRadii as MutableList<Double>)[0] = .50 }
        assertEquals(before, projection.relativeRadii)
        val after = assertNotNull(ImageBoardCalibration.create(geometry, analysisWidth, analysisHeight, projection, sectors, orientation(geometry), roles))
        assertEquals(original.gridInBuffer, after.gridInBuffer)
    }
    @Test fun publishedSectorBoundariesCannotChangeValidatedGeometry() {
        val geometry = frame(90)
        val original = proposal(geometry)
        val before = sectors.boundaries.toList()
        runCatching { (sectors.boundaries as MutableList<RectifiedSectorBoundary>)[0] = before[0].copy(angleRadians = before[0].angleRadians + .02) }
        assertEquals(before, sectors.boundaries)
        assertEquals(original.gridInBuffer, proposal(geometry).gridInBuffer)
    }
}
