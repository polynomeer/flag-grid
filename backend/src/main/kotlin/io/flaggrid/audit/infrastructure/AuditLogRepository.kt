package io.flaggrid.audit.infrastructure

import org.springframework.data.jpa.repository.JpaRepository

interface AuditLogRepository : JpaRepository<AuditLogEntity, Long> {
    fun findAllByOrderByIdDesc(): List<AuditLogEntity>
}
