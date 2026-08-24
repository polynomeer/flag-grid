package io.flaggrid.leaderboard.api

import io.flaggrid.leaderboard.application.LeaderboardEntryResponse
import io.flaggrid.leaderboard.application.LeaderboardService
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1/competitions/{competitionId}/leaderboard")
class LeaderboardController(
    private val leaderboardService: LeaderboardService,
) {
    @GetMapping
    fun getLeaderboard(
        @PathVariable competitionId: Long,
        @RequestParam(required = false, defaultValue = "false") adminView: Boolean,
    ): Map<String, List<LeaderboardEntryResponse>> =
        mapOf("items" to if (adminView) leaderboardService.getAdminLeaderboard(competitionId) else leaderboardService.getLeaderboard(competitionId))
}
