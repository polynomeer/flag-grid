package io.flaggrid.integration.application

import com.fasterxml.jackson.databind.ObjectMapper
import io.flaggrid.integration.infrastructure.OutboxEventEntity
import io.flaggrid.integration.infrastructure.OutboxEventRepository
import org.springframework.http.MediaType
import org.springframework.stereotype.Service
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

@Service
class EventStreamService(
    private val outboxEventRepository: OutboxEventRepository,
    private val objectMapper: ObjectMapper,
    private val competitionEventBroker: CompetitionEventBroker,
) {
    companion object {
        private const val PUBLISHED = "PUBLISHED"
    }

    @Transactional
    fun appendCompetitionEvent(
        competitionId: Long,
        aggregateType: String,
        aggregateId: String,
        eventType: String,
        payload: Map<String, Any?>,
    ) {
        val savedEvent = outboxEventRepository.save(
            OutboxEventEntity(
                eventId = UUID.randomUUID(),
                competitionId = competitionId,
                aggregateType = aggregateType,
                aggregateId = aggregateId,
                eventType = eventType,
                payload = objectMapper.writeValueAsString(payload),
                status = "PENDING",
                attempts = 0,
                availableAt = Instant.now(),
                createdAt = Instant.now(),
            )
        )

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                object : TransactionSynchronization {
                    override fun afterCommit() {
                        publishAndBroadcast(competitionId, savedEvent.id)
                    }
                }
            )
        } else {
            publishAndBroadcast(competitionId, savedEvent.id)
        }
    }

    @Transactional
    fun publishAvailableEvents(competitionId: Long) {
        val now = Instant.now()
        val pendingEvents = outboxEventRepository.findTop100ByCompetitionIdAndStatusAndAvailableAtLessThanEqualOrderByIdAsc(
            competitionId = competitionId,
            status = "PENDING",
            availableAt = now,
        )
        pendingEvents.forEach { event ->
            try {
                objectMapper.readTree(event.payload)
                event.status = "PUBLISHED"
                event.attempts += 1
            } catch (_: Exception) {
                event.attempts += 1
                event.availableAt = now.plus(event.attempts.toLong(), ChronoUnit.SECONDS)
            }
        }
        outboxEventRepository.saveAll(pendingEvents)
    }

    @Transactional
    fun stream(competitionId: Long, lastEventId: Long?): String {
        publishAvailableEvents(competitionId)
        val oldestPublishedId = outboxEventRepository
            .findFirstByCompetitionIdAndStatusOrderByIdAsc(competitionId, PUBLISHED)
            ?.id

        if (lastEventId != null && oldestPublishedId != null && lastEventId < oldestPublishedId) {
            return resyncRequiredChunk(lastEventId, oldestPublishedId)
        }

        val events = if (lastEventId != null) {
            outboxEventRepository.findTop100ByCompetitionIdAndStatusAndIdGreaterThanOrderByIdAsc(
                competitionId,
                PUBLISHED,
                lastEventId,
            )
        } else {
            outboxEventRepository.findTop50ByCompetitionIdAndStatusOrderByIdAsc(competitionId, PUBLISHED)
        }
        return events.joinToString(separator = "\n") { event -> event.toSseChunk() } + if (events.isNotEmpty()) "\n" else ""
    }

    fun subscribe(
        competitionId: Long,
        listener: (CompetitionStreamEvent) -> Unit,
    ): AutoCloseable = competitionEventBroker.subscribe(competitionId, listener)

    fun openLiveStream(competitionId: Long, lastEventId: Long?): SseEmitter {
        val emitter = SseEmitter(0L)
        val initialStream = stream(competitionId, lastEventId)
        if (initialStream.isNotEmpty()) {
            emitter.send(initialStream, MediaType.TEXT_PLAIN)
        }

        val subscription = subscribe(competitionId) { event ->
            emitter.send(
                SseEmitter.event()
                    .id(event.outboxId.toString())
                    .name(event.eventType)
                    .data(event.payload)
            )
        }

        emitter.onCompletion { subscription.close() }
        emitter.onTimeout {
            subscription.close()
            emitter.complete()
        }
        emitter.onError {
            subscription.close()
            emitter.completeWithError(it)
        }
        return emitter
    }

    private fun publishAndBroadcast(competitionId: Long, outboxId: Long?) {
        publishAvailableEvents(competitionId)
        if (outboxId == null) return
        outboxEventRepository.findById(outboxId)
            .filter { it.status == PUBLISHED }
            .ifPresent { event -> competitionEventBroker.publish(event.toStreamEvent()) }
    }

    private fun resyncRequiredChunk(lastEventId: Long, oldestPublishedId: Long): String =
        buildString {
            append("event: resync-required\n")
            append("data: ")
            append(
                objectMapper.writeValueAsString(
                    mapOf(
                        "reason" to "event-gap",
                        "lastEventId" to lastEventId,
                        "oldestAvailableEventId" to oldestPublishedId,
                    )
                )
            )
            append('\n')
        }

    private fun OutboxEventEntity.toSseChunk(): String =
        buildString {
            append("id: ").append(id ?: error("outbox id is required")).append('\n')
            append("event: ").append(eventType).append('\n')
            append("data: ").append(payload).append('\n')
        }

    private fun OutboxEventEntity.toStreamEvent(): CompetitionStreamEvent =
        CompetitionStreamEvent(
            outboxId = id ?: error("outbox id is required"),
            competitionId = competitionId,
            eventType = eventType,
            payload = payload,
        )
}
