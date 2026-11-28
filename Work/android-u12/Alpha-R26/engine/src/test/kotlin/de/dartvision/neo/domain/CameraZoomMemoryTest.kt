package de.dartvision.neo.domain

import org.junit.Test

class CameraZoomMemoryTest {
    @Test fun confirmedSameCameraRestores() {
        val m=CameraZoomMemory()
        check(m.confirm("back",1.25f,1.25f))
        check(m.restoreTarget("back",1f,4f)==1.25f)
        check(m.restoreTarget("back",1f,4f)==1.25f)
    }
    @Test fun latestChoiceSurvivesRebindBeforeConfirmation() {
        val memory = CameraZoomMemory()
        check(memory.confirm("back", 1.25f, 1.25f))
        memory.rememberRequest("back", 1.5f)
        memory.rememberRequest("back", 1.75f)
        check(memory.hasTarget && memory.restoreTarget("back", 1f, 4f) == 1.75f)
        check(memory.confirm("back", 1.75f, 1.75f))
        check(memory.latestRequest("back") == null)
        check(memory.restoreTarget("back", 1f, 4f) == 1.75f)
    }
    @Test fun failedOrMismatchedConfirmationDoesNotPersist() {
        val m=CameraZoomMemory()
        check(m.confirm("back",2f,2f))
        check(!m.confirm("back",3f,2f))
        check(m.restoreTarget("back",1f,4f)==null)
        check(!m.confirm("back",2f,null))
    }
    @Test fun differentCameraInvalidatesMemory() {
        val m=CameraZoomMemory();m.confirm("back",2f,2f)
        check(m.restoreTarget("front",1f,4f)==null)
        check(m.restoreTarget("back",1f,4f)==null)
    }
    @Test fun unsupportedRangeDoesNotClamp() {
        val m=CameraZoomMemory();m.confirm("back",2f,2f)
        check(m.restoreTarget("back",1f,1.5f)==null)
        check(m.restoreTarget("back",1f,4f)==null)
    }
    @Test fun externalZoomChangeInvalidatesMemory() {
        val m=CameraZoomMemory();m.confirm("back",2f,2f)
        m.observedChange("back",2f);check(m.restoreTarget("back",1f,4f)==2f)
        m.observedChange("back",1f);check(m.restoreTarget("back",1f,4f)==null)
    }
    @Test fun normalStopClearsMemory() {
        val m=CameraZoomMemory();m.confirm("back",2f,2f);m.clear()
        check(m.restoreTarget("back",1f,4f)==null)
    }
    @Test fun rejectsNonfiniteAndInvalidRanges() {
        val m=CameraZoomMemory()
        for(v in listOf(Float.NaN,Float.POSITIVE_INFINITY,0f,-1f))check(!m.confirm("back",v,v))
        check(!m.confirm("",2f,2f))
        for((lo,hi) in listOf(0f to 4f,3f to 1f,Float.NaN to 4f,1f to Float.POSITIVE_INFINITY)){
            m.confirm("back",2f,2f);check(m.restoreTarget("back",lo,hi)==null)
        }
    }
}
