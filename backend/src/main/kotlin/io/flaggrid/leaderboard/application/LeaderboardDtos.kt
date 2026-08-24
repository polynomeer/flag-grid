package io.flaggrid.leaderboard.application

data class LeaderboardEntryResponse(
    val rank: Int,
    val teamId: Long,
    val teamName: String,
    val totalScore: Int,
)
