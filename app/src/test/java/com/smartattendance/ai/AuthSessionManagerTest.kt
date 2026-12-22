package com.smartattendance.ai

import com.smartattendance.ai.auth.ActiveUser
import com.smartattendance.ai.auth.AuthSessionManager
import com.smartattendance.ai.data.repository.StudentSummary
import com.smartattendance.ai.data.repository.TeacherSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthSessionManagerTest {

    private val sampleTeacher = TeacherSummary(
        id = 1L,
        teacherCode = "FAC101",
        name = "Dr. Rao",
        department = "CSE",
        designation = "Professor",
        subjects = "AI",
        thumbnailPath = null,
        embeddingCount = 2,
        createdAt = 1000L,
        updatedAt = 1000L
    )

    private val sampleStudent = StudentSummary(
        id = 2L,
        usn = "1MS22CS001",
        name = "Aarav",
        department = "CSE",
        classSection = "5A",
        thumbnailPath = null,
        embeddingCount = 3,
        consentGiven = true,
        consentTimestamp = 1000L,
        createdAt = 1000L,
        updatedAt = 1000L
    )

    @Test
    fun startsLoggedOutAndTransitionsBetweenTeacherStudentAndLogout() {
        val manager = AuthSessionManager()
        assertEquals(ActiveUser.LoggedOut, manager.activeUser.value)

        manager.loginAsTeacher(sampleTeacher, verifiedByFace = true)
        val teacherState = manager.activeUser.value as ActiveUser.TeacherUser
        assertEquals("FAC101", teacherState.teacher.teacherCode)
        assertTrue(teacherState.verifiedByFace)

        manager.loginAsStudent(sampleStudent, verifiedByFace = false)
        val studentState = manager.activeUser.value as ActiveUser.StudentUser
        assertEquals("1MS22CS001", studentState.student.usn)

        manager.logout()
        assertEquals(ActiveUser.LoggedOut, manager.activeUser.value)
    }
}
