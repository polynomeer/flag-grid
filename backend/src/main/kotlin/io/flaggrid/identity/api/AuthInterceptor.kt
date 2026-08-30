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
        val protectedByRole = requiredPermissionMessage(method, path, request) != null

        if (method == "GET" && path != "/api/v1/auth/me" && !protectedByRole) {
            return true
        }
        if (method == "PUT" && path.matches(Regex("/api/v1/attachment-upload-sessions/[0-9a-fA-F-]+"))) {
            return true
        }
        if (method == "POST" && path.matches(Regex("/api/v1/attachment-upload-sessions/[0-9a-fA-F-]+/complete"))) {
            return true
        }
        if (path == "/api/v1/auth/login" || path == "/api/v1/auth/logout" || path == "/api/v1/auth/register") {
            return true
        }

        val user = request.session.getAttribute(AuthService.SESSION_KEY) as? AuthUser
            ?: throw UnauthorizedException(
                code = "AUTH-002",
                title = "Authentication required",
                message = "Login is required for this operation",
            )

        val forbiddenMessage = requiredPermissionMessage(method, path, request)
        if (forbiddenMessage != null && !isAuthorized(user.role, method, path, request)) {
            throw ForbiddenException(
                code = "AUTH-003",
                title = "Forbidden",
                message = forbiddenMessage,
            )
        }

        return true
    }

    private fun requiredPermissionMessage(
        method: String,
        path: String,
        request: HttpServletRequest,
    ): String? =
        when {
            method == "POST" && path == "/api/v1/competitions" ->
                "Administrator role is required for this operation"
            method == "GET" && path.matches(Regex("/api/v1/admin/competitions/\\d+/export")) ->
                "Administrator role is required for this operation"
            method == "GET" && path.matches(Regex("/api/v1/admin/competitions/\\d+/overview")) ->
                "Operator or administrator role is required for this operation"
            method == "GET" && path == "/api/v1/admin/audit-logs" ->
                "Operator or administrator role is required for this operation"
            method == "POST" && path == "/api/v1/admin/import-jobs" ->
                "Administrator role is required for this operation"
            method == "GET" && path.matches(Regex("/api/v1/admin/import-jobs/\\d+")) ->
                "Administrator role is required for this operation"
            method == "POST" && path.matches(Regex("/api/v1/admin/import-jobs/\\d+/apply")) ->
                "Administrator role is required for this operation"
            method == "POST" && path == "/api/v1/admin/score-adjustments" ->
                "Operator or administrator role is required for this operation"
            method == "GET" && path.matches(Regex("/api/v1/competitions/\\d+/leaderboard")) && request.getParameter("adminView") == "true" ->
                "Operator or administrator role is required for this operation"
            method == "POST" && path.matches(Regex("/api/v1/competitions/\\d+/announcements")) ->
                "Operator or administrator role is required for this operation"
            method == "POST" && path.matches(Regex("/api/v1/competitions/\\d+/transitions")) ->
                "Operator or administrator role is required for this operation"
            method == "POST" && path.matches(Regex("/api/v1/competitions/\\d+/challenges")) ->
                "Author, operator, or administrator role is required for this operation"
            method == "POST" && path.matches(Regex("/api/v1/competitions/\\d+/challenges/\\d+/attachments")) ->
                "Author, operator, or administrator role is required for this operation"
            method == "POST" && path.matches(Regex("/api/v1/competitions/\\d+/challenges/\\d+/attachment-upload-sessions")) ->
                "Author, operator, or administrator role is required for this operation"
            method == "PATCH" && path.matches(Regex("/api/v1/competitions/\\d+/challenges/\\d+")) ->
                "Author, operator, or administrator role is required for this operation"
            method == "POST" && path.matches(Regex("/api/v1/competitions/\\d+/challenges/\\d+/transitions")) ->
                "Author, operator, or administrator role is required for this operation"
            else -> null
        }

    private fun isAuthorized(
        role: Role,
        method: String,
        path: String,
        request: HttpServletRequest,
    ): Boolean =
        when {
            method == "POST" && path == "/api/v1/competitions" -> role == Role.ADMIN
            method == "GET" && path.matches(Regex("/api/v1/admin/competitions/\\d+/export")) -> role.canUseImportExport()
            method == "GET" && path.matches(Regex("/api/v1/admin/competitions/\\d+/overview")) -> role.canViewOperationsOverview()
            method == "GET" && path == "/api/v1/admin/audit-logs" -> role.canReadAuditLogs()
            method == "POST" && path == "/api/v1/admin/import-jobs" -> role.canUseImportExport()
            method == "GET" && path.matches(Regex("/api/v1/admin/import-jobs/\\d+")) -> role.canUseImportExport()
            method == "POST" && path.matches(Regex("/api/v1/admin/import-jobs/\\d+/apply")) -> role.canUseImportExport()
            method == "POST" && path == "/api/v1/admin/score-adjustments" -> role.canAdjustScores()
            method == "GET" && path.matches(Regex("/api/v1/competitions/\\d+/leaderboard")) && request.getParameter("adminView") == "true" -> role.canViewAdminLeaderboard()
            method == "POST" && path.matches(Regex("/api/v1/competitions/\\d+/announcements")) -> role.canOperateCompetition()
            method == "POST" && path.matches(Regex("/api/v1/competitions/\\d+/transitions")) -> role.canOperateCompetition()
            method == "POST" && path.matches(Regex("/api/v1/competitions/\\d+/challenges")) -> role.canManageChallenges()
            method == "POST" && path.matches(Regex("/api/v1/competitions/\\d+/challenges/\\d+/attachments")) -> role.canManageChallenges()
            method == "POST" && path.matches(Regex("/api/v1/competitions/\\d+/challenges/\\d+/attachment-upload-sessions")) -> role.canManageChallenges()
            method == "PATCH" && path.matches(Regex("/api/v1/competitions/\\d+/challenges/\\d+")) -> role.canManageChallenges()
            method == "POST" && path.matches(Regex("/api/v1/competitions/\\d+/challenges/\\d+/transitions")) -> role.canManageChallenges()
            else -> true
        }
}
