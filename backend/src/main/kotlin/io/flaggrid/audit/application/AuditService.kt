package io.flaggrid.audit.application

import io.flaggrid.audit.infrastructure.AuditLogEntity
import io.flaggrid.audit.infrastructure.AuditLogRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

@Service
class AuditService(
    private val auditLogRepository: AuditLogRepository,
) {
    @Transactional
    fun record(
        actorUsername: String,
        action: String,
        targetType: String,
        targetId: String,
        detail: String,
    ) {
        auditLogRepository.save(
            AuditLogEntity(
                actorUsername = actorUsername,
                action = action,
                targetType = targetType,
                targetId = targetId,
                detail = detail,
                occurredAt = Instant.now(),
            )
        )
    }

    fun list(): List<AuditLogResponse> =
        auditLogRepository.findAllByOrderByIdDesc()
            .map {
                AuditLogResponse(
                    id = it.id ?: error("audit log id is required"),
                    actorUsername = it.actorUsername,
                    action = it.action,
                    targetType = it.targetType,
                    targetId = it.targetId,
                    detail = it.detail,
                    occurredAt = it.occurredAt,
                )
            }
}
