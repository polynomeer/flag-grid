package io.flaggrid.team.application

import jakarta.validation.constraints.NotBlank

data class CreateTeamRequest(
    @field:NotBlank val name: String,
)

data class JoinTeamRequest(
    val note: String? = null,
)

data class TeamResponse(
    val id: Long,
    val competitionId: Long,
    val name: String,
    val status: String,
    val scoreVisibility: String,
    val totalScore: Int,
    val memberCount: Int,
    val capturedChallengeCount: Int,
)

data class TeamMemberResponse(
    val id: Long,
    val teamId: Long,
    val username: String,
    val role: String,
)

data class CurrentTeamMembershipResponse(
    val teamId: Long,
)
