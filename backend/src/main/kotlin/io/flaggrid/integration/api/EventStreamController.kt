package io.flaggrid.integration.api

import io.flaggrid.competition.application.CompetitionService
import io.flaggrid.integration.application.EventStreamService
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1/competitions/{competitionId}/events")
class EventStreamController(
    private val competitionService: CompetitionService,
    private val eventStreamService: EventStreamService,
) {
    @GetMapping(produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
    fun streamCompetitionEvents(
        @PathVariable competitionId: Long,
        @RequestHeader(name = "Last-Event-ID", required = false) lastEventId: String?,
    ): ResponseEntity<String> {
        competitionService.getEntity(competitionId)
        return ResponseEntity.ok()
            .contentType(MediaType.TEXT_EVENT_STREAM)
            .body(eventStreamService.stream(competitionId, lastEventId?.toLongOrNull()))
    }
}
