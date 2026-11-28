package de.dartvision.neo.domain

import java.nio.ByteBuffer
import org.junit.Assert.*
import org.junit.Test

/** All image fixtures here are explicitly synthetic, not real camera or dart evidence. */
class FrameContractTest {
    private val geometry=FrameGeometry(640,480,FrameCrop(80,40,560,440),0)
    private fun assertPoint(expected:FramePoint,actual:FramePoint?){
        assertNotNull(actual);assertEquals(expected.x,actual!!.x,1e-9);assertEquals(expected.y,actual.y,1e-9)
    }
    @Test fun cropCornersRotateClockwiseAndRoundTrip(){
        val expected=listOf(FramePoint(0.0,0.0),FramePoint(1.0,0.0),FramePoint(1.0,1.0),FramePoint(0.0,1.0))
        listOf(0,90,180,270).forEachIndexed{i,rotation->
            val g=geometry.copy(rotationDegrees=rotation)
            assertPoint(expected[i],g.toUpright(FramePoint(80.0,40.0)))
            listOf(FramePoint(80.0,40.0),FramePoint(560.0,440.0),FramePoint(320.0,240.0),FramePoint(200.0,350.0)).forEach{p->
                assertPoint(p,g.toBuffer(g.toUpright(p)!!))
            }
        }
    }
    @Test fun rejectsOutsideNonfiniteAndInvalidGeometry(){
        listOf(FramePoint(79.0,100.0),FramePoint(100.0,441.0),FramePoint(Double.NaN,0.0),FramePoint(0.0,Double.POSITIVE_INFINITY)).forEach{assertNull(geometry.toUpright(it))}
        assertNull(geometry.toBuffer(FramePoint(1.01,0.0)))
        assertThrows(IllegalArgumentException::class.java){geometry.copy(rotationDegrees=45)}
        assertThrows(IllegalArgumentException::class.java){geometry.copy(width=100)}
        assertThrows(IllegalArgumentException::class.java){FrameCrop(0,0,0,1)}
    }
    @Test fun stopAndRebindRejectOldGenerationsAndKeepUniqueFrameIds(){
        val s=FrameSequence();val first=s.begin()
        val a=s.packet(first,"back",100,geometry,1.0)!!
        s.stop();assertFalse(s.isCurrent(a.generationId));assertNull(s.packet(first,"back",101,geometry,1.0))
        val second=s.begin();val b=s.packet(second,"back",50,geometry,1.0)!!
        assertTrue(b.frameId>a.frameId);assertTrue(b.generationId>a.generationId)
        assertNull(s.packet(first,"back",102,geometry,1.0));assertTrue(s.isCurrent(b.generationId))
    }
    @Test fun rejectsDuplicateOrOutOfOrderTimestamps(){
        val s=FrameSequence();val token=s.begin()
        assertNotNull(s.packet(token,"back",100,geometry,null))
        assertNull(s.packet(token,"back",100,geometry,null));assertNull(s.packet(token,"back",99,geometry,null))
        assertNull(s.packet(token,"back",-1,geometry,null))
        assertNotNull(s.packet(token,"back",101,geometry,null))
    }
    @Test fun changedCropRotationCameraOrZoomStateInvalidatesPreviousResult(){
        val s=FrameSequence();s.begin()
        var packet=s.packet(s.current()!!,"back",100,geometry,1.0)!!
        val changes=listOf(Triple("back",geometry.copy(rotationDegrees=90),1.0),
            Triple("other",geometry.copy(rotationDegrees=90),1.0),
            Triple("other",geometry.copy(crop=FrameCrop(100,40,560,440),rotationDegrees=90),1.0),
            Triple("other",geometry.copy(crop=FrameCrop(100,40,560,440),rotationDegrees=90),2.0))
        changes.forEachIndexed{i,c->
            val next=s.packet(s.current()!!,c.first,101L+i,c.second,c.third)!!
            assertFalse(s.isCurrent(packet.generationId));assertTrue(s.isCurrent(next.generationId));packet=next
        }
    }
    @Test fun lumaUsesCropPaddingPixelStrideAndBufferPosition(){
        val bytes=ByteArray(50){255.toByte()}
        // Buffer origin 3, row stride 10, pixel stride 2. Crop excludes bright border/padding.
        bytes[3+10+2]=10;bytes[3+10+4]=20;bytes[3+20+2]=30;bytes[3+20+4]=40
        val buffer=ByteBuffer.wrap(bytes).apply{position(3)}
        val result=LumaStatistics.sample(buffer,10,2,FrameCrop(1,1,3,3),1)!!
        assertEquals(4,result.samples);assertEquals(25.0,result.mean,0.0);assertEquals(125.0,result.variance,0.0)
        assertEquals(3,buffer.position())
    }
    @Test fun truncatedPlaneIsRejectedInsteadOfPartialSuccess(){
        assertNull(LumaStatistics.sample(ByteBuffer.wrap(ByteArray(4)),4,1,FrameCrop(0,0,4,2),1))
        assertNull(LumaStatistics.sample(ByteBuffer.allocate(100),2,2,FrameCrop(0,0,3,2),1))
        assertThrows(IllegalArgumentException::class.java){LumaStatistics.sample(ByteBuffer.allocate(1),0,1,FrameCrop(0,0,1,1))}
    }
    @Test fun invalidMetadataCannotBecomeAFramePacket(){
        assertThrows(IllegalArgumentException::class.java){FramePacket("",0,1,1,geometry,1.0)}
        assertThrows(IllegalArgumentException::class.java){FramePacket("back",0,1,1,geometry,Double.NaN)}
        assertThrows(IllegalArgumentException::class.java){FramePacket("back",-1,1,1,geometry,1.0)}
    }
}
