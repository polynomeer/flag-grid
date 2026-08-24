package io.flaggrid.submission.infrastructure

import io.flaggrid.challenge.infrastructure.ChallengeEntity
import io.flaggrid.competition.infrastructure.CompetitionEntity
import io.flaggrid.team.infrastructure.TeamEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import java.time.Instant

@Entity
@Table(name = "challenge_solves")
class ChallengeSolveEntity(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "competition_id", nullable = false)
    var competition: CompetitionEntity? = null,
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "team_id", nullable = false)
    var team: TeamEntity? = null,
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "challenge_id", nullable = false)
    var challenge: ChallengeEntity? = null,
    @Column(nullable = false)
    var score: Int = 0,
    @Column(nullable = false)
    var solvedAt: Instant = Instant.now(),
)
