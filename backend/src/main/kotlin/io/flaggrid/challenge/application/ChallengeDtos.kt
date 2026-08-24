package io.flaggrid.challenge.application

import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank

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
)

data class HintResponse(
    val id: Long,
    val title: String,
    val cost: Int,
    val unlocked: Boolean,
    val bodyMarkdown: String?,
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
