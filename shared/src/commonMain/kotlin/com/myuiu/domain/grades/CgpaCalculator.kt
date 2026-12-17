package com.myuiu.domain.grades

import kotlin.math.round

/**
 * One course taken in the trimester being calculated.
 *
 * @param previousGrade set when the course is a retake; the old grade's points are
 *   replaced by the new grade and its credits are not counted twice.
 */
data class CourseEntry(
    val credits: Double,
    val grade: Grade,
    val previousGrade: Grade? = null,
) {
    val isRetake: Boolean get() = previousGrade != null
}

data class CgpaResult(
    /** GPA of this trimester alone (all courses, retakes included). */
    val termGpa: Double,
    val termCredits: Double,
    /** New cumulative GPA after this trimester. */
    val cgpa: Double,
    val totalCredits: Double,
)

object CgpaCalculator {

    /**
     * @param completedCredits credits already counted in [currentCgpa] (0 for a first trimester).
     * @param currentCgpa CGPA before this trimester.
     * @param courses courses taken this trimester.
     */
    fun calculate(
        completedCredits: Double,
        currentCgpa: Double,
        courses: List<CourseEntry>,
    ): CgpaResult {
        require(completedCredits >= 0.0) { "Completed credits cannot be negative" }
        require(currentCgpa in 0.0..4.0) { "CGPA must be between 0.00 and 4.00" }
        require(courses.all { it.credits > 0.0 }) { "Course credits must be positive" }

        val termCredits = courses.sumOf { it.credits }
        val termPoints = courses.sumOf { it.credits * it.grade.point }
        val termGpa = if (termCredits > 0.0) termPoints / termCredits else 0.0

        var totalCredits = completedCredits
        var totalPoints = completedCredits * currentCgpa
        for (course in courses) {
            val previous = course.previousGrade
            if (previous != null) {
                // Retake: swap the old grade for the new one; credits stay the same.
                totalPoints += course.credits * (course.grade.point - previous.point)
            } else {
                totalCredits += course.credits
                totalPoints += course.credits * course.grade.point
            }
        }
        val cgpa = if (totalCredits > 0.0) totalPoints / totalCredits else 0.0

        return CgpaResult(
            termGpa = termGpa.roundTo2(),
            termCredits = termCredits,
            cgpa = cgpa.coerceIn(0.0, 4.0).roundTo2(),
            totalCredits = totalCredits,
        )
    }

    /**
     * GPA needed over [upcomingCredits] new credits to reach [targetCgpa].
     * The result can be above 4.00 (target impossible this trimester) or below 0.
     */
    fun requiredGpa(
        completedCredits: Double,
        currentCgpa: Double,
        upcomingCredits: Double,
        targetCgpa: Double,
    ): Double {
        require(upcomingCredits > 0.0) { "Upcoming credits must be positive" }
        val needed = targetCgpa * (completedCredits + upcomingCredits) - currentCgpa * completedCredits
        return (needed / upcomingCredits).roundTo2()
    }

    private fun Double.roundTo2(): Double = round(this * 100.0) / 100.0
}
