package io.flaggrid.challenge.domain

enum class ChallengeStatus {
    DRAFT,
    OPEN,
    CLOSED,
}

data class Challenge(
    val id: Long,
    val competitionId: Long,
    val slug: String,
    val title: String,
    val category: String,
    val bodyMarkdown: String,
    val status: ChallengeStatus,
    val score: Int,
    val flag: String,
)
