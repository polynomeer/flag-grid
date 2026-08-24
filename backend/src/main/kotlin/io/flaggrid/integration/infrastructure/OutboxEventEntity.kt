package io.flaggrid.integration.infrastructure

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Lob
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "outbox_events")
class OutboxEventEntity(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
    @Column(nullable = false, unique = true)
    var eventId: UUID = UUID.randomUUID(),
    @Column(nullable = false)
    var competitionId: Long = 0,
    @Column(nullable = false, length = 64)
    var aggregateType: String = "",
    @Column(nullable = false, length = 100)
    var aggregateId: String = "",
    @Column(nullable = false, length = 64)
    var eventType: String = "",
    @Lob
    @Column(nullable = false)
    var payload: String = "",
    @Column(nullable = false, length = 32)
    var status: String = "PUBLISHED",
    @Column(nullable = false)
    var attempts: Int = 0,
    @Column(nullable = false)
    var availableAt: Instant = Instant.now(),
    @Column(nullable = false)
    var createdAt: Instant = Instant.now(),
)
