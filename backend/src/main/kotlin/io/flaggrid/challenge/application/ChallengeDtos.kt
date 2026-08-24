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
)
