package io.flaggrid.identity.api

import io.flaggrid.identity.application.AuthService
import io.flaggrid.identity.application.AuthUserResponse
import io.flaggrid.identity.application.LoginRequest
import io.flaggrid.identity.application.PublicRegistrationService
import io.flaggrid.identity.application.RegisterTeamRequest
import jakarta.servlet.http.HttpSession
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1/auth")
class AuthController(
    private val authService: AuthService,
    private val publicRegistrationService: PublicRegistrationService,
) {
    @PostMapping("/login")
    fun login(
        @Valid @RequestBody request: LoginRequest,
        session: HttpSession,
    ): AuthUserResponse = authService.login(request, session)

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    fun register(
        @Valid @RequestBody request: RegisterTeamRequest,
        session: HttpSession,
    ) = publicRegistrationService.register(request, session)

    @PostMapping("/logout")
    fun logout(session: HttpSession) {
        authService.logout(session)
    }

    @GetMapping("/me")
    fun me(session: HttpSession): AuthUserResponse = authService.currentUser(session)
}
