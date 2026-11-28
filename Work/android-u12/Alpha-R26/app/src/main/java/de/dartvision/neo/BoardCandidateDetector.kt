package de.dartvision.neo

import android.graphics.Bitmap
import android.os.SystemClock
import de.dartvision.neo.domain.*
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import kotlin.math.*

/** Color annuli plus an explicit grayscale structural fallback. No scoring/profile inference. */
class BoardCandidateDetector(private val diagnostic:((String)->Unit)?=null) {
    internal var stageTiming: ((String, Long) -> Unit)? = null

    private data class Ring(
        val ellipse: RotatedRect,
        val inside: RotatedRect,
        val area: Double,
        val coverage: Double,
    )
    private data class ColorSearch(
        val observation: BoardImageObservation, val rawColors: ByteArray? = null, val searchRegion: FrameCrop? = null,
    )
    internal fun prepare(): Boolean = loaded

    private inline fun <T> measureStage(stage: String, work: () -> T): T {
        val report = stageTiming ?: return work()
        val start = SystemClock.elapsedRealtimeNanos()
        return work().also { report(stage, SystemClock.elapsedRealtimeNanos() - start) }
    }

    fun detect(bitmap:Bitmap,frame:FramePacket):BoardObservation {
        val image=detect(bitmap,frame.geometry)
        return BoardObservation(frame,image.state,image.candidates)
    }
    fun detect(bitmap:Bitmap,geometry:FrameGeometry):BoardImageObservation {
        require(!bitmap.isRecycled && bitmap.width == geometry.width && bitmap.height == geometry.height)
        fun unavailable() = BoardImageObservation(geometry, BoardCandidateState.ENGINE_UNAVAILABLE, emptyList())
        if (!loaded) return unavailable()
        val rgba = Mat()
        return try {
            measureStage("bitmapToMat") { Utils.bitmapToMat(bitmap, rgba) }
            val search = measureStage("fullColor") { detectColor(rgba, geometry, suggestRegion = true) }
            val color = search.observation
            val full = if (color.candidates.isEmpty() && color.state != BoardCandidateState.ENGINE_UNAVAILABLE) {
                val structure = measureStage("structural") {
                    StructuralBoardDetector(diagnostic).detect(rgba, geometry, search.rawColors)
                }
                if (structure.candidates.isNotEmpty() || structure.state == BoardCandidateState.ENGINE_UNAVAILABLE) structure else color
            } else color
            var region = search.searchRegion ?: return full
            if (full.calibration != null || full.state == BoardCandidateState.AMBIGUOUS ||
                full.state == BoardCandidateState.ENGINE_UNAVAILABLE) return full
            repeat(2) { attempt ->
                val localSearch = measureStage("localColor") {
                    detectColor(rgba, geometry.copy(crop = region), suggestRegion = attempt == 0)
                }
                val local = localSearch.observation
                val accepted = local.calibration != null || !hasVerifiedSectors(full) && hasVerifiedSectors(local)
                diagnostic?.invoke("board analysis region=$region state=${local.state} accepted=$accepted attempt=${attempt + 1}")
                if (accepted) return BoardImageObservation(geometry, local.state, local.candidates)
                // A paired outer contour can narrow a coarse color region once more.
                if (local.candidate == null) return full
                region = localSearch.searchRegion ?: return full
            }
            full
        } catch (error: Exception) {
            diagnostic?.invoke("board engine error=${error.javaClass.simpleName}")
            unavailable()
        } finally {
            rgba.release()
        }
    }

    private fun hasVerifiedSectors(observation: BoardImageObservation): Boolean {
        val bands = observation.candidate?.colorBandGeometry ?: return false
        val rings = bands.ringRoles ?: return false
        return bands.projection?.state == RingPairState.CONSISTENT_UNORIENTED &&
            bands.sectorEvidence?.state == RectifiedSectorState.ALL_TWENTY_SUPPORTED &&
            rings.bandState == RingBandColorState.MATCHED_ALTERNATING && rings.matchedSectors >= 16 && rings.conflictingSectors == 0
    }

    private fun detectColor(rgba: Mat, geometry: FrameGeometry, suggestRegion: Boolean): ColorSearch {
        fun none(state:BoardCandidateState)=ColorSearch(BoardImageObservation(geometry,state,emptyList()))
        val mats=mutableListOf<Mat>();val contours=mutableListOf<MatOfPoint>()
        fun own(m:Mat):Mat=m.also{mats.add(it)}
        try {
            val c=geometry.crop;val region=own(Mat(rgba,Rect(c.left,c.top,c.width,c.height)))
            val factor=min(1.0,320.0/max(c.width,c.height));val w=max(1,(c.width*factor).roundToInt());val h=max(1,(c.height*factor).roundToInt())
            val small=own(Mat());Imgproc.resize(region,small,Size(w.toDouble(),h.toDouble()),0.0,0.0,Imgproc.INTER_AREA)
            val rgb=own(Mat());val hsv=own(Mat());Imgproc.cvtColor(small,rgb,Imgproc.COLOR_RGBA2RGB);Imgproc.cvtColor(rgb,hsv,Imgproc.COLOR_RGB2HSV)
            val red=own(Mat());val redHigh=own(Mat());val green=own(Mat());val mask=own(Mat())
            boardHueMasks(hsv,red,redHigh,green)
            val hueClasses by lazy { readBoardHueClasses(w * h, red, green) }
            if(Core.countNonZero(red)<12||Core.countNonZero(green)<12)return none(BoardCandidateState.NO_COLOR_PATTERN)
            Core.bitwise_or(red,green,mask)
            if(Core.countNonZero(mask)>w*h*.65)return none(BoardCandidateState.NO_COLOR_PATTERN)
            val rawMask = ByteArray(w * h)
            if (mask.get(0, 0, rawMask) != rawMask.size) return none(BoardCandidateState.ENGINE_UNAVAILABLE)
            val kernel=own(Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE,Size(3.0,3.0)))
            Imgproc.morphologyEx(mask,mask,Imgproc.MORPH_CLOSE,kernel)
            val hierarchy=own(Mat());Imgproc.findContours(mask,contours,hierarchy,Imgproc.RETR_TREE,Imgproc.CHAIN_APPROX_NONE)
            val rings=mutableListOf<Ring>()
            for(index in contours.indices.sortedByDescending{abs(Imgproc.contourArea(contours[it]))}.take(64)){
                val contour=contours[index];val area=abs(Imgproc.contourArea(contour));if(area<150||area>w*h*.85||contour.total()<20)continue
                val child=hierarchy.get(0,index)?.get(2)?.toInt()?:-1
                if(child !in contours.indices)continue
                val hole=abs(Imgproc.contourArea(contours[child]))/area;if(hole !in .55.. .98)continue
                val points=contour.toArray()
                if(points.any{it.x<=1||it.y<=1||it.x>=w-2||it.y>=h-2})continue
                val coordinates=MatOfPoint2f(*points)
                val ellipse=try{Imgproc.fitEllipseAMS(coordinates)}finally{coordinates.release()}
                val a=ellipse.size.width/2;val b=ellipse.size.height/2
                diagnostic?.invoke("ellipse contour=$index area=$area hole=$hole center=${ellipse.center} axes=$a,$b angle=${ellipse.angle}")
                if(!listOf(a,b,ellipse.center.x,ellipse.center.y,ellipse.angle).all{it.isFinite()}||min(a,b)<6||max(a,b)>max(w,h)||min(a,b)/max(a,b)<.12)continue
                val ellipseArea=PI*a*b;if(area/ellipseArea !in .75..1.15)continue
                val errors=points.map{abs(radius(ellipse,it)-1)}.sorted()
                diagnostic?.invoke("residual median=${errors[errors.size/2]} p95=${errors[(errors.size*.95).toInt().coerceAtMost(errors.lastIndex)]}")
                if(errors[errors.size/2]>.04||errors[(errors.size*.95).toInt().coerceAtMost(errors.lastIndex)]>.08)continue
                if(outline(ellipse).any{it.x<1||it.y<1||it.x>w-2||it.y>h-2})continue
                val innerCoordinates=MatOfPoint2f(*contours[child].toArray())
                val innerEdge=try{Imgproc.fitEllipseAMS(innerCoordinates)}finally{innerCoordinates.release()}
                val colors=bandMidpoints(ellipse,innerEdge).map{p->
                    if(p==null)return@map 0
                    val x=p.x.roundToInt().coerceIn(0,w-1);val y=p.y.roundToInt().coerceIn(0,h-1)
                    if(red.get(y,x)[0]>0)1 else if(green.get(y,x)[0]>0)2 else 0
                }
                val coverage=colors.count{it!=0}/colors.size.toDouble()
                diagnostic?.invoke("color coverage=$coverage red=${colors.count{it==1}} green=${colors.count{it==2}}")
                if(coverage<.65||colors.count{it==1}<8||colors.count{it==2}<8)continue
                rings.add(Ring(ellipse,innerEdge,ellipseArea,coverage))
            }
            fun toBuffer(point: FramePoint) = FramePoint(
                c.left + (point.x + .5) * c.width / w,
                c.top + (point.y + .5) * c.height / h,
            )
            fun RingEdgeEstimate.toEvidence(): RingEdgeEvidence? {
                val points = ellipse.outline().map(::toBuffer)
                if (points.any { geometry.toUpright(it) == null }) return null
                return RingEdgeEvidence(points, w, h, fitRayCount, checkRayCount,
                    checkMedianNormalResidualPixels, checkP95NormalResidualPixels)
            }
            val measured = mutableMapOf<Ring, ColorBandEstimate?>()
            fun measure(ring: Ring, position: ColorBandPosition): ColorBandEvidence? {
                if (!measured.containsKey(ring)) {
                    val inner = ring.inside.toImageEllipse()
                    val outer = ring.ellipse.toImageEllipse()
                    measured[ring] = if (inner != null && outer != null) {
                        val start = diagnostic?.let { SystemClock.elapsedRealtimeNanos() }
                        ColorBandEdgeFinder.find(w, h, rawMask, inner, outer).also {
                            if (start != null) diagnostic?.invoke("color band measurement $position nanos=${SystemClock.elapsedRealtimeNanos() - start}")
                        }
                    } else null
                }
                val estimate = measured[ring] ?: return null
                val inside = estimate.inside.toEvidence() ?: return null
                val outside = estimate.outside.toEvidence() ?: return null
                diagnostic?.invoke("color band $position check rays inside=${inside.checkRayCount} outside=${outside.checkRayCount}")
                return ColorBandEvidence(position, inside, outside)
            }
            val gray by lazy { own(Mat()).also { Imgproc.cvtColor(small, it, Imgproc.COLOR_RGBA2GRAY) } }
            val grayPixels by lazy { ByteArray(w * h).takeIf { gray.get(0, 0, it) == it.size } }
            val radialLines by lazy {
                val blur = own(Mat())
                Imgproc.GaussianBlur(gray, blur, Size(5.0, 5.0), 1.2)
                detectRadialLines(blur).orEmpty()
            }
            val lineCenters by lazy {
                val start = diagnostic?.let { SystemClock.elapsedRealtimeNanos() }
                RadialBoardFinder.proposeLineCenters(w, h, radialLines, diagnostic).also {
                    if (start != null) diagnostic?.invoke("color band line centers nanos=${SystemClock.elapsedRealtimeNanos() - start}")
                }
            }
            val ridgeSampler by lazy { BoardLumaRidgeSampler(gray, region) }
            val candidates=mutableListOf<BoardCandidate>()
            var selectedOuter: Ring? = null
            diagnostic?.invoke("supportedAnnuli=${rings.size}")
            for(outer in rings.sortedByDescending{it.area}){
                rings.filter{it!==outer}.forEach{inner->diagnostic?.invoke("pair areaRatio=${inner.area/outer.area} centerRadius=${radius(outer.ellipse,inner.ellipse.center)} outerMaxRadius=${outline(inner.ellipse).maxOf{radius(outer.ellipse,it)}}")}
                val inner=rings.filter{it!==outer&&it.area/outer.area in .20.. .55&&radius(outer.ellipse,it.ellipse.center)<.35&&outline(it.ellipse).all{p->radius(outer.ellipse,p)<.85}}.maxByOrNull{it.coverage}?:continue
                val raw=outline(outer.ellipse).map{FramePoint(c.left+(it.x+.5)*c.width/w,c.top+(it.y+.5)*c.height/h)}
                if(raw.any{geometry.toUpright(it)==null})continue
                if(candidates.any{overlap(it.outline,raw)>.65})continue
                val bands = listOfNotNull(
                    measure(inner, ColorBandPosition.INNER),
                    measure(outer, ColorBandPosition.OUTER),
                )
                val bandGeometry = if (bands.size == 2) {
                    val innerBand = measured.getValue(inner)!!
                    val outerBand = measured.getValue(outer)!!
                    val edges = listOf(innerBand.inside.ellipse, innerBand.outside.ellipse, outerBand.inside.ellipse, outerBand.outside.ellipse)
                    val eligible = lineCenters.filter(edges.first()::contains)
                    val center = eligible.singleOrNull()
                    val projection = center?.let { ProjectiveRingPair.checkColorBands(edges, it) }
                    diagnostic?.invoke("color band projection centers=${eligible.size} state=${projection?.state} radii=${projection?.relativeRadii}")
                    val ridges = if (projection?.state == RingPairState.CONSISTENT_UNORIENTED) {
                        val start = diagnostic?.let { SystemClock.elapsedRealtimeNanos() }
                        val measuredRidges = edges.mapNotNull { ridgeSampler.measure(it) }
                        if (start != null) diagnostic?.invoke("color band luma ridges nanos=${SystemClock.elapsedRealtimeNanos() - start}")
                        measuredRidges
                    } else emptyList()
                    val sectors = projection?.model?.let { model ->
                        grayPixels?.let {
                            RectifiedSectorFinder.find(w, h, it, model, projection.relativeRadii, radialLines) {
                                detectSectorLines(region, gray, edges.last())
                            }
                        }
                    }
                    val orientation = BoardNumberReader.read(region, w, h, projection, sectors, ::toBuffer,
                        geometry.rotationDegrees, diagnostic)
                    val model = projection?.model
                    val roles = if (sectors?.state == RectifiedSectorState.ALL_TWENTY_SUPPORTED && model != null) {
                        hueClasses?.let {
                            BoardRingRoleFinder.find(w, h, it, model, projection.relativeRadii, sectors) {
                                BoardBullReader.refine(region, w, h, model)
                            }
                        }
                    } else null
                    ColorBandGeometryEvidence(eligible.size, center?.let(::toBuffer), projection, ridges, sectors, orientation, roles, c)
                } else null
                candidates.add(BoardCandidate(raw, ColorAnnulusSupport(outer.coverage, inner.coverage), colorBands = bands, colorBandGeometry = bandGeometry))
                selectedOuter = outer
                if(candidates.size==4)break
            }
            val observation = BoardImageObservation(geometry,
                when(candidates.size){0->BoardCandidateState.NO_SUPPORTED_RINGS;1->BoardCandidateState.CANDIDATE;else->BoardCandidateState.AMBIGUOUS},candidates)
            val rawColors = if (candidates.isEmpty()) hueClasses else null
            val search = if (suggestRegion && w >= 2 && h >= 2 && candidates.size <= 1 && observation.calibration == null) {
                val largest = (selectedOuter ?: rings.maxByOrNull { it.area })?.let { outline(it.ellipse) }
                val envelope = largest?.let { bounds(it, w, h) }
                BoardAnalysisRegion.suggest(c, w, h, rawColors, envelope, annulusIsOuter = candidates.size == 1)
            } else null
            return ColorSearch(observation, rawColors, search)
        }catch(error:Exception){return none(BoardCandidateState.ENGINE_UNAVAILABLE)}
        finally{contours.forEach{it.release()};mats.asReversed().forEach{it.release()}}
    }

    private fun bounds(points: List<Point>, width: Int, height: Int) = FrameCrop(
        floor(points.minOf { it.x } + .5).toInt().coerceAtLeast(0),
        floor(points.minOf { it.y } + .5).toInt().coerceAtLeast(0),
        ceil(points.maxOf { it.x } + .5).toInt().coerceAtMost(width),
        ceil(points.maxOf { it.y } + .5).toInt().coerceAtMost(height),
    )
    private fun RotatedRect.toImageEllipse(): ImageEllipse? {
        if (!listOf(center.x, center.y, size.width, size.height, angle).all { it.isFinite() } ||
            size.width <= 0 || size.height <= 0
        ) return null
        return ImageEllipse(FramePoint(center.x, center.y), size.width / 2, size.height / 2, Math.toRadians(angle))
    }
    private fun radius(e:RotatedRect,p:Point):Double {
        val t=Math.toRadians(e.angle);val dx=p.x-e.center.x;val dy=p.y-e.center.y
        return hypot((cos(t)*dx+sin(t)*dy)/(e.size.width/2),(-sin(t)*dx+cos(t)*dy)/(e.size.height/2))
    }
    private fun outline(e:RotatedRect,scale:Double=1.0)=List(72){i->
        val t=Math.toRadians(e.angle);val u=cos(i*2*PI/72)*e.size.width/2*scale;val v=sin(i*2*PI/72)*e.size.height/2*scale
        Point(e.center.x+u*cos(t)-v*sin(t),e.center.y+u*sin(t)+v*cos(t))
    }
    /** Projective ring edges are distinct conics, not scaled copies around the same center. */
    private fun bandMidpoints(outer:RotatedRect,inner:RotatedRect):List<Point?> {
        val angle=Math.toRadians(inner.angle);val a=inner.size.width/2;val b=inner.size.height/2
        if(a<=0||b<=0||!a.isFinite()||!b.isFinite())return List(72){null}
        fun normalized(dx:Double,dy:Double)=Pair((cos(angle)*dx+sin(angle)*dy)/a,(-sin(angle)*dx+cos(angle)*dy)/b)
        val (x,y)=normalized(outer.center.x-inner.center.x,outer.center.y-inner.center.y)
        val constant=x*x+y*y-1
        if(constant>=0)return List(72){null}
        return outline(outer).map{p->
            val dx=p.x-outer.center.x;val dy=p.y-outer.center.y;val(u,v)=normalized(dx,dy)
            val quadratic=u*u+v*v;val linear=2*(x*u+y*v);val discriminant=linear*linear-4*quadratic*constant
            if(quadratic<1e-12||discriminant<0)return@map null
            val intersection=(-linear+sqrt(discriminant))/(2*quadratic)
            if(!intersection.isFinite()||intersection !in 0.0..1.0)return@map null
            val middle=(1+intersection)/2
            Point(outer.center.x+middle*dx,outer.center.y+middle*dy)
        }
    }
    private fun overlap(a:List<FramePoint>,b:List<FramePoint>):Double {
        fun box(p:List<FramePoint>)=listOf(p.minOf{it.x},p.minOf{it.y},p.maxOf{it.x},p.maxOf{it.y})
        val x=box(a);val y=box(b);val intersection=max(0.0,min(x[2],y[2])-max(x[0],y[0]))*max(0.0,min(x[3],y[3])-max(x[1],y[1]))
        return intersection/((x[2]-x[0])*(x[3]-x[1])+(y[2]-y[0])*(y[3]-y[1])-intersection)
    }
    companion object {
        const val PREDICTOR_ID="opencv-camera-upright-numbers-v28"
        private val loaded:Boolean by lazy{try{OpenCVLoader.initLocal()}catch(error:LinkageError){false}}
    }
}
