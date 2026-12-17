package com.myuiu.domain.grades

/**
 * A letter grade with its grade point and the marks range (inclusive) that earns it.
 */
data class Grade(
    val letter: String,
    val point: Double,
    val minMarks: Int,
    val maxMarks: Int,
)

/**
 * UIU undergraduate grading scale.
 *
 * Kept in one place so it is easy to update if the university changes the policy.
 */
object GradeScale {
    val grades: List<Grade> = listOf(
        Grade("A", 4.00, 90, 100),
        Grade("A-", 3.67, 86, 89),
        Grade("B+", 3.33, 82, 85),
        Grade("B", 3.00, 78, 81),
        Grade("B-", 2.67, 74, 77),
        Grade("C+", 2.33, 70, 73),
        Grade("C", 2.00, 66, 69),
        Grade("C-", 1.67, 62, 65),
        Grade("D+", 1.33, 58, 61),
        Grade("D", 1.00, 55, 57),
        Grade("F", 0.00, 0, 54),
    )

    fun byLetter(letter: String): Grade? =
        grades.firstOrNull { it.letter.equals(letter.trim(), ignoreCase = true) }

    /** Returns the grade for a mark out of 100, or null if the mark is outside 0..100. */
    fun fromMarks(marks: Double): Grade? {
        if (marks.isNaN() || marks < 0.0 || marks > 100.0) return null
        // Marks are rounded to the nearest whole number before grading (e.g. 89.5 -> 90).
        val rounded = kotlin.math.round(marks).toInt()
        return grades.first { rounded in it.minMarks..it.maxMarks }
    }
}
