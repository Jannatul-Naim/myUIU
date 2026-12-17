package com.myuiu.domain.grades

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.Test

class CgpaCalculatorTest {
    private fun g(letter: String) = GradeScale.byLetter(letter)!!

    @Test
    fun firstTrimester() {
        val result = CgpaCalculator.calculate(
            completedCredits = 0.0,
            currentCgpa = 0.0,
            courses = listOf(
                CourseEntry(3.0, g("A")),
                CourseEntry(3.0, g("B+")),
                CourseEntry(1.0, g("A-")),
            ),
        )
        // (12 + 9.99 + 3.67) / 7 = 3.6657
        assertEquals(3.67, result.termGpa, 0.0001)
        assertEquals(3.67, result.cgpa, 0.0001)
        assertEquals(7.0, result.totalCredits, 0.0001)
    }

    @Test
    fun addsToExistingCgpa() {
        val result = CgpaCalculator.calculate(
            completedCredits = 30.0,
            currentCgpa = 3.00,
            courses = listOf(CourseEntry(3.0, g("A")), CourseEntry(3.0, g("A"))),
        )
        // (90 + 24) / 36 = 3.1667
        assertEquals(4.0, result.termGpa, 0.0001)
        assertEquals(3.17, result.cgpa, 0.0001)
        assertEquals(36.0, result.totalCredits, 0.0001)
    }

    @Test
    fun retakeReplacesOldGradeWithoutAddingCredits() {
        val result = CgpaCalculator.calculate(
            completedCredits = 30.0,
            currentCgpa = 3.00,
            courses = listOf(CourseEntry(3.0, g("A"), previousGrade = g("C"))),
        )
        // (90 - 6 + 12) / 30 = 3.2
        assertEquals(3.2, result.cgpa, 0.0001)
        assertEquals(30.0, result.totalCredits, 0.0001)
        assertEquals(3.0, result.termCredits, 0.0001)
    }

    @Test
    fun requiredGpaForTarget() {
        // Need (3.5 * 45 - 3.2 * 30) / 15 = 4.1 -> not reachable in one trimester
        assertEquals(4.1, CgpaCalculator.requiredGpa(30.0, 3.2, 15.0, 3.5), 0.0001)
        assertEquals(3.5, CgpaCalculator.requiredGpa(0.0, 0.0, 12.0, 3.5), 0.0001)
    }

    @Test
    fun marksToGrade() {
        assertEquals("A", GradeScale.fromMarks(90.0)!!.letter)
        assertEquals("A", GradeScale.fromMarks(89.5)!!.letter)
        assertEquals("A-", GradeScale.fromMarks(86.0)!!.letter)
        assertEquals("D", GradeScale.fromMarks(55.0)!!.letter)
        assertEquals("F", GradeScale.fromMarks(54.0)!!.letter)
        assertNull(GradeScale.fromMarks(101.0))
    }

    @Test
    fun scaleCoversEveryMark() {
        for (m in 0..100) {
            val matches = GradeScale.grades.count { m in it.minMarks..it.maxMarks }
            assertEquals(1, matches, "mark $m")
        }
    }
}
