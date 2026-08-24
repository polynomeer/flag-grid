package io.flaggrid.announcement.api

import io.flaggrid.announcement.application.AnnouncementResponse
import io.flaggrid.announcement.application.AnnouncementService
import io.flaggrid.announcement.application.CreateAnnouncementRequest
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
@RequestMapping("/api/v1/competitions/{competitionId}/announcements")
class AnnouncementController(
    private val announcementService: AnnouncementService,
    private val authService: AuthService,
) {
    @GetMapping
    fun listAnnouncements(@PathVariable competitionId: Long): Map<String, List<AnnouncementResponse>> =
        mapOf("items" to announcementService.list(competitionId))

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun createAnnouncement(
        @PathVariable competitionId: Long,
        @Valid @RequestBody request: CreateAnnouncementRequest,
        session: HttpSession,
    ): AnnouncementResponse =
        announcementService.create(competitionId, request, authService.requireUser(session).username)
}
