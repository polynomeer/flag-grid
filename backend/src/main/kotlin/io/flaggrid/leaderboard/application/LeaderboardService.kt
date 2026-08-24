package io.flaggrid.leaderboard.application

import io.flaggrid.competition.application.CompetitionService
import io.flaggrid.team.infrastructure.TeamRepository
import org.springframework.stereotype.Service

@Service
class LeaderboardService(
    private val competitionService: CompetitionService,
    private val teamRepository: TeamRepository,
) {
    fun getLeaderboard(competitionId: Long): List<LeaderboardEntryResponse> {
        competitionService.getEntity(competitionId)
        return teamRepository.findAllByCompetitionIdOrderByTotalScoreDescCreatedAtAsc(competitionId)
            .mapIndexed { index, team ->
                LeaderboardEntryResponse(
                    rank = index + 1,
                    teamId = team.id ?: error("team id is required"),
                    teamName = team.name,
                    totalScore = team.totalScore,
                )
            }
    }
}
