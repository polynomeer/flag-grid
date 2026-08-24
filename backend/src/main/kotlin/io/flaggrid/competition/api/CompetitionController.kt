package io.flaggrid.competition.api

import io.flaggrid.competition.application.CompetitionResponse
import io.flaggrid.competition.application.CompetitionService
import io.flaggrid.competition.application.CreateCompetitionRequest
import io.flaggrid.competition.application.TransitionCompetitionRequest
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
@RequestMapping("/api/v1/competitions")
class CompetitionController(
    private val competitionService: CompetitionService,
) {

    @GetMapping
    fun listCompetitions(): Map<String, List<CompetitionResponse>> =
        mapOf("items" to competitionService.list())

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun createCompetition(@Valid @RequestBody request: CreateCompetitionRequest): CompetitionResponse =
        competitionService.create(request)

    @GetMapping("/{competitionId}")
    fun getCompetition(@PathVariable competitionId: Long): CompetitionResponse =
        competitionService.get(competitionId)

    @PostMapping("/{competitionId}/transitions")
    fun transitionCompetition(
        @PathVariable competitionId: Long,
        @Valid @RequestBody request: TransitionCompetitionRequest,
    ): CompetitionResponse = competitionService.transition(competitionId, request)
}
