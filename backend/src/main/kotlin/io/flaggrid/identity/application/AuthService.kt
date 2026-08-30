package io.flaggrid.identity.application

import io.flaggrid.identity.domain.Role
import io.flaggrid.shared.domain.BadRequestException
import io.flaggrid.shared.domain.ConflictException
import io.flaggrid.shared.domain.UnauthorizedException
import jakarta.servlet.http.HttpSession
import org.springframework.stereotype.Service
import java.util.concurrent.ConcurrentHashMap

@Service
class AuthService {
    private val users = ConcurrentHashMap(
        mapOf(
            "admin" to AuthUser("admin", "admin123!", Role.ADMIN),
            "operator" to AuthUser("operator", "operator123!", Role.OPERATOR),
            "author" to AuthUser("author", "author123!", Role.AUTHOR),
            "player" to AuthUser("player", "player123!", Role.USER),
            "player2" to AuthUser("player2", "player2123!", Role.USER),
        )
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

    fun register(username: String, password: String, role: Role, session: HttpSession): AuthUserResponse {
        val normalizedUsername = username.trim()
        if (normalizedUsername.isBlank()) {
            throw BadRequestException(
                code = "AUTH-400",
                title = "Username is required",
                message = "Registration requires a non-empty username",
            )
        }
        if (!isStrongPassword(password)) {
            throw BadRequestException(
                code = "AUTH-401",
                title = "Password is too simple",
                message = "Password must be at least 8 characters and include a letter, number, and special character",
            )
        }
        val created = AuthUser(normalizedUsername, password, role)
        val existing = users.putIfAbsent(normalizedUsername, created)
        if (existing != null) {
            throw ConflictException(
                code = "AUTH-409",
                title = "Username already exists",
                message = "Username '$normalizedUsername' is already registered",
            )
        }
        session.setAttribute(SESSION_KEY, created)
        return created.toResponse()
    }

    fun unregister(username: String) {
        users.remove(username)
    }

    fun requireAvailableUsername(username: String) {
        if (users.containsKey(username.trim())) {
            throw ConflictException(
                code = "AUTH-409",
                title = "Username already exists",
                message = "Username '${username.trim()}' is already registered",
            )
        }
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

        private val strongPasswordPattern =
            Regex("^(?=.*[A-Za-z])(?=.*\\d)(?=.*[^A-Za-z\\d]).{8,}$")
    }

    private fun isStrongPassword(password: String): Boolean =
        strongPasswordPattern.matches(password)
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
