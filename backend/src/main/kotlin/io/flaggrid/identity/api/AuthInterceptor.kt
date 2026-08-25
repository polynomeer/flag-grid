package io.flaggrid.identity.api

import io.flaggrid.identity.application.AuthService
import io.flaggrid.identity.application.AuthUser
import io.flaggrid.identity.domain.Role
import io.flaggrid.shared.domain.ForbiddenException
import io.flaggrid.shared.domain.UnauthorizedException
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.stereotype.Component
import org.springframework.web.servlet.HandlerInterceptor

@Component
class AuthInterceptor : HandlerInterceptor {
    override fun preHandle(
        request: HttpServletRequest,
        response: HttpServletResponse,
        handler: Any,
    ): Boolean {
        val path = request.requestURI
        val method = request.method
        val adminOnly = (method == "POST" && path == "/api/v1/competitions") ||
            (method == "GET" && path.matches(Regex("/api/v1/admin/competitions/\\d+/export"))) ||
            (method == "GET" && path.matches(Regex("/api/v1/admin/competitions/\\d+/overview"))) ||
            (method == "GET" && path == "/api/v1/admin/audit-logs") ||
            (method == "POST" && path == "/api/v1/admin/import-jobs") ||
            (method == "GET" && path.matches(Regex("/api/v1/admin/import-jobs/\\d+"))) ||
            (method == "POST" && path.matches(Regex("/api/v1/admin/import-jobs/\\d+/apply"))) ||
            (method == "POST" && path == "/api/v1/admin/score-adjustments") ||
            (method == "GET" && path.matches(Regex("/api/v1/competitions/\\d+/leaderboard")) && request.getParameter("adminView") == "true") ||
            (method == "POST" && path.matches(Regex("/api/v1/competitions/\\d+/announcements"))) ||
            (method == "POST" && path.matches(Regex("/api/v1/competitions/\\d+/transitions"))) ||
            (method == "POST" && path.matches(Regex("/api/v1/competitions/\\d+/challenges"))) ||
            (method == "POST" && path.matches(Regex("/api/v1/competitions/\\d+/challenges/\\d+/attachments"))) ||
            (method == "POST" && path.matches(Regex("/api/v1/competitions/\\d+/challenges/\\d+/attachment-upload-sessions"))) ||
            (method == "PATCH" && path.matches(Regex("/api/v1/competitions/\\d+/challenges/\\d+"))) ||
            (method == "POST" && path.matches(Regex("/api/v1/competitions/\\d+/challenges/\\d+/transitions")))

        if (method == "GET" && path != "/api/v1/auth/me" && !adminOnly) {
            return true
        }
        if (method == "PUT" && path.matches(Regex("/api/v1/attachment-upload-sessions/[0-9a-fA-F-]+"))) {
            return true
        }
        if (method == "POST" && path.matches(Regex("/api/v1/attachment-upload-sessions/[0-9a-fA-F-]+/complete"))) {
            return true
        }
        if (path == "/api/v1/auth/login") {
            return true
        }

        val user = request.session.getAttribute(AuthService.SESSION_KEY) as? AuthUser
            ?: throw UnauthorizedException(
                code = "AUTH-002",
                title = "Authentication required",
                message = "Login is required for this operation",
            )

        if (adminOnly && user.role != Role.ADMIN) {
            throw ForbiddenException(
                code = "AUTH-003",
                title = "Forbidden",
                message = "Administrator role is required for this operation",
            )
        }

        return true
    }
}
