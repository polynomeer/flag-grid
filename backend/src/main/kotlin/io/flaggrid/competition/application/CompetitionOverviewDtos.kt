package io.flaggrid.competition.application

import java.time.Instant

data class CompetitionOverviewResponse(
    val competition: CompetitionOverviewCompetition,
    val teams: CompetitionOverviewTeams,
    val challenges: CompetitionOverviewChallenges,
    val attachments: CompetitionOverviewAttachments,
    val activity: CompetitionOverviewActivity,
)

data class CompetitionOverviewCompetition(
    val id: Long,
    val slug: String,
    val title: String,
    val mode: String,
    val status: String,
    val startsAt: Instant?,
    val freezesAt: Instant?,
    val endsAt: Instant?,
)

data class CompetitionOverviewTeams(
    val total: Int,
    val active: Int,
    val disabled: Int,
    val topTeam: CompetitionOverviewTopTeam?,
)

data class CompetitionOverviewTopTeam(
    val id: Long,
    val name: String,
    val totalScore: Int,
)

data class CompetitionOverviewChallenges(
    val total: Int,
    val draft: Int,
    val open: Int,
    val closed: Int,
)

data class CompetitionOverviewAttachments(
    val total: Int,
    val uploaded: Int,
    val pending: Int,
)

data class CompetitionOverviewActivity(
    val announcements: Int,
    val submissions: Int,
    val correctSubmissions: Int,
    val incorrectSubmissions: Int,
    val scoreEvents: Int,
    val lastSubmissionAt: Instant?,
    val lastAnnouncementAt: Instant?,
    val lastScoreEventAt: Instant?,
)
