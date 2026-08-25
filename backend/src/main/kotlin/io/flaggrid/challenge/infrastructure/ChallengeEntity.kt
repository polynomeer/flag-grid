package io.flaggrid.challenge.infrastructure

import io.flaggrid.challenge.domain.ChallengeStatus
import io.flaggrid.competition.infrastructure.CompetitionEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.Lob
import jakarta.persistence.ManyToOne
import jakarta.persistence.OneToMany
import jakarta.persistence.Table

@Entity
@Table(name = "challenges")
class ChallengeEntity(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "competition_id", nullable = false)
    var competition: CompetitionEntity? = null,
    @Column(nullable = false, length = 100)
    var slug: String = "",
    @Column(nullable = false, length = 200)
    var title: String = "",
    @Column(nullable = false, length = 64)
    var category: String = "",
    @Lob
    @Column(nullable = false)
    var bodyMarkdown: String = "",
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    var status: ChallengeStatus = ChallengeStatus.OPEN,
    @Column(nullable = false)
    var score: Int = 0,
    @Column(nullable = false, length = 255)
    var flagSecret: String = "",
    @OneToMany(mappedBy = "challenge")
    var hints: MutableList<HintEntity> = mutableListOf(),
)
