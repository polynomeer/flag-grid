package io.flaggrid.identity.application

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Positive

data class LoginRequest(
    @field:NotBlank val username: String,
    @field:NotBlank val password: String,
)

data class RegisterTeamRequest(
    @field:Positive val competitionId: Long,
    @field:NotBlank val teamName: String,
    @field:NotBlank val password: String,
    val token: String = "",
    val emblem: String = "",
    val members: List<RegisterTeamMemberRequest> = emptyList(),
)

data class RegisterTeamMemberRequest(
    val name: String = "",
    val email: String = "",
)

data class AuthUserResponse(
    val username: String,
    val role: String,
)
