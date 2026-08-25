package io.flaggrid.challenge.infrastructure

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.Lob
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table

@Entity
@Table(name = "hints")
class HintEntity(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "challenge_id", nullable = false)
    var challenge: ChallengeEntity? = null,
    @Column(nullable = false, length = 200)
    var title: String = "",
    @Lob
    @Column(nullable = false)
    var bodyMarkdown: String = "",
    @Column(nullable = false)
    var cost: Int = 0,
    @Column(nullable = false)
    var displayOrder: Int = 0,
)
