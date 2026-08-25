package io.flaggrid.integration.application

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class RedisCompetitionEventBrokerTests {
    private val objectMapper = jacksonObjectMapper()

    @Test
    fun `redis-backed broker publishes locally and forwards to redis channel`() {
        val publishedMessages = mutableListOf<Pair<String, String>>()
        val receivedEvents = mutableListOf<CompetitionStreamEvent>()
        val broker = RedisCompetitionEventBroker(
            objectMapper = objectMapper,
            channelPrefix = "flaggrid:test-events",
            instanceId = "node-a",
        ) { channel, payload ->
            publishedMessages += channel to payload
        }

        broker.subscribe(42L) { event -> receivedEvents += event }

        val event = CompetitionStreamEvent(
            outboxId = 17L,
            competitionId = 42L,
            eventType = "score.adjusted",
            payload = """{"teamId":7,"points":15}""",
        )

        broker.publish(event)

        assertEquals(listOf(event), receivedEvents)
        assertEquals(1, publishedMessages.size)
        assertEquals("flaggrid:test-events:42", publishedMessages.single().first)
        assertTrue(publishedMessages.single().second.contains(""""instanceId":"node-a""""))
        assertTrue(publishedMessages.single().second.contains(""""eventType":"score.adjusted""""))
    }

    @Test
    fun `redis-backed broker ignores self-originated redis messages and relays remote ones`() {
        val receivedEvents = mutableListOf<CompetitionStreamEvent>()
        val broker = RedisCompetitionEventBroker(
            objectMapper = objectMapper,
            channelPrefix = "flaggrid:test-events",
            instanceId = "node-a",
        ) { _, _ -> }

        broker.subscribe(99L) { event -> receivedEvents += event }

        val event = CompetitionStreamEvent(
            outboxId = 23L,
            competitionId = 99L,
            eventType = "competition.transitioned",
            payload = """{"targetStatus":"READY"}""",
        )

        val selfEnvelope = objectMapper.writeValueAsString(
            RedisCompetitionEventEnvelope(
                instanceId = "node-a",
                event = event,
            )
        )
        broker.onRedisMessage("flaggrid:test-events:99", selfEnvelope)
        assertTrue(receivedEvents.isEmpty())

        val remoteEnvelope = objectMapper.writeValueAsString(
            RedisCompetitionEventEnvelope(
                instanceId = "node-b",
                event = event,
            )
        )
        broker.onRedisMessage("flaggrid:test-events:99", remoteEnvelope)

        assertEquals(listOf(event), receivedEvents)
    }

    @Test
    fun `redis-backed broker keeps local subscribers alive when redis publish fails`() {
        val receivedEvents = mutableListOf<CompetitionStreamEvent>()
        val broker = RedisCompetitionEventBroker(
            objectMapper = objectMapper,
            channelPrefix = "flaggrid:test-events",
            instanceId = "node-a",
        ) { _, _ ->
            throw IllegalStateException("redis unavailable")
        }

        broker.subscribe(7L) { event -> receivedEvents += event }

        val event = CompetitionStreamEvent(
            outboxId = 31L,
            competitionId = 7L,
            eventType = "announcement.created",
            payload = """{"title":"Notice"}""",
        )

        broker.publish(event)

        assertEquals(listOf(event), receivedEvents)
    }

    @Test
    fun `redis-backed broker ignores malformed redis payload without breaking future delivery`() {
        val receivedEvents = mutableListOf<CompetitionStreamEvent>()
        val broker = RedisCompetitionEventBroker(
            objectMapper = objectMapper,
            channelPrefix = "flaggrid:test-events",
            instanceId = "node-a",
        ) { _, _ -> }

        broker.subscribe(55L) { event -> receivedEvents += event }

        broker.onRedisMessage("flaggrid:test-events:55", "{not-json")

        if (receivedEvents.isNotEmpty()) {
            fail("malformed payload should not be delivered to subscribers")
        }

        val remoteEvent = CompetitionStreamEvent(
            outboxId = 44L,
            competitionId = 55L,
            eventType = "score.adjusted",
            payload = """{"teamId":3,"points":5}""",
        )
        val remoteEnvelope = objectMapper.writeValueAsString(
            RedisCompetitionEventEnvelope(
                instanceId = "node-b",
                event = remoteEvent,
            )
        )

        broker.onRedisMessage("flaggrid:test-events:55", remoteEnvelope)

        assertEquals(listOf(remoteEvent), receivedEvents)
    }
}
