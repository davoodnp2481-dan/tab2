package com.industrial.simulator.teacher

import com.industrial.simulator.cabinet.teacher.*
import org.junit.Assert.assertTrue
import org.junit.Test

class LessonProfileGuidanceTest {
    @Test fun holdLessonGuidanceNamesExactTerminals() {
        val parts = listOf(
            PartSnap(1, "GLAND", "ورودی", listOf("L", "N")),
            PartSnap(2, "MCB1", "مینیاتوری", listOf("1", "2")),
            PartSnap(3, "STOP", "استپ", listOf("11", "12")),
            PartSnap(4, "START", "استارت", listOf("13", "14")),
            PartSnap(5, "CONTACTOR", "کنتاکتور", listOf("A1", "A2", "13", "14")),
            PartSnap(6, "NBAR", "شینه نول", listOf("N1", "N2")),
        )
        val profile = LessonProfiles.of(com.industrial.simulator.cabinet.Lesson.HOLD)!!
        val snap = CircuitSnapshot(parts, emptyList(), lessonId = "HOLD")
        val firstMissing = profile.next(snap)!!
        val text = profile.describe(firstMissing, snap)
        assertTrue(text.contains("ترمینال L"))
        assertTrue(text.contains("مینیاتوری"))
        assertTrue(text.contains("ترمینال 1"))
    }

    @Test fun selfHoldLinksUseAuxiliaryContactNotCoilAsFeedTerminal() {
        val parts = listOf(
            PartSnap(1, "GLAND", "ورودی", listOf("L", "N")),
            PartSnap(2, "MCB1", "مینیاتوری", listOf("1", "2")),
            PartSnap(3, "STOP", "استپ", listOf("11", "12")),
            PartSnap(4, "START", "استارت", listOf("13", "14")),
            PartSnap(5, "CONTACTOR", "کنتاکتور", listOf("A1", "A2", "13", "14")),
            PartSnap(6, "NBAR", "شینه نول", listOf("N1", "N2")),
        )
        val profile = LessonProfiles.of(com.industrial.simulator.cabinet.Lesson.HOLD)!!
        val snap = CircuitSnapshot(parts, emptyList(), lessonId = "HOLD")
        val selfHold = profile.expected.first { it.topic == "self_hold" && it.a.kind == "CONTACTOR" && it.at == "13" }
        val text = profile.describe(selfHold, snap)
        assertTrue(text.contains("ترمینال 13"))
        assertTrue(text.contains("ترمینال 12"))
        assertTrue(!text.contains("ترمینال A1 کنتاکتور"))
    }
}
