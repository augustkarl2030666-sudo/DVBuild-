package de.dartvision.neo.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechProfileTest {
    @Test fun restoresAllLegacyLabelsAndDefaultsToLivingRoom() {
        assertEquals(SpeechProfile.TOURNAMENT, SpeechProfile.fromStoredLabel("Turnier"))
        assertEquals(SpeechProfile.LIVING_ROOM, SpeechProfile.fromStoredLabel("Wohnzimmer"))
        assertEquals(SpeechProfile.PARTY, SpeechProfile.fromStoredLabel("Party"))
        assertEquals(SpeechProfile.LIVING_ROOM, SpeechProfile.fromStoredLabel(null))
        assertEquals(SpeechProfile.LIVING_ROOM, SpeechProfile.fromStoredLabel("Unbekannt"))
    }

    @Test fun standardAndTournamentPhrasesKeepTheScoringRingUnambiguous() {
        for (number in 1..20) {
            val hit = Hit.single(number)
            assertEquals("$number", SpeechProfile.TOURNAMENT.hitLine(hit, emptyList()))
            assertEquals("Einfach $number", SpeechProfile.LIVING_ROOM.hitLine(hit, emptyList()))
        }
        for (hit in listOf(Hit.double(20), Hit.triple(20), Hit.BULL, Hit.BULLSEYE, Hit.MISS)) {
            assertEquals(hit.announce(), SpeechProfile.TOURNAMENT.hitLine(hit, emptyList()))
            assertEquals(hit.announce(), SpeechProfile.LIVING_ROOM.hitLine(hit, emptyList()))
        }
    }

    @Test fun partyAddsOnlyTheFirstHighlightPerVisitAndKeepsRegularHitsShort() {
        val profile = SpeechProfile.PARTY
        val triple = Hit.triple(20)
        assertEquals("Einfach 20", profile.hitLine(Hit.single(20), emptyList()))
        assertEquals("Triple 20. Stark!", profile.hitLine(triple, listOf(Hit.single(20))))
        assertEquals("Bullseye 50", profile.hitLine(Hit.BULLSEYE, listOf(triple)))
        assertEquals("Bullseye 50. Stark!", profile.hitLine(Hit.BULLSEYE, emptyList()))
        assertEquals("Triple 20", profile.hitLine(triple, listOf(Hit.BULLSEYE)))
    }

    @Test fun previewDemonstratesTheActualProfilePhrases() {
        assertEquals("20. Triple 20", SpeechProfile.TOURNAMENT.preview())
        assertEquals("Einfach 20. Triple 20", SpeechProfile.LIVING_ROOM.preview())
        assertEquals("Einfach 20. Triple 20. Stark!", SpeechProfile.PARTY.preview())
    }
}
