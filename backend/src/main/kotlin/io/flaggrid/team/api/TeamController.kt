package io.flaggrid.team.api

import io.flaggrid.team.application.CreateTeamRequest
import io.flaggrid.team.application.CurrentTeamMembershipResponse
import io.flaggrid.team.application.JoinTeamRequest
import io.flaggrid.team.application.TeamMemberResponse
import io.flaggrid.team.application.TeamResponse
import io.flaggrid.team.application.TeamService
import io.flaggrid.identity.application.AuthService
import jakarta.servlet.http.HttpSession
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1/competitions/{competitionId}/teams")
class TeamController(
    private val teamService: TeamService,
    private val authService: AuthService,
) {
    @GetMapping
    fun listTeams(@PathVariable competitionId: Long): Map<String, List<TeamResponse>> =
        mapOf("items" to teamService.list(competitionId))

    @GetMapping("/me")
    fun currentTeamMembership(
        @PathVariable competitionId: Long,
        session: HttpSession,
    ): CurrentTeamMembershipResponse =
        teamService.currentMembership(competitionId, authService.requireUser(session).username)

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun createTeam(
        @PathVariable competitionId: Long,
        @Valid @RequestBody request: CreateTeamRequest,
        session: HttpSession,
    ): TeamResponse = teamService.create(competitionId, request, authService.requireUser(session).username)

    @GetMapping("/{teamId}/members")
    fun listMembers(
        @PathVariable competitionId: Long,
        @PathVariable teamId: Long,
    ): Map<String, List<TeamMemberResponse>> =
        mapOf("items" to teamService.listMembers(competitionId, teamId))

    @PostMapping("/{teamId}/members")
    fun joinTeam(
        @PathVariable competitionId: Long,
        @PathVariable teamId: Long,
        @Valid @RequestBody request: JoinTeamRequest,
        session: HttpSession,
    ): TeamMemberResponse = teamService.join(competitionId, teamId, authService.requireUser(session).username)
}
