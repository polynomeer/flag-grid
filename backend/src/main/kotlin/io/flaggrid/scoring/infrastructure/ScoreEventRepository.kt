package io.flaggrid.scoring.infrastructure

import io.flaggrid.scoring.domain.ScoreEventType
import org.springframework.data.jpa.repository.JpaRepository

interface ScoreEventRepository : JpaRepository<ScoreEventEntity, Long> {
    fun countByCompetitionIdAndTeamId(competitionId: Long, teamId: Long): Long
    fun findAllByCompetitionIdAndOccurredAtLessThanEqual(competitionId: Long, occurredAt: java.time.Instant): List<ScoreEventEntity>
    fun findAllByCompetitionIdOrderByOccurredAtDescIdDesc(competitionId: Long): List<ScoreEventEntity>
    fun findByCompetitionIdAndTypeAndReferenceTypeAndReferenceId(
        competitionId: Long,
        type: ScoreEventType,
        referenceType: String,
        referenceId: String,
    ): ScoreEventEntity?
}
