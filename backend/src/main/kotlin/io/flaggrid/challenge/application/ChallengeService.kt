package io.flaggrid.challenge.application

import io.flaggrid.challenge.domain.Challenge
import io.flaggrid.challenge.domain.ChallengeStatus
import io.flaggrid.competition.application.CompetitionService
import io.flaggrid.shared.domain.NotFoundException
import org.springframework.stereotype.Service
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

@Service
class ChallengeService(
    private val competitionService: CompetitionService,
) {
    private val sequence = AtomicLong(0)
    private val challenges = ConcurrentHashMap<Long, Challenge>()

    fun list(competitionId: Long): List<ChallengeResponse> {
        competitionService.get(competitionId)
        return challenges.values
            .filter { it.competitionId == competitionId }
            .sortedBy { it.id }
            .map { it.toResponse() }
    }

    fun create(competitionId: Long, request: CreateChallengeRequest): ChallengeResponse {
        competitionService.get(competitionId)
        val id = sequence.incrementAndGet()
        val challenge = Challenge(
            id = id,
            competitionId = competitionId,
            slug = request.slug,
            title = request.title,
            category = request.category,
            bodyMarkdown = request.bodyMarkdown,
            status = ChallengeStatus.OPEN,
            score = request.score,
            flag = request.flag,
        )
        challenges[id] = challenge
        return challenge.toResponse()
    }

    fun get(competitionId: Long, challengeId: Long): ChallengeResponse =
        findRaw(competitionId, challengeId).toResponse()

    fun findRaw(competitionId: Long, challengeId: Long): Challenge =
        challenges[challengeId]
            ?.takeIf { it.competitionId == competitionId }
            ?: throw NotFoundException(
                code = "CHALLENGE-404",
                title = "Challenge not found",
                message = "Challenge $challengeId does not exist in competition $competitionId",
            )

    private fun Challenge.toResponse(): ChallengeResponse =
        ChallengeResponse(
            id = id,
            competitionId = competitionId,
            slug = slug,
            title = title,
            category = category,
            bodyMarkdown = bodyMarkdown,
            status = status.name,
            score = score,
        )
}
