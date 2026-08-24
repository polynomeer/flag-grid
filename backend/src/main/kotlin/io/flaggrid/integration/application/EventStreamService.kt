package io.flaggrid.integration.application

import com.fasterxml.jackson.databind.ObjectMapper
import io.flaggrid.integration.infrastructure.OutboxEventEntity
import io.flaggrid.integration.infrastructure.OutboxEventRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

@Service
class EventStreamService(
    private val outboxEventRepository: OutboxEventRepository,
    private val objectMapper: ObjectMapper,
) {
    @Transactional
    fun appendCompetitionEvent(
        competitionId: Long,
        aggregateType: String,
        aggregateId: String,
        eventType: String,
        payload: Map<String, Any?>,
    ) {
        outboxEventRepository.save(
            OutboxEventEntity(
                eventId = UUID.randomUUID(),
                competitionId = competitionId,
                aggregateType = aggregateType,
                aggregateId = aggregateId,
                eventType = eventType,
                payload = objectMapper.writeValueAsString(payload),
                status = "PUBLISHED",
                attempts = 0,
                availableAt = Instant.now(),
                createdAt = Instant.now(),
            )
        )
    }

    @Transactional(readOnly = true)
    fun stream(competitionId: Long, lastEventId: Long?): String {
        val events = if (lastEventId != null) {
            outboxEventRepository.findAllByCompetitionIdAndIdGreaterThanOrderByIdAsc(competitionId, lastEventId)
        } else {
            outboxEventRepository.findTop50ByCompetitionIdOrderByIdAsc(competitionId)
        }
        return events.joinToString(separator = "\n") { event -> event.toSseChunk() } + if (events.isNotEmpty()) "\n" else ""
    }

    private fun OutboxEventEntity.toSseChunk(): String =
        buildString {
            append("id: ").append(id ?: error("outbox id is required")).append('\n')
            append("event: ").append(eventType).append('\n')
            append("data: ").append(payload).append('\n')
        }
}
