package io.flaggrid.submission.api

import io.flaggrid.submission.application.SubmissionResponse
import io.flaggrid.submission.application.SubmissionService
import io.flaggrid.submission.application.SubmitFlagRequest
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1/competitions/{competitionId}/challenges/{challengeId}/submissions")
class SubmissionController(
    private val submissionService: SubmissionService,
) {

    @PostMapping
    fun submitFlag(
        @PathVariable competitionId: Long,
        @PathVariable challengeId: Long,
        @RequestHeader("Idempotency-Key") idempotencyKey: String,
        @Valid @RequestBody request: SubmitFlagRequest,
    ): SubmissionResponse = submissionService.submit(competitionId, challengeId, idempotencyKey, request)
}
