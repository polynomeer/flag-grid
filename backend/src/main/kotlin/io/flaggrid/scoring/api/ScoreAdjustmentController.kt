package io.flaggrid.scoring.api

import io.flaggrid.identity.application.AuthService
import io.flaggrid.scoring.application.CreateScoreAdjustmentRequest
import io.flaggrid.scoring.application.ScoreAdjustmentResponse
import io.flaggrid.scoring.application.ScoreAdjustmentService
import jakarta.servlet.http.HttpSession
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/v1/admin/score-adjustments")
class ScoreAdjustmentController(
    private val scoreAdjustmentService: ScoreAdjustmentService,
    private val authService: AuthService,
) {
    @PostMapping
    fun createScoreAdjustment(
        @RequestHeader("Idempotency-Key") idempotencyKey: String,
        @Valid @RequestBody request: CreateScoreAdjustmentRequest,
        session: HttpSession,
    ): ScoreAdjustmentResponse {
        val actor = authService.requireUser(session)
        return scoreAdjustmentService.adjust(idempotencyKey, request, actor.username, actor.role.name)
    }
}
