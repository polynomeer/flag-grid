package io.flaggrid.integration.infrastructure

import org.springframework.data.jpa.repository.JpaRepository
import java.time.Instant

interface OutboxEventRepository : JpaRepository<OutboxEventEntity, Long> {
    fun findFirstByCompetitionIdAndStatusOrderByIdAsc(
        competitionId: Long,
        status: String,
    ): OutboxEventEntity?

    fun findAllByCompetitionIdAndStatusAndIdGreaterThanOrderByIdAsc(
        competitionId: Long,
        status: String,
        id: Long,
    ): List<OutboxEventEntity>

    fun findTop100ByCompetitionIdAndStatusAndIdGreaterThanOrderByIdAsc(
        competitionId: Long,
        status: String,
        id: Long,
    ): List<OutboxEventEntity>

    fun findTop50ByCompetitionIdAndStatusOrderByIdAsc(
        competitionId: Long,
        status: String,
    ): List<OutboxEventEntity>

    fun findTop100ByCompetitionIdAndStatusAndAvailableAtLessThanEqualOrderByIdAsc(
        competitionId: Long,
        status: String,
        availableAt: Instant,
    ): List<OutboxEventEntity>
}
