package io.flaggrid.identity.application

import io.flaggrid.identity.domain.Role
import io.flaggrid.team.application.CreateTeamRequest
import io.flaggrid.team.application.TeamResponse
import io.flaggrid.team.application.TeamService
import jakarta.servlet.http.HttpSession
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class PublicRegistrationService(
    private val authService: AuthService,
    private val teamService: TeamService,
) {
    @Transactional
    fun register(request: RegisterTeamRequest, session: HttpSession): RegistrationResponse {
        val ownerUsername = request.teamName.trim()
        val teamRequest = CreateTeamRequest(name = ownerUsername)
        authService.requireAvailableUsername(ownerUsername)
        teamService.validateCanCreate(request.competitionId, teamRequest, ownerUsername)

        authService.register(ownerUsername, request.password, Role.USER, session)
        return try {
            val team = teamService.createWithRoster(
                competitionId = request.competitionId,
                request = teamRequest,
                ownerUsername = ownerUsername,
                rosterEntries = request.members.map { member ->
                    member.name.trim().ifBlank { member.email.trim() }
                },
            )
            RegistrationResponse(
                username = ownerUsername,
                role = Role.USER.name,
                team = team,
            )
        } catch (error: RuntimeException) {
            authService.unregister(ownerUsername)
            throw error
        }
    }
}

data class RegistrationResponse(
    val username: String,
    val role: String,
    val team: TeamResponse,
)
