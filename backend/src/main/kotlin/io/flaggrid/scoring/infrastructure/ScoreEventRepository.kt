package io.flaggrid.scoring.infrastructure

import org.springframework.data.jpa.repository.JpaRepository

interface ScoreEventRepository : JpaRepository<ScoreEventEntity, Long> {
    fun countByCompetitionIdAndTeamId(competitionId: Long, teamId: Long): Long
}
