package io.flaggrid.competition.application

import io.flaggrid.competition.domain.Competition
import io.flaggrid.competition.domain.CompetitionStatus
import io.flaggrid.shared.domain.NotFoundException
import org.springframework.stereotype.Service
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

@Service
class CompetitionService {
    private val sequence = AtomicLong(0)
    private val competitions = ConcurrentHashMap<Long, Competition>()

    fun list(): List<CompetitionResponse> =
        competitions.values
            .sortedBy { it.id }
            .map { it.toResponse() }

    fun create(request: CreateCompetitionRequest): CompetitionResponse {
        val id = sequence.incrementAndGet()
        val competition = Competition(
            id = id,
            slug = request.slug,
            title = request.title,
            mode = request.mode,
            status = CompetitionStatus.DRAFT,
            startsAt = request.startsAt,
            freezesAt = request.freezesAt,
            endsAt = request.endsAt,
        )
        competitions[id] = competition
        return competition.toResponse()
    }

    fun get(id: Long): CompetitionResponse =
        competitions[id]?.toResponse()
            ?: throw NotFoundException(
                code = "COMPETITION-404",
                title = "Competition not found",
                message = "Competition $id does not exist",
            )

    private fun Competition.toResponse(): CompetitionResponse =
        CompetitionResponse(
            id = id,
            slug = slug,
            title = title,
            mode = mode,
            status = status.name,
            startsAt = startsAt,
            freezesAt = freezesAt,
            endsAt = endsAt,
        )
}
