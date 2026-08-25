package io.flaggrid.challenge.application

import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import java.time.Instant
import java.util.UUID

data class CreateChallengeRequest(
    @field:NotBlank val slug: String,
    @field:NotBlank val title: String,
    @field:NotBlank val category: String,
    @field:NotBlank val bodyMarkdown: String,
    @field:Min(1) val score: Int,
    @field:NotBlank val flag: String,
    val hints: List<CreateHintRequest> = emptyList(),
)

data class CreateHintRequest(
    @field:NotBlank val title: String,
    @field:NotBlank val bodyMarkdown: String,
    @field:Min(1) val cost: Int,
)

data class UpdateChallengeRequest(
    @field:NotBlank val slug: String,
    @field:NotBlank val title: String,
    @field:NotBlank val category: String,
    @field:NotBlank val bodyMarkdown: String,
    @field:Min(1) val score: Int,
    @field:NotBlank val flag: String,
    val hints: List<CreateHintRequest> = emptyList(),
)

data class ChallengeResponse(
    val id: Long,
    val competitionId: Long,
    val slug: String,
    val title: String,
    val category: String,
    val bodyMarkdown: String,
    val status: String,
    val score: Int,
    val hints: List<HintResponse>,
    val attachments: List<AttachmentResponse>,
)

data class HintResponse(
    val id: Long,
    val title: String,
    val cost: Int,
    val unlocked: Boolean,
    val bodyMarkdown: String?,
)

data class AttachmentResponse(
    val id: Long,
    val fileName: String,
    val storageKey: String,
    val contentType: String,
    val sizeBytes: Long,
    val createdAt: Instant,
)

data class UnlockHintRequest(
    @field:Min(1) val teamId: Long?,
)

data class UnlockHintResponse(
    val hintId: Long,
    val teamId: Long,
    val cost: Int,
    val unlocked: Boolean,
    val totalScore: Int,
    val bodyMarkdown: String,
)

data class TransitionChallengeRequest(
    @field:NotBlank val targetStatus: String,
)

data class CreateAttachmentRequest(
    @field:NotBlank val fileName: String,
    @field:NotBlank val storageKey: String,
    @field:NotBlank val contentType: String,
    @field:Min(1) val sizeBytes: Long,
)

data class CreateAttachmentUploadSessionRequest(
    @field:NotBlank val fileName: String,
    @field:NotBlank val contentType: String,
    @field:Min(1) val sizeBytes: Long,
)

data class AttachmentUploadSessionResponse(
    val sessionId: UUID,
    val storageKey: String,
    val uploadUrl: String,
    val completionUrl: String,
    val method: String,
    val expiresAt: Instant,
    val requiredHeaders: Map<String, String>,
)

data class AttachmentDownloadTicketResponse(
    val attachmentId: Long,
    val fileName: String,
    val contentType: String,
    val sizeBytes: Long,
    val downloadUrl: String,
    val expiresAt: Instant,
)
