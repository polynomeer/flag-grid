package io.flaggrid.challenge.infrastructure

import org.springframework.data.jpa.repository.JpaRepository

interface HintUnlockRepository : JpaRepository<HintUnlockEntity, Long> {
    fun findByCompetitionIdAndTeamIdAndHintId(
        competitionId: Long,
        teamId: Long,
        hintId: Long,
    ): HintUnlockEntity?

    fun findAllByCompetitionIdAndTeamId(
        competitionId: Long,
        teamId: Long,
    ): List<HintUnlockEntity>
}
