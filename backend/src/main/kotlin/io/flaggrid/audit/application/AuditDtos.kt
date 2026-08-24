package io.flaggrid.audit.application

import java.time.Instant

data class AuditLogResponse(
    val id: Long,
    val actorUsername: String,
    val action: String,
    val targetType: String,
    val targetId: String,
    val detail: String,
    val occurredAt: Instant,
)
