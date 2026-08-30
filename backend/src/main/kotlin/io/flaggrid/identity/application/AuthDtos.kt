package io.flaggrid.identity.application

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Positive
import jakarta.validation.constraints.Size
import jakarta.validation.Valid

data class LoginRequest(
    @field:NotBlank val username: String,
    @field:NotBlank val password: String,
)

data class RegisterTeamRequest(
    @field:Positive val competitionId: Long,
    @field:Size(max = 100)
    @field:NotBlank val teamName: String,
    @field:NotBlank val password: String,
    val token: String = "",
    val emblem: String = "",
    @field:Valid
    val members: List<RegisterTeamMemberRequest> = emptyList(),
)

data class RegisterTeamMemberRequest(
    @field:Size(max = 100)
    val name: String = "",
    @field:Size(max = 100)
    val email: String = "",
)

data class AuthUserResponse(
    val username: String,
    val role: String,
)
