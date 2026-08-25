package io.flaggrid.identity.domain

enum class Role {
    AUTHOR,
    OPERATOR,
    ADMIN,
    USER,

    ;

    fun canAccessDraftChallenges(): Boolean =
        this == AUTHOR || this == OPERATOR || this == ADMIN

    fun canManageChallenges(): Boolean =
        this == AUTHOR || this == OPERATOR || this == ADMIN

    fun canOperateCompetition(): Boolean =
        this == OPERATOR || this == ADMIN

    fun canReadAuditLogs(): Boolean =
        this == OPERATOR || this == ADMIN

    fun canAdjustScores(): Boolean =
        this == OPERATOR || this == ADMIN

    fun canViewOperationsOverview(): Boolean =
        this == OPERATOR || this == ADMIN

    fun canUseImportExport(): Boolean =
        this == ADMIN

    fun canViewAdminLeaderboard(): Boolean =
        this == OPERATOR || this == ADMIN
}
