package io.flaggrid.audit.infrastructure

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant

@Entity
@Table(name = "audit_logs")
class AuditLogEntity(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
    @Column(nullable = false, length = 100)
    var actorUsername: String = "",
    @Column(nullable = false, length = 64)
    var action: String = "",
    @Column(nullable = false, length = 64)
    var targetType: String = "",
    @Column(nullable = false, length = 100)
    var targetId: String = "",
    @Column(nullable = false, length = 500)
    var detail: String = "",
    @Column(nullable = false)
    var occurredAt: Instant = Instant.now(),
)
