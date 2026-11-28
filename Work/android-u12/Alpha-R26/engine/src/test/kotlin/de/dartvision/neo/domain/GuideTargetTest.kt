package de.dartvision.neo.domain

import kotlin.math.abs
import org.junit.Test

class GuideTargetTest {
    private val identity=listOf(1.0,0.0,0.0,0.0,1.0,0.0,0.0,0.0,1.0)
    private fun eq(expected: Double,actual:Double){check(abs(expected-actual)<1e-7){"$expected != $actual"}}
    @Test fun originalRatiosAndUnmeasuredFallback() {
        check(GuideTarget.generic(0,100)==null)
        check(GuideTarget.generic(100,0)==null)
        val t=checkNotNull(GuideTarget.generic(200,500));eq(100.0,t.centerX);eq(250.0,t.centerY);eq(82.0,t.radius)
    }
    @Test fun fourRotationsAndBothLetterboxDirections() {
        for(rotation in listOf(0,90,180,270)) for((vw,vh) in listOf(200 to 500,500 to 200,320 to 320)) {
            val geometry=FrameGeometry(480,360,FrameCrop(40,80,440,280),rotation)
            val c=geometry.crop
            val rawWidth=if(rotation%180==0)c.width else c.height
            val rawHeight=if(rotation%180==0)c.height else c.width
            val s=minOf(vw.toDouble()/rawWidth,vh.toDouble()/rawHeight)
            val w=rawWidth*s; val h=rawHeight*s
            val l=(vw-w)/2;val t=(vh-h)/2
            val mapping=when(rotation){
                0 -> listOf(s,0.0,l-s*c.left,0.0,s,t-s*c.top,0.0,0.0,1.0)
                90 -> listOf(0.0,-s,l+s*c.bottom,s,0.0,t-s*c.left,0.0,0.0,1.0)
                180 -> listOf(-s,0.0,l+s*c.right,0.0,-s,t+s*c.bottom,0.0,0.0,1.0)
                else -> listOf(0.0,s,l-s*c.top,-s,0.0,t+s*c.right,0.0,0.0,1.0)
            }
            val p=checkNotNull(PreviewProjection.fromSensorMatrices(identity,mapping,geometry,vw,vh,7))
            val target=checkNotNull(GuideTarget.fromProjection(p,7))
            eq(l+w/2,target.centerX);eq(t+h/2,target.centerY);eq(minOf(w*.41,h*.42),target.radius)
            check(target.centerX-target.radius>=l-1e-7&&target.centerX+target.radius<=l+w+1e-7)
            check(target.centerY-target.radius>=t-1e-7&&target.centerY+target.radius<=t+h+1e-7)
            check(GuideTarget.fromProjection(p,8)==null)
        }
    }
    @Test fun clippedAndSkewedProjectionDoesNotClaimVisibleRectangle(){
        val g=FrameGeometry(100,100,FrameCrop(0,0,100,100),0)
        val skew=checkNotNull(PreviewProjection.fromSensorMatrices(identity,listOf(1.0,.2,0.0,0.0,1.0,0.0,0.0,0.0,1.0),g,120,100,1))
        check(GuideTarget.fromProjection(skew,1)==null)
        val clipped=checkNotNull(PreviewProjection.fromSensorMatrices(identity,identity,g,50,100,1))
        check(GuideTarget.fromProjection(clipped,1)==null)
        val mirror=checkNotNull(PreviewProjection.fromSensorMatrices(identity,listOf(-1.0,0.0,100.0,0.0,1.0,0.0,0.0,0.0,1.0),g,100,100,1))
        val result=checkNotNull(GuideTarget.fromProjection(mirror,1));eq(50.0,result.centerX);eq(50.0,result.centerY);eq(41.0,result.radius)
    }
}
