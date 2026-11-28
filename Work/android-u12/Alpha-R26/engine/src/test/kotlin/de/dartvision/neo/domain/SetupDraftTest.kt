package de.dartvision.neo.domain

import kotlin.test.*

class SetupDraftTest {
    @Test fun changingCountDoesNotDiscardHiddenNames(){
        val original=SetupDraft(rawNames=(1..8).map{"Name $it"},playerCount=8).at(SetupStep.NAMES)
        val edited=original.withPlayerCount(1).withName(0,"Neu").withPlayerCount(8)
        assertEquals(listOf("Neu")+(2..8).map{"Name $it"},edited.rawNames)
        assertEquals("Name 1",original.rawNames.first())
    }
    @Test fun rawNamesAndNormalizedGameNamesHaveDifferentPurposes(){
        val draft=SetupDraft(playerCount=3).withName(0,"  Zoë  ").withName(1,"").withName(2,"李")
        assertEquals(listOf("  Zoë  ","","李"),draft.rawNames.take(3))
        assertEquals(listOf("Zoë","Spieler 2","李"),draft.gameSettings().names)
        assertEquals("",draft.rawNames[1])
    }
    @Test fun editingVisibleNamesKeepsOtherSlots(){
        val draft=SetupDraft(playerCount=1).withName(7,"Unverändert").withVisibleNames(listOf("A"))
        assertEquals("A",draft.rawNames[0]);assertEquals("Unverändert",draft.rawNames[7])
    }
    @Test fun completingSetupKeepsNamesAndSelectedMode(){
        val draft=SetupDraft(playerCount=8,mode=GameMode.SHANGHAI).at(SetupStep.MODES).withName(7,"Acht")
        val completed=draft.completed()
        assertFalse(completed.inProgress);assertEquals(SetupStep.COUNT,completed.step)
        assertEquals(draft.rawNames,completed.rawNames);assertEquals(GameMode.SHANGHAI,completed.mode)
    }
    @Test fun allSeventeenModeDefaultsMatchExistingSessionRules(){
        GameMode.entries.forEach{mode->
            val settings=SetupDraft(mode=mode).gameSettings()
            assertEquals(mode,settings.mode);assertFalse(settings.doubleIn)
            assertEquals(if(mode.kind==Kind.X01)OutRule.DOUBLE else OutRule.STRAIGHT,settings.outRule)
        }
    }
    @Test fun malformedDraftsAndSlotUpdatesFailInsteadOfTruncating(){
        assertFailsWith<IllegalArgumentException>{SetupDraft(playerCount=0)}
        assertFailsWith<IllegalArgumentException>{SetupDraft(playerCount=9)}
        assertFailsWith<IllegalArgumentException>{SetupDraft(rawNames=listOf("A"))}
        assertFailsWith<IllegalArgumentException>{SetupDraft(step=SetupStep.NAMES)}
        assertFailsWith<IllegalArgumentException>{SetupDraft().withName(8,"X")}
        assertFailsWith<IllegalArgumentException>{SetupDraft().withVisibleNames(listOf("X"))}
    }
}
