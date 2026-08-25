package io.flaggrid.submission.infrastructure

import org.springframework.data.jpa.repository.JpaRepository
import java.util.Optional
import java.util.UUID

interface SubmissionRepository : JpaRepository<SubmissionEntity, Long> {
    fun findByCompetitionIdAndRequestId(competitionId: Long, requestId: UUID): Optional<SubmissionEntity>
    fun findAllByCompetitionIdOrderBySubmittedAtDescIdDesc(competitionId: Long): List<SubmissionEntity>
}
