package io.flaggrid.identity.application

import io.flaggrid.identity.domain.Role
import io.flaggrid.shared.domain.UnauthorizedException
import jakarta.servlet.http.HttpSession
import org.springframework.stereotype.Service

@Service
class AuthService {
    private val users = mapOf(
        "admin" to AuthUser("admin", "admin123!", Role.ADMIN),
        "operator" to AuthUser("operator", "operator123!", Role.OPERATOR),
        "author" to AuthUser("author", "author123!", Role.AUTHOR),
        "player" to AuthUser("player", "player123!", Role.USER),
        "player2" to AuthUser("player2", "player2123!", Role.USER),
    )

    fun login(request: LoginRequest, session: HttpSession): AuthUserResponse {
        val user = users[request.username]
            ?.takeIf { it.password == request.password }
            ?: throw UnauthorizedException(
                code = "AUTH-001",
                title = "Authentication failed",
                message = "Invalid username or password",
            )
        session.setAttribute(SESSION_KEY, user)
        return user.toResponse()
    }

    fun currentUser(session: HttpSession): AuthUserResponse {
        val user = requireUser(session)
        return user.toResponse()
    }

    fun logout(session: HttpSession) {
        session.removeAttribute(SESSION_KEY)
        session.invalidate()
    }

    fun requireUser(session: HttpSession): AuthUser {
        val user = session.getAttribute(SESSION_KEY) as? AuthUser
            ?: throw UnauthorizedException(
                code = "AUTH-002",
                title = "Authentication required",
                message = "Login is required for this operation",
            )
        return user
    }

    companion object {
        const val SESSION_KEY = "flaggrid.auth"
    }
}

data class AuthUser(
    val username: String,
    val password: String,
    val role: Role,
) {
    fun toResponse(): AuthUserResponse = AuthUserResponse(
        username = username,
        role = role.name,
    )
}
