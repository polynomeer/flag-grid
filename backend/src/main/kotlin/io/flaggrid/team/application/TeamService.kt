package io.flaggrid.team.application

import io.flaggrid.competition.application.CompetitionService
import io.flaggrid.shared.domain.ConflictException
import io.flaggrid.shared.domain.NotFoundException
import io.flaggrid.team.domain.ScoreVisibility
import io.flaggrid.team.domain.TeamStatus
import io.flaggrid.team.infrastructure.TeamEntity
import io.flaggrid.team.infrastructure.TeamRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

@Service
class TeamService(
    private val competitionService: CompetitionService,
    private val teamRepository: TeamRepository,
) {
    fun list(competitionId: Long): List<TeamResponse> {
        competitionService.getEntity(competitionId)
        return teamRepository.findAllByCompetitionIdOrderByIdAsc(competitionId).map { it.toResponse() }
    }

    @Transactional
    fun create(competitionId: Long, request: CreateTeamRequest): TeamResponse {
        val competition = competitionService.getEntity(competitionId)
        if (teamRepository.existsByCompetitionIdAndName(competitionId, request.name)) {
            throw ConflictException(
                code = "TEAM-001",
                title = "Duplicate team name",
                message = "Team name '${request.name}' already exists in competition $competitionId",
            )
        }

        return teamRepository.save(
            TeamEntity(
                competition = competition,
                name = request.name,
                status = TeamStatus.ACTIVE,
                scoreVisibility = ScoreVisibility.PUBLIC,
                totalScore = 0,
                createdAt = Instant.now(),
            )
        ).toResponse()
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
        )
}
