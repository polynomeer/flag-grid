package io.flaggrid.challenge.api

import io.flaggrid.challenge.application.ChallengeResponse
import io.flaggrid.challenge.application.ChallengeService
import io.flaggrid.challenge.application.CreateChallengeRequest
import io.flaggrid.challenge.application.TransitionChallengeRequest
import io.flaggrid.challenge.application.UnlockHintRequest
import io.flaggrid.challenge.application.UnlockHintResponse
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
@RequestMapping("/api/v1/competitions/{competitionId}/challenges")
class ChallengeController(
    private val challengeService: ChallengeService,
    private val authService: AuthService,
) {

    @GetMapping
    fun listChallenges(@PathVariable competitionId: Long): Map<String, List<ChallengeResponse>> =
        mapOf("items" to challengeService.list(competitionId))

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun createChallenge(
        @PathVariable competitionId: Long,
        @Valid @RequestBody request: CreateChallengeRequest,
        session: HttpSession,
    ): ChallengeResponse = challengeService.create(competitionId, request, authService.requireUser(session).username)

    @GetMapping("/{challengeId}")
    fun getChallenge(
        @PathVariable competitionId: Long,
        @PathVariable challengeId: Long,
    ): ChallengeResponse = challengeService.get(competitionId, challengeId)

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
}
