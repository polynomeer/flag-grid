package io.flaggrid.team.infrastructure

import org.springframework.data.jpa.repository.JpaRepository

interface TeamMemberRepository : JpaRepository<TeamMemberEntity, Long> {
    fun findAllByTeamIdOrderByIdAsc(teamId: Long): List<TeamMemberEntity>
    fun countByTeamId(teamId: Long): Int
    fun existsByCompetitionIdAndUsername(competitionId: Long, username: String): Boolean
    fun existsByTeamIdAndUsername(teamId: Long, username: String): Boolean
    fun findByCompetitionIdAndUsername(competitionId: Long, username: String): TeamMemberEntity?
}
