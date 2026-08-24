package io.flaggrid.competition.application

import jakarta.validation.constraints.NotBlank
import java.time.Instant

data class CreateCompetitionRequest(
    @field:NotBlank val slug: String,
    @field:NotBlank val title: String,
    @field:NotBlank val mode: String,
    val startsAt: Instant? = null,
    val freezesAt: Instant? = null,
    val endsAt: Instant? = null,
)

data class CompetitionResponse(
    val id: Long,
    val slug: String,
    val title: String,
    val mode: String,
    val status: String,
    val startsAt: Instant?,
    val freezesAt: Instant?,
    val endsAt: Instant?,
)

data class TransitionCompetitionRequest(
    @field:NotBlank val targetStatus: String,
)
