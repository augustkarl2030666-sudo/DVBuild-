package de.dartvision.neo.domain

import org.junit.Assert.*
import org.junit.Test

/** Synthetic transform fixtures only. They do not validate a lens or physical dartboard. */
class PreviewProjectionTest {
    private val geometry=FrameGeometry(500,400,FrameCrop(50,40,450,360),90)
    private val sensorToBuffer=listOf(.5,0.0,0.0,0.0,.5,0.0,0.0,0.0,1.0)
    // Clockwise rotation of the crop, uniform .625 scale, top/bottom letterboxes of 25px.
    private val sensorToView=listOf(0.0,-.3125,225.0,.3125,0.0,-6.25,0.0,0.0,1.0)
    private fun projection()=PreviewProjection.fromSensorMatrices(sensorToBuffer,sensorToView,geometry,200,300,7)!!
    private fun point(x:Double,y:Double,actual:FramePoint?){
        assertNotNull(actual);assertEquals(x,actual!!.x,1e-7);assertEquals(y,actual.y,1e-7)
    }
    @Test fun nonzeroCropRotationAndLetterboxUseActualMatrices(){
        val p=projection()
        point(200.0,25.0,p.bufferToView(FramePoint(50.0,40.0),7))
        point(0.0,275.0,p.bufferToView(FramePoint(450.0,360.0),7))
        point(100.0,150.0,p.bufferToView(FramePoint(250.0,200.0),7))
    }
    @Test fun inverseRejectsLetterboxAndRoundTripsInteriorPoints(){
        val p=projection()
        assertNull(p.viewToBuffer(FramePoint(100.0,10.0),7))
        assertNull(p.viewToBuffer(FramePoint(100.0,290.0),7))
        listOf(FramePoint(100.0,80.0),FramePoint(250.0,200.0),FramePoint(400.0,320.0)).forEach{a->
            val b=p.viewToBuffer(p.bufferToView(a,7)!!,7)!!;point(a.x,a.y,b)
        }
    }
    @Test fun staleGenerationOutsideCropAndNonfiniteCoordinatesAreRejected(){
        val p=projection()
        assertNull(p.bufferToView(FramePoint(250.0,200.0),8))
        assertNull(p.viewToBuffer(FramePoint(100.0,150.0),6))
        assertNull(p.bufferToView(FramePoint(0.0,0.0),7))
        assertNull(p.viewToBuffer(FramePoint(201.0,100.0),7))
        assertNull(p.bufferToView(FramePoint(Double.NaN,100.0),7))
    }
    @Test fun invalidOrSingularMatricesNeverBecomeAProjection(){
        val zero=List(9){0.0}
        assertNull(PreviewProjection.fromSensorMatrices(zero,sensorToView,geometry,200,300,7))
        assertNull(PreviewProjection.fromSensorMatrices(sensorToBuffer,zero,geometry,200,300,7))
        assertNull(PreviewProjection.fromSensorMatrices(listOf(1.0),sensorToView,geometry,200,300,7))
        assertNull(PreviewProjection.fromSensorMatrices(sensorToBuffer,sensorToView.map{Double.NaN},geometry,200,300,7))
        assertNull(PreviewProjection.fromSensorMatrices(sensorToBuffer,sensorToView,geometry,0,300,7))
        assertNull(PreviewProjection.fromSensorMatrices(sensorToBuffer,sensorToView,geometry,200,300,0))
    }
    @Test fun snapshotDoesNotAliasMutableCameraMatrices(){
        val source=sensorToBuffer.toMutableList();val target=sensorToView.toMutableList()
        val p=PreviewProjection.fromSensorMatrices(source,target,geometry,200,300,7)!!
        source.fill(0.0);target.fill(0.0)
        point(100.0,150.0,p.bufferToView(FramePoint(250.0,200.0),7))
    }
    @Test fun mirroredMappingAndTargetClippingAreExplicit(){
        val g=FrameGeometry(100,100,FrameCrop(0,0,100,100),0)
        val identity=listOf(1.0,0.0,0.0,0.0,1.0,0.0,0.0,0.0,1.0)
        val mirror=listOf(-1.0,0.0,100.0,0.0,1.0,0.0,0.0,0.0,1.0)
        val p=PreviewProjection.fromSensorMatrices(identity,mirror,g,100,100,1)!!
        point(80.0,30.0,p.bufferToView(FramePoint(20.0,30.0),1))
        val clip=PreviewProjection.fromSensorMatrices(identity,identity,g,50,50,1)!!
        assertNull(clip.bufferToView(FramePoint(75.0,20.0),1))
    }
}
