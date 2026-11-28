package de.dartvision.neo.domain

import kotlin.math.*

enum class RingPairState {
    CONSISTENT_UNORIENTED, CENTER_OUTSIDE, DUPLICATE_EDGE, NOT_NESTED,
    POLAR_MISMATCH, METRIC_MISMATCH, HORIZON_NEAR, RADIAL_MISMATCH, DEGENERATE
}

/** Relative units of the largest UNKNOWN observed ring, never a scoring homography. */
class UnorientedRingModel internal constructor(private val center:FramePoint,
    private val gx:Double,private val gy:Double,private val m00:Double,private val m01:Double,private val m11:Double) {
    fun toRingCoordinates(point:FramePoint):FramePoint? {
        if(!point.x.isFinite()||!point.y.isFinite())return null
        val x=point.x-center.x;val y=point.y-center.y;val denominator=1+gx*x+gy*y
        if(!denominator.isFinite()||denominator<=.20)return null
        val u=(m00*x+m01*y)/denominator;val v=m11*y/denominator
        return if(u.isFinite()&&v.isFinite())FramePoint(u,v) else null
    }

    internal fun toImageCoordinates(point: FramePoint): FramePoint? {
        if (!point.x.isFinite() || !point.y.isFinite()) return null
        val y = point.y / m11
        val x = (point.x - m01 * y) / m00
        val denominator = 1 - gx * x - gy * y
        if (!(denominator > 0 && denominator < 5)) return null
        val imageX = center.x + x / denominator
        val imageY = center.y + y / denominator
        return if (imageX.isFinite() && imageY.isFinite()) FramePoint(imageX, imageY) else null
    }

    internal fun minimumDenominator(ellipse: ImageEllipse) = ellipse.minimumProjectiveDenominator(center, gx, gy)
}
class RingPairCheck internal constructor(val state:RingPairState,
    val normalizedPolarMismatch:Double?=null,val normalizedMetricMismatch:Double?=null,
    val radiusRatio:Double?=null,val maxNormalizedRadialError:Double?=null,
    val minimumDenominator:Double?=null,val model:UnorientedRingModel?=null,
    internal val firstIsOuter: Boolean? = null)

/** The four radii are relative to the largest observed edge and published only on agreement. */
class ColorBandProjectionCheck internal constructor(
    val state: RingPairState,
    relativeRadii: List<Double> = emptyList(),
    val maxNormalizedRadialError: Double? = null,
    val minimumDenominator: Double? = null,
    val model: UnorientedRingModel? = null,
) {
    val relativeRadii = java.util.Collections.unmodifiableList(relativeRadii.toList())
}

/** Center-conditioned common-polar/common-metric test, ADR012.
 * The center is independently proposed by lines, not adjusted to force agreement.
 * Scalar diagnostics are model consistency, not independent image/calibration accuracy.
 */
object ProjectiveRingPair {
    /** Edges must be given in the observed order, inside to outside. The two inner
     * members of this list that are not used to construct the model still have to fit it.
     */
    fun checkColorBands(edges: List<ImageEllipse>, independentCenter: FramePoint): ColorBandProjectionCheck {
        require(edges.size == 4)
        val anchor = check(edges.first(), edges.last(), independentCenter)
        val model = anchor.model ?: return ColorBandProjectionCheck(anchor.state)
        for (index in 0 until edges.lastIndex) {
            val adjacent = check(edges[index], edges[index + 1], independentCenter)
            if (adjacent.model == null) return ColorBandProjectionCheck(adjacent.state)
            if (adjacent.firstIsOuter == true) return ColorBandProjectionCheck(RingPairState.NOT_NESTED)
        }

        val minimum = edges.minOf(model::minimumDenominator)
        if (!minimum.isFinite() || minimum <= .20) {
            return ColorBandProjectionCheck(RingPairState.HORIZON_NEAR, minimumDenominator = minimum.takeIf(Double::isFinite))
        }
        val radii = mutableListOf<Double>()
        var maxError = 0.0
        for ((index, edge) in edges.withIndex()) {
            val projected = edge.outline().map { point ->
                val mapped = model.toRingCoordinates(point)
                    ?: return ColorBandProjectionCheck(RingPairState.HORIZON_NEAR, minimumDenominator = minimum)
                hypot(mapped.x, mapped.y)
            }
            val low = projected.min()
            val high = projected.max()
            val radius = when (index) {
                0 -> anchor.radiusRatio!!
                edges.lastIndex -> 1.0
                else -> (low + high) / 2
            }
            // Preserve the observed inside-to-outside order in the shared model.
            if (radii.isNotEmpty() && radius <= radii.last()) return ColorBandProjectionCheck(RingPairState.NOT_NESTED)
            radii.add(radius)
            maxError = max(maxError, max(abs(low - radius), abs(high - radius)))
        }
        return if (maxError > .05) {
            ColorBandProjectionCheck(RingPairState.RADIAL_MISMATCH, maxNormalizedRadialError = maxError, minimumDenominator = minimum)
        } else {
            ColorBandProjectionCheck(RingPairState.CONSISTENT_UNORIENTED, radii, maxError, minimum, model)
        }
    }

    private data class Matrix(val xx:Double,val xy:Double,val yy:Double) {
        val trace get()=xx+yy
        fun positive():Boolean {
            if(!listOf(xx,xy,yy,trace).all{it.isFinite()}||xx<=0||yy<=0||trace<=0)return false
            return (xx/trace)*(yy/trace)-(xy/trace).pow(2)>1e-8
        }
    }
    private data class Conic(val q:Matrix,val gx:Double,val gy:Double) {
        val metric get()=Matrix(q.xx+gx*gx,q.xy+gx*gy,q.yy+gy*gy)
    }
    fun check(first:ImageEllipse,second:ImageEllipse,independentCenter:FramePoint):RingPairCheck {
        require(independentCenter.x.isFinite()&&independentCenter.y.isFinite())
        require(listOf(first,second).all{e->listOf(e.center.x,e.center.y,e.axisA,e.axisB,e.angle).all{it.isFinite()}&&e.axisA>0&&e.axisB>0})
        fun conic(e:ImageEllipse):Conic? {
            val c=cos(e.angle);val s=sin(e.angle);val ia=1/(e.axisA*e.axisA);val ib=1/(e.axisB*e.axisB)
            val a=Matrix(c*c*ia+s*s*ib,c*s*(ia-ib),s*s*ia+c*c*ib)
            val x=independentCenter.x-e.center.x;val y=independentCenter.y-e.center.y
            val k=1-(a.xx*x*x+2*a.xy*x*y+a.yy*y*y)
            if(!k.isFinite()||k<=1e-8)return null
            return Conic(Matrix(a.xx/k,a.xy/k,a.yy/k),-(a.xx*x+a.xy*y)/k,-(a.xy*x+a.yy*y)/k)
        }
        val a=conic(first)?:return RingPairCheck(RingPairState.CENTER_OUTSIDE)
        val b=conic(second)?:return RingPairCheck(RingPairState.CENTER_OUTSIDE)
        val s1=a.metric;val s2=b.metric
        if(!s1.positive()||!s2.positive())return RingPairCheck(RingPairState.DEGENERATE)
        val polar=hypot(a.gx-b.gx,a.gy-b.gy)*max(max(first.axisA,first.axisB),max(second.axisA,second.axisB))
        val metric=sqrt((s1.xx/s1.trace-s2.xx/s2.trace).pow(2)+2*(s1.xy/s1.trace-s2.xy/s2.trace).pow(2)+(s1.yy/s1.trace-s2.yy/s2.trace).pow(2))
        val ratio=sqrt(min(s1.trace,s2.trace)/max(s1.trace,s2.trace))
        if(!listOf(polar,metric,ratio).all{it.isFinite()})return RingPairCheck(RingPairState.DEGENERATE)
        fun fail(state:RingPairState)=RingPairCheck(state,polar,metric,ratio)
        if(ratio>.99)return fail(RingPairState.DUPLICATE_EDGE)
        if(polar>.08)return fail(RingPairState.POLAR_MISMATCH)
        if(metric>.04)return fail(RingPairState.METRIC_MISMATCH)
        val firstOuter=s1.trace<s2.trace
        val outer=if(firstOuter)first else second;val inner=if(firstOuter)second else first
        fun level(e:ImageEllipse,p:FramePoint):Double {
            val dx=p.x-e.center.x;val dy=p.y-e.center.y;val c=cos(e.angle);val s=sin(e.angle)
            return ((c*dx+s*dy)/e.axisA).pow(2)+((-s*dx+c*dy)/e.axisB).pow(2)
        }
        if(inner.outline().any{level(outer,it)>=.999})return fail(RingPairState.NOT_NESTED)
        val gx=(a.gx+b.gx)/2;val gy=(a.gy+b.gy)/2
        val trace=min(s1.trace,s2.trace)
        val shared=Matrix((s1.xx/s1.trace+s2.xx/s2.trace)*trace/2,
            (s1.xy/s1.trace+s2.xy/s2.trace)*trace/2,(s1.yy/s1.trace+s2.yy/s2.trace)*trace/2)
        if(!shared.positive())return fail(RingPairState.DEGENERATE)
        val m00=sqrt(shared.xx);val m01=shared.xy/m00;val m11=sqrt(shared.yy-m01*m01)
        if(!listOf(m00,m01,m11).all{it.isFinite()}||m11<=0)return fail(RingPairState.DEGENERATE)
        val minimum=listOf(first,second).minOf{it.minimumProjectiveDenominator(independentCenter,gx,gy)}
        if(!minimum.isFinite()||minimum<=.20)return RingPairCheck(RingPairState.HORIZON_NEAR,polar,metric,ratio,minimumDenominator=minimum.takeIf{it.isFinite()})
        val model=UnorientedRingModel(independentCenter,gx,gy,m00,m01,m11)
        val errors=listOf(outer to 1.0,inner to ratio).flatMap{(e,r)->e.outline().map{p->
            val q=model.toRingCoordinates(p)?:return RingPairCheck(RingPairState.HORIZON_NEAR,polar,metric,ratio,minimumDenominator=minimum)
            abs(hypot(q.x,q.y)-r)
        }}
        val error=errors.max()
        return if(error>.05)RingPairCheck(RingPairState.RADIAL_MISMATCH,polar,metric,ratio,error,minimum)
        else RingPairCheck(RingPairState.CONSISTENT_UNORIENTED,polar,metric,ratio,error,minimum,model,firstOuter)
    }
}
