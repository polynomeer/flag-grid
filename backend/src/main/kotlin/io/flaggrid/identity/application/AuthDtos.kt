package io.flaggrid.identity.application

import jakarta.validation.constraints.NotBlank

data class LoginRequest(
    @field:NotBlank val username: String,
    @field:NotBlank val password: String,
)

data class AuthUserResponse(
    val username: String,
    val role: String,
)
