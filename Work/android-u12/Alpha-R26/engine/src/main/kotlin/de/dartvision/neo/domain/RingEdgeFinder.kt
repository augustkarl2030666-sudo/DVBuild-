package de.dartvision.neo.domain

import kotlin.math.*

data class RingEdgeSample(val point:FramePoint,val rayIndex:Int) {
    init { require(point.x.isFinite()&&point.y.isFinite()&&rayIndex in 0..71) }
}

/** An anonymous image conic. No ring identity, board profile or orientation. */
class ImageEllipse(val center:FramePoint,val axisA:Double,val axisB:Double,val angle:Double) {
    init {
        require(center.x.isFinite() && center.y.isFinite() && angle.isFinite())
        require(axisA.isFinite() && axisB.isFinite() && axisA > 0 && axisB > 0)
    }
    private val angleCosine = cos(angle)
    private val angleSine = sin(angle)
    private val axisASquared = axisA * axisA
    private val axisBSquared = axisB * axisB

    /** Continuous minimum of 1+g dot (point-origin), not a polygon sample.
     * A small downward floating-point margin avoids rounding a borderline
     * denominator into the accepted range; it is not a physical error bound.
     */
    fun minimumProjectiveDenominator(origin:FramePoint,gx:Double,gy:Double):Double {
        require(listOf(center.x,center.y,axisA,axisB,angle,origin.x,origin.y,gx,gy).all{it.isFinite()}&&axisA>0&&axisB>0)
        val c=angleCosine;val s=angleSine
        val constant=1+gx*(center.x-origin.x)+gy*(center.y-origin.y)
        val amplitude=hypot(axisA*(gx*c+gy*s),axisB*(-gx*s+gy*c))
        val margin=32*Math.ulp(max(1.0,max(abs(constant),abs(amplitude))))
        return constant-amplitude-margin
    }
    fun outline(): List<FramePoint> = List(OUTLINE_SIZE) { index -> outlinePoint(index, ::FramePoint) }

    internal fun samplesInsideImage(width: Int, height: Int): Boolean {
        val right = width - 2.0
        val bottom = height - 2.0
        return outlineCosines.indices.all { index ->
            outlinePoint(index) { x, y -> x >= 1.0 && x <= right && y >= 1.0 && y <= bottom }
        }
    }

    private inline fun <T> outlinePoint(index: Int, usePoint: (Double, Double) -> T): T {
        val x = axisA * outlineCosines[index]
        val y = axisB * outlineSines[index]
        return usePoint(center.x + x * angleCosine - y * angleSine, center.y + x * angleSine + y * angleCosine)
    }
    fun contains(point: FramePoint): Boolean {
        val dx = point.x - center.x
        val dy = point.y - center.y
        val x = (angleCosine * dx + angleSine * dy) / axisA
        val y = (-angleSine * dx + angleCosine * dy) / axisB
        return x * x + y * y < 1.0
    }
    internal fun radiusFrom(origin: FramePoint, dx: Double, dy: Double): Double? {
        val x = origin.x - center.x
        val y = origin.y - center.y
        val u = (x * angleCosine + y * angleSine) / axisA
        val v = (-x * angleSine + y * angleCosine) / axisB
        val du = (dx * angleCosine + dy * angleSine) / axisA
        val dv = (-dx * angleSine + dy * angleCosine) / axisB
        val constant = u * u + v * v - 1
        val quadratic = du * du + dv * dv
        if (constant >= 0 || quadratic <= 0) return null
        val halfLinear = u * du + v * dv
        return ((-halfLinear + sqrt(halfLinear * halfLinear - quadratic * constant)) / quadratic)
            .takeIf { it.isFinite() && it > 0 }
    }
    /** First-order normal distance (Sampson approximation), in analysis pixels. */
    fun normalResidual(p:FramePoint):Double {
        val dx=p.x-center.x;val dy=p.y-center.y
        val x=angleCosine*dx+angleSine*dy;val y=-angleSine*dx+angleCosine*dy
        val aa=axisASquared;val bb=axisBSquared
        val gradient=2*hypot(x/aa,y/bb)
        return if(gradient>1e-12)abs(x*x/aa+y*y/bb-1)/gradient else Double.POSITIVE_INFINITY
    }

    private companion object {
        const val OUTLINE_SIZE = 72
        val outlineCosines = DoubleArray(OUTLINE_SIZE) { cos(it * 2 * PI / OUTLINE_SIZE) }
        val outlineSines = DoubleArray(OUTLINE_SIZE) { sin(it * 2 * PI / OUTLINE_SIZE) }
    }
}
data class RingEdgeEstimate(val ellipse:ImageEllipse,val fitRayCount:Int,val checkRayCount:Int,
    val checkMedianNormalResidualPixels:Double,val checkP95NormalResidualPixels:Double)

/** Deterministic bounded consensus. Even rays fit; odd rays only check the selected model.
 * A low residual without distributed angular support never proves a closed ring.
 */
object EllipseEdgeFitter {
    internal const val TOLERANCE=1.25
    fun fit(width:Int,height:Int,samples:List<RingEdgeSample>,origin:FramePoint,diagnostic:((String)->Unit)?=null):RingEdgeEstimate? {
        require(width in 1..320&&height in 1..320&&samples.size<=432)
        require(origin.x.isFinite()&&origin.y.isFinite())
        require(samples.all{it.point.x in 0.0..(width-1.0)&&it.point.y in 0.0..(height-1.0)})
        val training=samples.filter{it.rayIndex%2==0}
        // groupBy preserves the first occurrence of every ray. Keep that order
        // for the residual sum and for the subsequent conic refinement.
        val trainingRays = training.groupBy { it.rayIndex }.values
        val checkRays = samples.filter { it.rayIndex % 2 == 1 }.groupBy { it.rayIndex }.values
        diagnostic?.invoke("ring samples=${samples.size} fitRays=${trainingRays.size} checkRays=${checkRays.size}")
        if(trainingRays.size<18||checkRays.size<18)return null
        val groups=(0..4).map{g->training.filter{it.rayIndex*5/72==g}}
        if(groups.any{it.isEmpty()})return null
        val scale=max(width,height).toDouble()/2
        var random=0x2E11L
        fun index(size:Int):Int { random=(random*1664525+1013904223) and 0xffffffffL;return ((random ushr 8)%size).toInt() }
        var best:ImageEllipse?=null;var bestCount=0;var bestError=Double.POSITIVE_INFINITY
        repeat(256){
            val e=solve(groups.map{it[index(it.size)].point},origin,scale)?:return@repeat
            if(!bounded(e,width,height))return@repeat
            var count = 0
            var error = 0.0
            forEachInlier(e, trainingRays) { _, residual ->
                count++
                error += residual
            }
            if(count>bestCount||count==bestCount&&error<bestError){best=e;bestCount=count;bestError=error}
        }
        var ellipse=best?:return null
        diagnostic?.invoke("ring best fit=$bestCount center=${ellipse.center} axes=${ellipse.axisA},${ellipse.axisB}")
        if(bestCount<18)return null
        repeat(3){
            val points = buildList { forEachInlier(ellipse, trainingRays) { sample, _ -> add(sample.point) } }
            ellipse=solve(points,origin,scale)?:return null
            if(!bounded(ellipse,width,height))return null
        }
        val fit = buildList { forEachInlier(ellipse, trainingRays) { sample, _ -> add(sample) } }
        val check = ArrayList<RingEdgeSample>(checkRays.size)
        val errors = ArrayList<Double>(checkRays.size)
        forEachInlier(ellipse, checkRays) { sample, residual ->
            check.add(sample)
            errors.add(residual)
        }
        diagnostic?.invoke("ring refined fit=${fit.map{it.rayIndex}} check=${check.map{it.rayIndex}} center=${ellipse.center} axes=${ellipse.axisA},${ellipse.axisB}")
        if(!distributed(fit,origin)||!distributed(check,origin))return null
        errors.sort()
        return RingEdgeEstimate(ellipse,fit.size,check.size,errors[errors.size/2],errors[ceil(errors.size*.95).toInt().coerceIn(1,errors.size)-1])
    }

    private inline fun forEachInlier(
        ellipse: ImageEllipse,
        rays: Collection<List<RingEdgeSample>>,
        useInlier: (RingEdgeSample, Double) -> Unit,
    ) {
        for (samples in rays) {
            var closest: RingEdgeSample? = null
            var minimum = Double.POSITIVE_INFINITY
            for (sample in samples) {
                val residual = ellipse.normalResidual(sample.point)
                if (residual < minimum) {
                    closest = sample
                    minimum = residual
                }
            }
            if (closest != null && minimum <= TOLERANCE) useInlier(closest, minimum)
        }
    }
    internal fun distributed(samples:List<RingEdgeSample>,origin:FramePoint):Boolean {
        if(samples.size<18||(0..3).any{q->samples.count{it.rayIndex/18==q}<3})return false
        val actualAngles=samples.map{((atan2(it.point.y-origin.y,it.point.x-origin.x)+2*PI)%(2*PI))*180/PI}.sorted()
        if(actualAngles.map{it.roundToInt()}.distinct().size<18)return false
        if(actualAngles.indices.maxOf{i->if(i==actualAngles.lastIndex)actualAngles.first()+360-actualAngles[i] else actualAngles[i+1]-actualAngles[i]}>80)return false
        val indices=samples.map{it.rayIndex/2}.sorted()
        val maxGap=indices.indices.maxOf{i->if(i==indices.lastIndex)indices.first()+36-indices[i] else indices[i+1]-indices[i]}
        return maxGap<=8
    }
    private fun bounded(e:ImageEllipse,w:Int,h:Int)=
        min(e.axisA,e.axisB)>=8&&max(e.axisA,e.axisB)<=max(w,h)&&min(e.axisA,e.axisB)/max(e.axisA,e.axisB)>=.25&&
            e.samplesInsideImage(w,h)
    private fun solve(points:List<FramePoint>,origin:FramePoint,scale:Double):ImageEllipse? {
        if(points.size<5)return null
        val a=Array(5){DoubleArray(6)}
        for(p in points){
            val x=(p.x-origin.x)/scale;val y=(p.y-origin.y)/scale;val row=doubleArrayOf(x*x,x*y,y*y,x,y)
            for(i in 0..4){for(j in 0..4)a[i][j]+=row[i]*row[j];a[i][5]+=row[i]}
        }
        for(i in 0..4){
            val pivot=(i..4).maxBy{abs(a[it][i])};if(abs(a[pivot][i])<1e-10)return null
            val tmp=a[i];a[i]=a[pivot];a[pivot]=tmp
            val d=a[i][i];for(k in i..5)a[i][k]/=d
            for(j in 0..4)if(j!=i){val f=a[j][i];for(k in i..5)a[j][k]-=f*a[i][k]}
        }
        val (aa,b,cc,d,e)=DoubleArray(5){a[it][5]}
        val det=4*aa*cc-b*b;if(aa<=0||cc<=0||det<=1e-10)return null
        val x=(b*e-2*cc*d)/det;val y=(b*d-2*aa*e)/det
        val k=1+aa*x*x+b*x*y+cc*y*y
        val eigen=sqrt((aa-cc).pow(2)+b*b);val l1=(aa+cc+eigen)/2;val l2=(aa+cc-eigen)/2
        if(k<=0||l2<=0)return null
        val values=listOf(x,y,k,l1,l2);if(values.any{!it.isFinite()})return null
        return ImageEllipse(FramePoint(origin.x+x*scale,origin.y+y*scale),sqrt(k/l1)*scale,sqrt(k/l2)*scale,.5*atan2(b,aa-cc))
    }
}

/** Measures actual radial-facing gradient peaks near a coarse proposal.
 * Two search bands are anonymous; neither is labelled triple or double.
 */
object RingEdgeFinder {
    fun find(width:Int,height:Int,pixels:ByteArray,coarseOutline:List<FramePoint>,diagnostic:((String)->Unit)?=null):List<RingEdgeEstimate> {
        require(width in 1..320&&height in 1..320&&pixels.size==width*height)
        require(coarseOutline.size==72&&coarseOutline.all{it.x.isFinite()&&it.y.isFinite()&&it.x in 0.0..(width-1.0)&&it.y in 0.0..(height-1.0)})
        val origin=FramePoint(coarseOutline.map{it.x}.average(),coarseOutline.map{it.y}.average())
        fun gray(x:Double,y:Double):Double? {
            if(x<1||y<1||x>width-2||y>height-2)return null
            val ix=floor(x).toInt();val iy=floor(y).toInt();val fx=x-ix;val fy=y-iy
            fun at(xx:Int,yy:Int)=(pixels[yy*width+xx].toInt() and 255).toDouble()
            return (1-fy)*((1-fx)*at(ix,iy)+fx*at(ix+1,iy))+fy*((1-fx)*at(ix,iy+1)+fx*at(ix+1,iy+1))
        }
        // The proposal is deliberately coarse: center/axis error can put a
        // real edge below .80 on one side. Expand sampling, not support gates.
        return listOf(.45 to .78,.70 to 1.14).mapNotNull{(low,high)->
            val samples=mutableListOf<RingEdgeSample>()
            for(ray in 0 until 72){
                val p=coarseOutline[ray*coarseOutline.size/72];val dx=p.x-origin.x;val dy=p.y-origin.y;val length=hypot(dx,dy)
                if(length<10)continue
                val ux=dx/length;val uy=dy/length
                val peaks=mutableListOf<Pair<FramePoint,Double>>()
                for(step in ceil(low*length).toInt()..floor(high*length).toInt()){
                    val x=origin.x+ux*step;val y=origin.y+uy*step
                    val left=gray(x-1,y)?:continue;val right=gray(x+1,y)?:continue
                    val top=gray(x,y-1)?:continue;val bottom=gray(x,y+1)?:continue
                    val gx=right-left;val gy=bottom-top;val norm=hypot(gx,gy)
                    if(norm>=25&&abs(gx*ux+gy*uy)/norm>=.80)peaks.add(FramePoint(x,y) to abs(gx*ux+gy*uy))
                }
                val selected=mutableListOf<FramePoint>()
                for((point,_) in peaks.sortedByDescending{it.second}){
                    if(selected.none{hypot(it.x-point.x,it.y-point.y)<3})selected.add(point)
                    if(selected.size==3)break
                }
                samples.addAll(selected.map{RingEdgeSample(it,ray)})
            }
            EllipseEdgeFitter.fit(width,height,samples,origin,diagnostic)
        }
    }
}
