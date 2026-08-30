package io.flaggrid.team.application

import io.flaggrid.competition.application.CompetitionService
import io.flaggrid.shared.domain.BadRequestException
import io.flaggrid.shared.domain.ConflictException
import io.flaggrid.shared.domain.NotFoundException
import io.flaggrid.shared.domain.UnauthorizedException
import io.flaggrid.team.domain.TeamMemberRole
import io.flaggrid.team.domain.ScoreVisibility
import io.flaggrid.team.domain.TeamStatus
import io.flaggrid.submission.infrastructure.ChallengeSolveRepository
import io.flaggrid.team.infrastructure.TeamMemberEntity
import io.flaggrid.team.infrastructure.TeamMemberRepository
import io.flaggrid.team.infrastructure.TeamEntity
import io.flaggrid.team.infrastructure.TeamRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

@Service
class TeamService(
    private val competitionService: CompetitionService,
    private val teamRepository: TeamRepository,
    private val teamMemberRepository: TeamMemberRepository,
    private val challengeSolveRepository: ChallengeSolveRepository,
) {
    companion object {
        private const val MAX_TEAM_OR_MEMBER_NAME_LENGTH = 100
    }

    fun list(competitionId: Long): List<TeamResponse> {
        competitionService.getEntity(competitionId)
        return teamRepository.findAllByCompetitionIdOrderByIdAsc(competitionId).map { it.toResponse() }
    }

    @Transactional
    fun create(competitionId: Long, request: CreateTeamRequest, username: String): TeamResponse {
        return createWithRoster(competitionId, request, username, emptyList())
    }

    fun validateCanCreate(competitionId: Long, request: CreateTeamRequest, username: String) {
        requireValidRosterName(request.name, "team name")
        if (teamRepository.existsByCompetitionIdAndName(competitionId, request.name)) {
            throw ConflictException(
                code = "TEAM-001",
                title = "Duplicate team name",
                message = "Team name '${request.name}' already exists in competition $competitionId",
            )
        }
        if (teamMemberRepository.existsByCompetitionIdAndUsername(competitionId, username)) {
            throw ConflictException(
                code = "TEAM-002",
                title = "User already joined a team",
                message = "User $username already belongs to a team in competition $competitionId",
            )
        }
    }

    @Transactional
    fun createWithRoster(
        competitionId: Long,
        request: CreateTeamRequest,
        ownerUsername: String,
        rosterEntries: List<String>,
    ): TeamResponse {
        val competition = competitionService.getEntity(competitionId)
        validateCanCreate(competitionId, request, ownerUsername)
        val normalizedRosterEntries = normalizeRosterEntries(competitionId, ownerUsername, rosterEntries)

        val team = teamRepository.save(
            TeamEntity(
                competition = competition,
                name = request.name,
                status = TeamStatus.ACTIVE,
                scoreVisibility = ScoreVisibility.PUBLIC,
                totalScore = 0,
                createdAt = Instant.now(),
            )
        )
        teamMemberRepository.save(
            TeamMemberEntity(
                competition = competition,
                team = team,
                username = ownerUsername,
                role = TeamMemberRole.OWNER,
                joinedAt = Instant.now(),
            )
        )
        normalizedRosterEntries
            .forEach { rosterUsername ->
                teamMemberRepository.save(
                    TeamMemberEntity(
                        competition = competition,
                        team = team,
                        username = rosterUsername,
                        role = TeamMemberRole.MEMBER,
                        joinedAt = Instant.now(),
                    )
                )
            }
        return team.toResponse()
    }

    private fun normalizeRosterEntries(
        competitionId: Long,
        ownerUsername: String,
        rosterEntries: List<String>,
    ): List<String> =
        rosterEntries
            .asSequence()
            .map(String::trim)
            .filter(String::isNotBlank)
            .filter { it != ownerUsername }
            .onEach { requireValidRosterName(it, "team member name") }
            .distinct()
            .onEach { rosterUsername ->
                if (teamMemberRepository.existsByCompetitionIdAndUsername(competitionId, rosterUsername)) {
                    throw ConflictException(
                        code = "TEAM-003",
                        title = "Team member already joined",
                        message = "User $rosterUsername already belongs to a team in competition $competitionId",
                    )
                }
            }
            .toList()

    private fun requireValidRosterName(value: String, fieldName: String) {
        val normalizedValue = value.trim()
        if (normalizedValue.isBlank()) {
            throw BadRequestException(
                code = "TEAM-400",
                title = "Invalid $fieldName",
                message = "${fieldLabel(fieldName)} is required",
            )
        }
        if (normalizedValue.length > MAX_TEAM_OR_MEMBER_NAME_LENGTH) {
            throw BadRequestException(
                code = "TEAM-400",
                title = "Invalid $fieldName",
                message = "${fieldLabel(fieldName)} must be at most $MAX_TEAM_OR_MEMBER_NAME_LENGTH characters",
            )
        }
    }

    private fun fieldLabel(fieldName: String): String =
        fieldName.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }

    fun listMembers(competitionId: Long, teamId: Long): List<TeamMemberResponse> {
        getEntity(competitionId, teamId)
        return teamMemberRepository.findAllByTeamIdOrderByIdAsc(teamId).map { member ->
            TeamMemberResponse(
                id = member.id ?: error("team member id is required"),
                teamId = member.team?.id ?: error("team id is required"),
                username = member.username,
                role = member.role.name,
            )
        }
    }

    @Transactional
    fun join(competitionId: Long, teamId: Long, username: String): TeamMemberResponse {
        val team = getEntity(competitionId, teamId)
        if (teamMemberRepository.existsByTeamIdAndUsername(teamId, username)) {
            return teamMemberRepository.findAllByTeamIdOrderByIdAsc(teamId)
                .first { it.username == username }
                .toResponse()
        }
        if (teamMemberRepository.existsByCompetitionIdAndUsername(competitionId, username)) {
            throw ConflictException(
                code = "TEAM-002",
                title = "User already joined a team",
                message = "User $username already belongs to a team in competition $competitionId",
            )
        }

        return teamMemberRepository.save(
            TeamMemberEntity(
                competition = team.competition,
                team = team,
                username = username,
                role = TeamMemberRole.MEMBER,
                joinedAt = Instant.now(),
            )
        ).toResponse()
    }

    fun findTeamIdByUsername(competitionId: Long, username: String): Long? =
        teamMemberRepository.findByCompetitionIdAndUsername(competitionId, username)?.team?.id

    fun currentMembership(competitionId: Long, username: String): CurrentTeamMembershipResponse {
        val teamId = findTeamIdByUsername(competitionId, username)
            ?: throw UnauthorizedException(
                code = "TEAM-403",
                title = "Team membership required",
                message = "User $username has not joined a team in competition $competitionId",
            )
        return CurrentTeamMembershipResponse(teamId = teamId)
    }

    fun getEntity(competitionId: Long, teamId: Long): TeamEntity =
        teamRepository.findById(teamId)
            .filter { it.competition?.id == competitionId }
            .orElseThrow {
                NotFoundException(
                    code = "TEAM-404",
                    title = "Team not found",
                    message = "Team $teamId does not exist in competition $competitionId",
                )
            }

    private fun TeamEntity.toResponse(): TeamResponse =
        TeamResponse(
            id = id ?: error("team id is required"),
            competitionId = competition?.id ?: error("competition id is required"),
            name = name,
            status = status.name,
            scoreVisibility = scoreVisibility.name,
            totalScore = totalScore,
            memberCount = teamMemberRepository.countByTeamId(id ?: error("team id is required")),
            capturedChallengeCount = challengeSolveRepository.countByCompetitionIdAndTeamId(
                competition?.id ?: error("competition id is required"),
                id ?: error("team id is required"),
            ),
        )

    private fun TeamMemberEntity.toResponse(): TeamMemberResponse =
        TeamMemberResponse(
            id = id ?: error("team member id is required"),
            teamId = team?.id ?: error("team id is required"),
            username = username,
            role = role.name,
        )
}
