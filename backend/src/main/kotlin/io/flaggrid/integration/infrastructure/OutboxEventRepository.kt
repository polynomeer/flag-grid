package io.flaggrid.integration.infrastructure

import org.springframework.data.jpa.repository.JpaRepository

interface OutboxEventRepository : JpaRepository<OutboxEventEntity, Long> {
    fun findAllByCompetitionIdAndIdGreaterThanOrderByIdAsc(competitionId: Long, id: Long): List<OutboxEventEntity>
    fun findTop50ByCompetitionIdOrderByIdAsc(competitionId: Long): List<OutboxEventEntity>
}
