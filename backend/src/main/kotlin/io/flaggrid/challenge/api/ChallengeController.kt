package io.flaggrid.challenge.api

import io.flaggrid.challenge.application.ChallengeResponse
import io.flaggrid.challenge.application.ChallengeService
import io.flaggrid.challenge.application.CreateAttachmentRequest
import io.flaggrid.challenge.application.CreateAttachmentUploadSessionRequest
import io.flaggrid.challenge.application.CreateChallengeRequest
import io.flaggrid.challenge.application.TransitionChallengeRequest
import io.flaggrid.challenge.application.UpdateChallengeRequest
import io.flaggrid.challenge.application.UnlockHintRequest
import io.flaggrid.challenge.application.UnlockHintResponse
import io.flaggrid.identity.application.AuthUser
import io.flaggrid.identity.application.AuthService
import io.flaggrid.identity.domain.Role
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpSession
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1/competitions/{competitionId}/challenges")
class ChallengeController(
    private val challengeService: ChallengeService,
    private val authService: AuthService,
) {

    @GetMapping
    fun listChallenges(
        @PathVariable competitionId: Long,
        request: HttpServletRequest,
    ): Map<String, List<ChallengeResponse>> =
        mapOf(
            "items" to challengeService.list(
                competitionId,
                includeDrafts = request.isAdminRequest(),
                viewerUsername = request.currentUsername(),
            )
        )

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun createChallenge(
        @PathVariable competitionId: Long,
        @Valid @RequestBody request: CreateChallengeRequest,
        session: HttpSession,
    ): ChallengeResponse = challengeService.create(competitionId, request, authService.requireUser(session).username)

    @PatchMapping("/{challengeId}")
    fun updateChallenge(
        @PathVariable competitionId: Long,
        @PathVariable challengeId: Long,
        @Valid @RequestBody request: UpdateChallengeRequest,
        session: HttpSession,
    ): ChallengeResponse = challengeService.update(competitionId, challengeId, request, authService.requireUser(session).username)

    @PostMapping("/{challengeId}/attachments")
    fun addAttachment(
        @PathVariable competitionId: Long,
        @PathVariable challengeId: Long,
        @Valid @RequestBody request: CreateAttachmentRequest,
        session: HttpSession,
    ): ChallengeResponse = challengeService.addAttachment(
        competitionId,
        challengeId,
        request,
        authService.requireUser(session).username,
    )

    @PostMapping("/{challengeId}/attachment-upload-sessions")
    fun createAttachmentUploadSession(
        @PathVariable competitionId: Long,
        @PathVariable challengeId: Long,
        @Valid @RequestBody request: CreateAttachmentUploadSessionRequest,
        session: HttpSession,
    ) = challengeService.createAttachmentUploadSession(
        competitionId = competitionId,
        challengeId = challengeId,
        request = request,
        actorUsername = authService.requireUser(session).username,
    )

    @GetMapping("/{challengeId}/attachments/{attachmentId}/download-ticket")
    fun createAttachmentDownloadTicket(
        @PathVariable competitionId: Long,
        @PathVariable challengeId: Long,
        @PathVariable attachmentId: Long,
        request: HttpServletRequest,
    ) = challengeService.createAttachmentDownloadTicket(
        competitionId = competitionId,
        challengeId = challengeId,
        attachmentId = attachmentId,
        includeDrafts = request.isAdminRequest(),
    )

    @GetMapping("/{challengeId}")
    fun getChallenge(
        @PathVariable competitionId: Long,
        @PathVariable challengeId: Long,
        request: HttpServletRequest,
    ): ChallengeResponse = challengeService.get(
        competitionId,
        challengeId,
        includeDrafts = request.isAdminRequest(),
        viewerUsername = request.currentUsername(),
    )

    @PostMapping("/{challengeId}/transitions")
    fun transitionChallenge(
        @PathVariable competitionId: Long,
        @PathVariable challengeId: Long,
        @Valid @RequestBody request: TransitionChallengeRequest,
        session: HttpSession,
    ): ChallengeResponse =
        challengeService.transition(competitionId, challengeId, request, authService.requireUser(session).username)

    @PostMapping("/{challengeId}/hints/{hintId}/unlock")
    fun unlockHint(
        @PathVariable competitionId: Long,
        @PathVariable challengeId: Long,
        @PathVariable hintId: Long,
        @Valid @RequestBody request: UnlockHintRequest,
    ): UnlockHintResponse = challengeService.unlockHint(competitionId, challengeId, hintId, request)

    private fun HttpServletRequest.isAdminRequest(): Boolean =
        currentUser()?.role?.canAccessDraftChallenges() == true

    private fun HttpServletRequest.currentUsername(): String? = currentUser()?.username

    private fun HttpServletRequest.currentUser(): AuthUser? =
        getSession(false)?.getAttribute(AuthService.SESSION_KEY) as? AuthUser
}
