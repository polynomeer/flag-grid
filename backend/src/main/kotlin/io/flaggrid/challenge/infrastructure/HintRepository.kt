package io.flaggrid.challenge.infrastructure

import org.springframework.data.jpa.repository.JpaRepository

interface HintRepository : JpaRepository<HintEntity, Long> {
    fun findAllByChallengeIdOrderByDisplayOrderAscIdAsc(challengeId: Long): List<HintEntity>
}
