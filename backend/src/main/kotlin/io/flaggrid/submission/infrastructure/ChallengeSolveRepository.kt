package io.flaggrid.submission.infrastructure

import org.springframework.data.jpa.repository.JpaRepository

interface ChallengeSolveRepository : JpaRepository<ChallengeSolveEntity, Long> {
    fun countByCompetitionIdAndTeamId(competitionId: Long, teamId: Long): Int
    fun existsByCompetitionIdAndTeamIdAndChallengeId(competitionId: Long, teamId: Long, challengeId: Long): Boolean
}
