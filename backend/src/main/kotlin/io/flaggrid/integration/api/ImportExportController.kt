package io.flaggrid.integration.api

import io.flaggrid.identity.application.AuthService
import io.flaggrid.integration.application.ApplyImportJobRequest
import io.flaggrid.integration.application.ApplyImportJobResponse
import io.flaggrid.integration.application.CompetitionExportBundle
import io.flaggrid.integration.application.CreateImportJobRequest
import io.flaggrid.integration.application.ImportExportService
import io.flaggrid.integration.application.ImportJobResponse
import jakarta.servlet.http.HttpSession
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1/admin")
class ImportExportController(
    private val importExportService: ImportExportService,
    private val authService: AuthService,
) {
    @GetMapping("/competitions/{competitionId}/export")
    fun exportCompetition(
        @PathVariable competitionId: Long,
        session: HttpSession,
    ): CompetitionExportBundle =
        importExportService.exportCompetition(competitionId, authService.requireUser(session).username)

    @PostMapping("/import-jobs")
    fun createImportJob(
        @Valid @RequestBody request: CreateImportJobRequest,
        session: HttpSession,
    ): ImportJobResponse =
        importExportService.createImportJob(request, authService.requireUser(session).username)

    @GetMapping("/import-jobs/{jobId}")
    fun getImportJob(
        @PathVariable jobId: Long,
        session: HttpSession,
    ): ImportJobResponse =
        importExportService.getImportJob(jobId)

    @PostMapping("/import-jobs/{jobId}/apply")
    fun applyImportJob(
        @PathVariable jobId: Long,
        @Valid @RequestBody request: ApplyImportJobRequest,
        session: HttpSession,
    ): ApplyImportJobResponse =
        importExportService.applyImportJob(jobId, request, authService.requireUser(session).username)
}
