package com.attbot.domain.repository

import com.attbot.domain.model.Semester
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/**
 * Single source of truth for semesters. Exactly one semester may be active at a time;
 * previous semesters stay stored (archived) with their full per-day history.
 */
interface SemesterRepository {
    /** Emits the active semester, or null before onboarding / after a reset. */
    fun observeActiveSemester(): Flow<Semester?>

    /** All semesters ordered with the active one first, then most recently created. */
    fun observeSemesters(): Flow<List<Semester>>

    suspend fun getSemester(id: Long): Semester?

    suspend fun getActiveSemester(): Semester?

    /** All semesters (active first, then most recently created). Used by Settings and backups. */
    suspend fun getSemesters(): List<Semester>

    /**
     * Atomically deactivates any currently active semester, inserts [semester] as active and
     * returns its new id. Keeps the "one active semester" invariant inside a transaction.
     */
    suspend fun createActiveSemester(semester: Semester): Long

    /**
     * Makes an existing semester the single active one (used when switching semesters in
     * Settings). Deactivates every other semester inside the same transaction.
     */
    suspend fun activateSemester(semesterId: Long)

    /** Updates an existing semester (configuration edits). */
    suspend fun updateSemester(semester: Semester)

    /** Archives a semester by clearing its active flag. History is kept. */
    suspend fun archiveSemester(semesterId: Long, archivedAt: Instant)

    /** Deletes a semester and all of its records/timetable rows. */
    suspend fun deleteSemester(semesterId: Long)
}
