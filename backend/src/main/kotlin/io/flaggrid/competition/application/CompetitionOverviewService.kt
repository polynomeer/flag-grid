package io.flaggrid.competition.application

import io.flaggrid.challenge.application.AttachmentStoragePort
import io.flaggrid.challenge.domain.ChallengeStatus
import io.flaggrid.challenge.infrastructure.AttachmentRepository
import io.flaggrid.challenge.infrastructure.ChallengeRepository
import io.flaggrid.announcement.infrastructure.AnnouncementRepository
import io.flaggrid.scoring.infrastructure.ScoreEventRepository
import io.flaggrid.submission.domain.SubmissionResult
import io.flaggrid.submission.infrastructure.SubmissionRepository
import io.flaggrid.team.domain.TeamStatus
import io.flaggrid.team.infrastructure.TeamRepository
import org.springframework.stereotype.Service

@Service
class CompetitionOverviewService(
    private val competitionService: CompetitionService,
    private val challengeRepository: ChallengeRepository,
    private val attachmentRepository: AttachmentRepository,
    private val announcementRepository: AnnouncementRepository,
    private val submissionRepository: SubmissionRepository,
    private val scoreEventRepository: ScoreEventRepository,
    private val teamRepository: TeamRepository,
    private val attachmentStorage: AttachmentStoragePort,
) {
    fun get(competitionId: Long): CompetitionOverviewResponse {
        val competition = competitionService.getEntity(competitionId)
        val teams = teamRepository.findAllByCompetitionIdOrderByTotalScoreDescCreatedAtAsc(competitionId)
        val challenges = challengeRepository.findAllByCompetitionIdOrderByIdAsc(competitionId)
        val attachments = challenges.flatMap { challenge ->
            val challengeId = challenge.id ?: error("challenge id is required")
            attachmentRepository.findAllByChallengeIdOrderByIdAsc(challengeId)
        }
        val announcements = announcementRepository.findAllByCompetitionIdOrderByCreatedAtDescIdDesc(competitionId)
        val submissions = submissionRepository.findAllByCompetitionIdOrderBySubmittedAtDescIdDesc(competitionId)
        val scoreEvents = scoreEventRepository.findAllByCompetitionIdOrderByOccurredAtDescIdDesc(competitionId)
        val uploadedAttachmentCount = attachments.count { attachment ->
            attachmentStorage.hasAttachmentContent(attachment.id ?: error("attachment id is required"))
        }

        return CompetitionOverviewResponse(
            competition = CompetitionOverviewCompetition(
                id = competition.id ?: error("competition id is required"),
                slug = competition.slug,
                title = competition.title,
                mode = competition.mode,
                status = competition.status.name,
                startsAt = competition.startsAt,
                freezesAt = competition.freezesAt,
                endsAt = competition.endsAt,
            ),
            teams = CompetitionOverviewTeams(
                total = teams.size,
                active = teams.count { it.status == TeamStatus.ACTIVE },
                disabled = teams.count { it.status == TeamStatus.DISABLED },
                topTeam = teams.firstOrNull()?.let { team ->
                    CompetitionOverviewTopTeam(
                        id = team.id ?: error("team id is required"),
                        name = team.name,
                        totalScore = team.totalScore,
                    )
                },
            ),
            challenges = CompetitionOverviewChallenges(
                total = challenges.size,
                draft = challenges.count { it.status == ChallengeStatus.DRAFT },
                open = challenges.count { it.status == ChallengeStatus.OPEN },
                closed = challenges.count { it.status == ChallengeStatus.CLOSED },
            ),
            attachments = CompetitionOverviewAttachments(
                total = attachments.size,
                uploaded = uploadedAttachmentCount,
                pending = attachments.size - uploadedAttachmentCount,
            ),
            activity = CompetitionOverviewActivity(
                announcements = announcements.size,
                submissions = submissions.size,
                correctSubmissions = submissions.count { it.result == SubmissionResult.CORRECT },
                incorrectSubmissions = submissions.count { it.result == SubmissionResult.INCORRECT },
                scoreEvents = scoreEvents.size,
                lastSubmissionAt = submissions.firstOrNull()?.submittedAt,
                lastAnnouncementAt = announcements.firstOrNull()?.createdAt,
                lastScoreEventAt = scoreEvents.firstOrNull()?.occurredAt,
            ),
        )
    }
}
