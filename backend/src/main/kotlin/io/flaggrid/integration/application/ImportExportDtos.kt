package io.flaggrid.integration.application

import io.flaggrid.competition.application.CompetitionResponse
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty
import jakarta.validation.constraints.NotNull
import java.time.Instant

data class CompetitionExportBundle(
    val exportVersion: String,
    val exportedAt: Instant,
    val competition: ExportCompetition,
    val challenges: List<ExportChallenge>,
    val announcements: List<ExportAnnouncement>,
)

data class ExportCompetition(
    val slug: String,
    val title: String,
    val mode: String,
    val startsAt: Instant?,
    val freezesAt: Instant?,
    val endsAt: Instant?,
)

data class ExportChallenge(
    val slug: String,
    val title: String,
    val category: String,
    val bodyMarkdown: String,
    val score: Int,
    val flag: String,
    val hints: List<ExportHint>,
    val attachments: List<ExportAttachment>,
)

data class ExportHint(
    val title: String,
    val bodyMarkdown: String,
    val cost: Int,
)

data class ExportAttachment(
    val fileName: String,
    val storageKey: String,
    val contentType: String,
    val sizeBytes: Long,
)

data class ExportAnnouncement(
    val title: String,
    val bodyMarkdown: String,
    val authorUsername: String,
    val createdAt: Instant,
)

data class CreateImportJobRequest(
    @field:Valid @field:NotNull val bundle: CompetitionExportBundle?,
)

data class ImportJobResponse(
    val jobId: Long,
    val status: String,
    val sourceSlug: String,
    val sourceTitle: String,
    val challengeCount: Int,
    val announcementCount: Int,
    val attachmentCount: Int,
    val validationErrors: List<ImportValidationIssue>,
    val validationWarnings: List<ImportValidationIssue>,
    val canApply: Boolean,
)

data class ImportValidationIssue(
    val code: String,
    val message: String,
)

data class ApplyImportJobRequest(
    @field:NotBlank val targetSlug: String,
    @field:NotBlank val targetTitle: String,
)

data class ApplyImportJobResponse(
    val jobId: Long,
    val importedCompetition: CompetitionResponse,
    val challengeCount: Int,
    val announcementCount: Int,
    val attachmentCount: Int,
)
