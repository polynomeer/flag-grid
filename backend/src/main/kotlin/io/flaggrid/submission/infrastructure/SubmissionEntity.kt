package io.flaggrid.submission.infrastructure

import io.flaggrid.challenge.infrastructure.ChallengeEntity
import io.flaggrid.competition.infrastructure.CompetitionEntity
import io.flaggrid.submission.domain.SubmissionResult
import io.flaggrid.team.infrastructure.TeamEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "submissions")
class SubmissionEntity(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "competition_id", nullable = false)
    var competition: CompetitionEntity? = null,
    @Column(nullable = false, unique = true)
    var requestId: UUID = UUID.randomUUID(),
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "team_id", nullable = false)
    var team: TeamEntity? = null,
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "challenge_id", nullable = false)
    var challenge: ChallengeEntity? = null,
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    var result: SubmissionResult = SubmissionResult.INCORRECT,
    @Column(nullable = false)
    var awardedScore: Int = 0,
    @Column(nullable = false)
    var submittedAt: Instant = Instant.now(),
)
