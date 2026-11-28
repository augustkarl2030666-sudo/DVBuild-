package de.dartvision.neo.domain

import java.nio.ByteBuffer

data class FramePoint(val x:Double,val y:Double)
data class FrameCrop(val left:Int,val top:Int,val right:Int,val bottom:Int) {
    init { require(left>=0&&top>=0&&right>left&&bottom>top) }
    val width get()=right-left
    val height get()=bottom-top
    fun contains(other: FrameCrop): Boolean =
        other.left >= left && other.top >= top && other.right <= right && other.bottom <= bottom

    fun contains(point: FramePoint): Boolean =
        point.x.isFinite() && point.y.isFinite() && point.x >= left && point.y >= top && point.x <= right && point.y <= bottom
}

/** Continuous buffer-edge coordinates -> upright normalized crop, NOT PreviewView coordinates. */
data class FrameGeometry(val width:Int,val height:Int,val crop:FrameCrop,val rotationDegrees:Int) {
    init { require(width>0&&height>0&&crop.right<=width&&crop.bottom<=height);require(rotationDegrees in listOf(0,90,180,270)) }
    fun toUpright(pixel:FramePoint):FramePoint? {
        if(!crop.contains(pixel))return null
        val u=(pixel.x-crop.left)/crop.width;val v=(pixel.y-crop.top)/crop.height
        return when(rotationDegrees){
            0->FramePoint(u,v);90->FramePoint(1-v,u);180->FramePoint(1-u,1-v);else->FramePoint(v,1-u)
        }
    }
    fun toBuffer(upright:FramePoint):FramePoint? {
        if(!upright.x.isFinite()||!upright.y.isFinite()||upright.x !in 0.0..1.0||upright.y !in 0.0..1.0)return null
        val (x,y)=upright
        val raw=when(rotationDegrees){0->upright;90->FramePoint(y,1-x);180->FramePoint(1-x,1-y);else->FramePoint(1-y,x)}
        return FramePoint(crop.left+raw.x*crop.width,crop.top+raw.y*crop.height)
    }
}

/** Metadata only. zoomStateRatio is NOT per-image capture evidence; no pixels escape the analyzer. */
data class FramePacket(val cameraId:String,val timestampNs:Long,val frameId:Long,val generationId:Long,
                       val geometry:FrameGeometry,val zoomStateRatio:Double?,val previewProjection:PreviewProjection?=null) {
    init {
        require(cameraId.isNotBlank()&&timestampNs>=0&&frameId>0&&generationId>0)
        require(zoomStateRatio==null||zoomStateRatio.isFinite()&&zoomStateRatio>0)
        require(previewProjection==null||previewProjection.generationId==generationId&&previewProjection.geometry==geometry)
    }
}

/** Synchronized configuration lease. A posted result is usable only while its generation is current. */
class FrameSequence {
    private var generation=0L
    private var active=false
    private var sequence=0L
    private var lastTimestamp=-1L
    private var lastConfiguration:Triple<String,FrameGeometry,Double?>?=null
    @Synchronized fun begin():Long { generation++;active=true;lastTimestamp=-1;lastConfiguration=null;return generation }
    @Synchronized fun stop(){generation++;active=false;lastTimestamp=-1;lastConfiguration=null}
    @Synchronized fun current():Long? = generation.takeIf{active}
    @Synchronized fun isCurrent(id:Long):Boolean = active&&id==generation
    @Synchronized fun packet(request:Long,cameraId:String,timestampNs:Long,geometry:FrameGeometry,zoomStateRatio:Double?):FramePacket? {
        if(!isCurrent(request)||timestampNs<0||timestampNs<=lastTimestamp)return null
        val configuration=Triple(cameraId,geometry,zoomStateRatio)
        // A crop/rotation/logical-camera/zoom-state change also invalidates previously posted work.
        if(lastConfiguration!=null&&lastConfiguration!=configuration)generation++
        val packet=FramePacket(cameraId,timestampNs,++sequence,generation,geometry,zoomStateRatio)
        lastTimestamp=timestampNs;lastConfiguration=configuration
        return packet
    }
}

/** Validate every addressable pixel in the crop, even when the sampler skips some.
 * Android need not map trailing row padding after the last real pixel. */
internal fun coversLumaCrop(buffer:ByteBuffer,rowStride:Int,pixelStride:Int,crop:FrameCrop):Boolean {
    if(rowStride<=0||pixelStride<=0)return false
    val lastX=(crop.right-1L)*pixelStride
    if(lastX>=rowStride)return false
    val last=buffer.position().toLong()+(crop.bottom-1L)*rowStride+lastX
    return last<buffer.limit().toLong()
}

data class LumaStatistics(val mean:Double,val variance:Double,val samples:Int) {
    companion object {
        /** Respect padding, pixel stride, buffer position and crop. Reject truncated planes entirely. */
        fun sample(buffer:ByteBuffer,rowStride:Int,pixelStride:Int,crop:FrameCrop,step:Int=8):LumaStatistics? {
            require(rowStride>0&&pixelStride>0&&step>0)
            if(!coversLumaCrop(buffer,rowStride,pixelStride,crop))return null
            var sum=0L;var squares=0L;var count=0
            for(y in crop.top until crop.bottom step step)for(x in crop.left until crop.right step step){
                val index=buffer.position().toLong()+y.toLong()*rowStride+x.toLong()*pixelStride
                if(index<buffer.position()||index>=buffer.limit())return null
                val value=buffer.get(index.toInt()).toInt() and 255
                sum+=value;squares+=value.toLong()*value;count++
            }
            if(count==0)return null
            val mean=sum.toDouble()/count
            return LumaStatistics(mean,(squares.toDouble()/count-mean*mean).coerceAtLeast(0.0),count)
        }
    }
}

/** Local analyzer-to-publication budget. Never compare a sensor timestamp to this clock.
 * A sub-millisecond remainder schedules expiry immediately rather than rounding up. */
fun remainingProcessingMillis(receivedNs: Long, nowNs: Long, limitNs: Long): Long? {
    if (receivedNs < 0 || nowNs < receivedNs || limitNs <= 0) return null
    val age = nowNs - receivedNs
    if (age >= limitNs) return null
    return (limitNs - age) / 1_000_000
}
