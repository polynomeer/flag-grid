package io.flaggrid.submission.application

import io.flaggrid.challenge.application.ChallengeService
import io.flaggrid.competition.application.CompetitionService
import io.flaggrid.shared.domain.ConflictException
import org.springframework.stereotype.Service
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

@Service
class SubmissionService(
    private val competitionService: CompetitionService,
    private val challengeService: ChallengeService,
) {
    private val sequence = AtomicLong(0)
    private val submissionsByIdempotencyKey = ConcurrentHashMap<String, SubmissionResponse>()
    private val solvedKeys = ConcurrentHashMap<String, Boolean>()

    fun submit(
        competitionId: Long,
        challengeId: Long,
        idempotencyKey: String,
        request: SubmitFlagRequest,
    ): SubmissionResponse {
        competitionService.get(competitionId)
        val challenge = challengeService.findRaw(competitionId, challengeId)
        UUID.fromString(idempotencyKey)

        submissionsByIdempotencyKey[idempotencyKey]?.let { return it }

        val solveKey = "${competitionId}:${request.teamId}:${challengeId}"
        if (solvedKeys.putIfAbsent(solveKey, true) != null) {
            throw ConflictException(
                code = "SUBMISSION-003",
                title = "Already solved",
                message = "Team ${request.teamId} already solved challenge $challengeId",
            )
        }

        val response = SubmissionResponse(
            submissionId = sequence.incrementAndGet(),
            result = if (request.flag == challenge.flag) "CORRECT" else "INCORRECT",
            awardedScore = if (request.flag == challenge.flag) challenge.score else 0,
        )

        if (response.result == "INCORRECT") {
            solvedKeys.remove(solveKey)
        }

        submissionsByIdempotencyKey[idempotencyKey] = response
        return response
    }
}
