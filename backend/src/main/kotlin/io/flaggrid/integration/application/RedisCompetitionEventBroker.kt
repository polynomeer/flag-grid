package io.flaggrid.integration.application

import com.fasterxml.jackson.databind.ObjectMapper
import org.slf4j.LoggerFactory

data class RedisCompetitionEventEnvelope(
    val instanceId: String,
    val event: CompetitionStreamEvent,
)

class RedisCompetitionEventBroker(
    private val objectMapper: ObjectMapper,
    private val channelPrefix: String,
    private val instanceId: String,
    private val publisher: (channel: String, payload: String) -> Unit,
) : CompetitionEventBroker {
    private val logger = LoggerFactory.getLogger(javaClass)
    private val delegate = InMemoryCompetitionEventBroker()

    override fun publish(event: CompetitionStreamEvent) {
        delegate.publish(event)

        runCatching {
            publisher(
                channelFor(event.competitionId),
                objectMapper.writeValueAsString(RedisCompetitionEventEnvelope(instanceId = instanceId, event = event)),
            )
        }.onFailure { error ->
            logger.warn("Failed to publish competition event {} to Redis fan-out", event.outboxId, error)
        }
    }

    override fun subscribe(
        competitionId: Long,
        listener: (CompetitionStreamEvent) -> Unit,
    ): AutoCloseable = delegate.subscribe(competitionId, listener)

    fun topicPattern(): String = "$channelPrefix:*"

    fun onRedisMessage(channel: String, payload: String) {
        runCatching {
            val envelope = objectMapper.readValue(payload, RedisCompetitionEventEnvelope::class.java)
            if (envelope.instanceId == instanceId) {
                return
            }
            if (channel != channelFor(envelope.event.competitionId)) {
                logger.debug("Ignoring mismatched Redis event channel {} for competition {}", channel, envelope.event.competitionId)
                return
            }
            delegate.publish(envelope.event)
        }.onFailure { error ->
            logger.warn("Failed to consume Redis competition event from channel {}", channel, error)
        }
    }

    private fun channelFor(competitionId: Long): String = "$channelPrefix:$competitionId"
}
