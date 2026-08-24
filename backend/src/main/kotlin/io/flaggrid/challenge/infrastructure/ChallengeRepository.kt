package io.flaggrid.challenge.infrastructure

import org.springframework.data.jpa.repository.JpaRepository

interface ChallengeRepository : JpaRepository<ChallengeEntity, Long> {
    fun findAllByCompetitionIdOrderByIdAsc(competitionId: Long): List<ChallengeEntity>
}
