package io.flaggrid.competition.domain

import java.time.Instant

enum class CompetitionStatus {
    DRAFT,
    READY,
    RUNNING,
    FROZEN,
    FINISHED,
}

data class Competition(
    val id: Long,
    val slug: String,
    val title: String,
    val mode: String,
    val status: CompetitionStatus,
    val startsAt: Instant? = null,
    val freezesAt: Instant? = null,
    val endsAt: Instant? = null,
)
