package io.flaggrid.scoring.application

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull

data class CreateScoreAdjustmentRequest(
    @field:NotNull val competitionId: Long?,
    @field:NotNull val teamId: Long?,
    @field:NotNull val points: Int?,
    @field:NotBlank val reason: String,
)

data class ScoreAdjustmentResponse(
    val scoreEventId: Long,
    val competitionId: Long,
    val teamId: Long,
    val points: Int,
    val totalScore: Int,
    val reason: String,
)
