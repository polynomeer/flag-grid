package io.flaggrid.team.infrastructure

import io.flaggrid.competition.infrastructure.CompetitionEntity
import io.flaggrid.team.domain.TeamMemberRole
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

@Entity
@Table(name = "team_members")
class TeamMemberEntity(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "competition_id", nullable = false)
    var competition: CompetitionEntity? = null,
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "team_id", nullable = false)
    var team: TeamEntity? = null,
    @Column(nullable = false, length = 100)
    var username: String = "",
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    var role: TeamMemberRole = TeamMemberRole.MEMBER,
    @Column(nullable = false)
    var joinedAt: Instant = Instant.now(),
)
