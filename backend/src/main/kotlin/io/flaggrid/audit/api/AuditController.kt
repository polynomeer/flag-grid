package io.flaggrid.audit.api

import io.flaggrid.audit.application.AuditLogResponse
import io.flaggrid.audit.application.AuditService
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1/admin/audit-logs")
class AuditController(
    private val auditService: AuditService,
) {
    @GetMapping
    fun listAuditLogs(): Map<String, List<AuditLogResponse>> =
        mapOf("items" to auditService.list())
}
