package io.flaggrid.submission.application

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull

data class SubmitFlagRequest(
    @field:NotNull val teamId: Long?,
    @field:NotBlank val flag: String,
)

data class SubmissionResponse(
    val submissionId: Long,
    val result: String,
    val awardedScore: Int,
)
