package io.flaggrid.integration.application

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

data class CompetitionStreamEvent(
    val outboxId: Long,
    val competitionId: Long,
    val eventType: String,
    val payload: String,
)

interface CompetitionEventBroker {
    fun publish(event: CompetitionStreamEvent)

    fun subscribe(
        competitionId: Long,
        listener: (CompetitionStreamEvent) -> Unit,
    ): AutoCloseable
}

class InMemoryCompetitionEventBroker : CompetitionEventBroker {
    private val listeners = ConcurrentHashMap<Long, CopyOnWriteArrayList<(CompetitionStreamEvent) -> Unit>>()

    override fun publish(event: CompetitionStreamEvent) {
        listeners[event.competitionId]
            ?.forEach { listener -> listener(event) }
    }

    override fun subscribe(
        competitionId: Long,
        listener: (CompetitionStreamEvent) -> Unit,
    ): AutoCloseable {
        val competitionListeners = listeners.computeIfAbsent(competitionId) { CopyOnWriteArrayList() }
        competitionListeners.add(listener)
        return AutoCloseable {
            competitionListeners.remove(listener)
            if (competitionListeners.isEmpty()) {
                listeners.remove(competitionId, competitionListeners)
            }
        }
    }
}
