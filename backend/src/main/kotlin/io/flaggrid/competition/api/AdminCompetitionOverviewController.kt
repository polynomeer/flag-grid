package io.flaggrid.competition.api

import io.flaggrid.competition.application.CompetitionOverviewResponse
import io.flaggrid.competition.application.CompetitionOverviewService
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1/admin/competitions/{competitionId}/overview")
class AdminCompetitionOverviewController(
    private val competitionOverviewService: CompetitionOverviewService,
) {
    @GetMapping
    fun getOverview(
        @PathVariable competitionId: Long,
    ): CompetitionOverviewResponse = competitionOverviewService.get(competitionId)
}
