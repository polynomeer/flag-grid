package io.flaggrid.team.infrastructure

import org.springframework.data.jpa.repository.JpaRepository

interface TeamRepository : JpaRepository<TeamEntity, Long> {
    fun findAllByCompetitionIdOrderByIdAsc(competitionId: Long): List<TeamEntity>
    fun findAllByCompetitionIdOrderByTotalScoreDescCreatedAtAsc(competitionId: Long): List<TeamEntity>
    fun existsByCompetitionIdAndName(competitionId: Long, name: String): Boolean
}
