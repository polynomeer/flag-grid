package io.flaggrid.leaderboard.application

import io.flaggrid.competition.domain.CompetitionStatus
import io.flaggrid.competition.application.CompetitionService
import io.flaggrid.scoring.infrastructure.ScoreEventRepository
import io.flaggrid.team.infrastructure.TeamRepository
import org.springframework.stereotype.Service

@Service
class LeaderboardService(
    private val competitionService: CompetitionService,
    private val teamRepository: TeamRepository,
    private val scoreEventRepository: ScoreEventRepository,
) {
    fun getLeaderboard(competitionId: Long): List<LeaderboardEntryResponse> {
        val competition = competitionService.getEntity(competitionId)
        val teams = teamRepository.findAllByCompetitionIdOrderByTotalScoreDescCreatedAtAsc(competitionId)
        if (competition.status != CompetitionStatus.FROZEN || competition.freezesAt == null) {
            return teams
                .mapIndexed { index, team ->
                    LeaderboardEntryResponse(
                        rank = index + 1,
                        teamId = team.id ?: error("team id is required"),
                        teamName = team.name,
                        totalScore = team.totalScore,
                    )
                }
        }

        val frozenScores = scoreEventRepository.findAllByCompetitionIdAndOccurredAtLessThanEqual(
            competitionId,
            competition.freezesAt ?: error("freeze time is required"),
        ).groupBy { it.team?.id ?: error("team id is required") }
            .mapValues { (_, events) -> events.sumOf { it.points } }

        return teams
            .sortedWith(
                compareByDescending<io.flaggrid.team.infrastructure.TeamEntity> { team ->
                    frozenScores[team.id ?: error("team id is required")] ?: 0
                }.thenBy { it.createdAt }
            )
            .mapIndexed { index, team ->
                LeaderboardEntryResponse(
                    rank = index + 1,
                    teamId = team.id ?: error("team id is required"),
                    teamName = team.name,
                    totalScore = frozenScores[team.id ?: error("team id is required")] ?: 0,
                )
            }
    }

    fun getAdminLeaderboard(competitionId: Long): List<LeaderboardEntryResponse> {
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
