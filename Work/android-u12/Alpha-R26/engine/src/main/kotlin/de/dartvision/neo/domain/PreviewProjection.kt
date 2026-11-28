package de.dartvision.neo.domain

import kotlin.math.abs

/** Per-frame software mapping only; not a board calibration, lens model or zoom capture proof. */
class PreviewProjection private constructor(
    val geometry:FrameGeometry,val viewWidth:Int,val viewHeight:Int,val generationId:Long,
    private val forward:Matrix3,private val inverse:Matrix3
) {
    fun bufferToView(point:FramePoint,requiredGeneration:Long):FramePoint? {
        if(requiredGeneration!=generationId||geometry.toUpright(point)==null)return null
        return forward.map(point)?.let(::withinView)
    }
    fun viewToBuffer(point:FramePoint,requiredGeneration:Long):FramePoint? {
        if(requiredGeneration!=generationId||withinView(point)==null)return null
        val raw=inverse.map(point)?:return null
        return raw.takeIf{geometry.toUpright(it)!=null}
    }
    private fun withinView(point:FramePoint):FramePoint? {
        if(!point.x.isFinite()||!point.y.isFinite())return null
        // Float camera matrices can put a mathematically exact view edge a few subpixels outside.
        if(point.x < -.001||point.x > viewWidth+.001||point.y < -.001||point.y > viewHeight+.001)return null
        return FramePoint(point.x.coerceIn(0.0,viewWidth.toDouble()),point.y.coerceIn(0.0,viewHeight.toDouble()))
    }
    companion object {
        fun fromSensorMatrices(sensorToBuffer:List<Double>,sensorToView:List<Double>,geometry:FrameGeometry,
                               viewWidth:Int,viewHeight:Int,generationId:Long):PreviewProjection? {
            if(viewWidth<=0||viewHeight<=0||generationId<=0)return null
            val buffer=Matrix3.from(sensorToBuffer)?:return null
            val view=Matrix3.from(sensorToView)?:return null
            val inverseBuffer=buffer.inverse()?:return null
            val forward=view*inverseBuffer
            val inverse=forward.inverse()?:return null
            return PreviewProjection(geometry,viewWidth,viewHeight,generationId,forward,inverse)
        }
    }
    private class Matrix3 private constructor(private val m:DoubleArray) {
        fun map(p:FramePoint):FramePoint? {
            if(!p.x.isFinite()||!p.y.isFinite())return null
            val denominator=m[6]*p.x+m[7]*p.y+m[8]
            if(!denominator.isFinite()||abs(denominator)<1e-12)return null
            val x=(m[0]*p.x+m[1]*p.y+m[2])/denominator
            val y=(m[3]*p.x+m[4]*p.y+m[5])/denominator
            return if(x.isFinite()&&y.isFinite())FramePoint(x,y)else null
        }
        operator fun times(other:Matrix3)=Matrix3(DoubleArray(9){index->
            val row=index/3;val col=index%3
            (0..2).sumOf{k->m[row*3+k]*other.m[k*3+col]}
        })
        fun inverse():Matrix3? {
            val (a,b,c)=m.take(3);val(d,e,f)=m.drop(3).take(3);val(g,h,i)=m.drop(6)
            val determinant=a*(e*i-f*h)-b*(d*i-f*g)+c*(d*h-e*g)
            if(!determinant.isFinite()||abs(determinant)<1e-12)return null
            val values=doubleArrayOf(e*i-f*h,c*h-b*i,b*f-c*e,f*g-d*i,a*i-c*g,c*d-a*f,d*h-e*g,b*g-a*h,a*e-b*d)
            for(index in values.indices)values[index]/=determinant
            return if(values.all{it.isFinite()})Matrix3(values)else null
        }
        companion object {
            fun from(values:List<Double>):Matrix3? = if(values.size==9&&values.all{it.isFinite()})Matrix3(values.toDoubleArray())else null
        }
    }
}
