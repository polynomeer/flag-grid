package io.flaggrid.shared.domain

open class NotFoundException(
    val code: String,
    val title: String,
    message: String,
) : RuntimeException(message)

open class ConflictException(
    val code: String,
    val title: String,
    message: String,
) : RuntimeException(message)

open class UnauthorizedException(
    val code: String,
    val title: String,
    message: String,
) : RuntimeException(message)

open class ForbiddenException(
    val code: String,
    val title: String,
    message: String,
) : RuntimeException(message)

open class BadRequestException(
    val code: String,
    val title: String,
    message: String,
) : RuntimeException(message)
