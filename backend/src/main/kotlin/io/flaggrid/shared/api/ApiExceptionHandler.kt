package io.flaggrid.shared.api

import io.flaggrid.shared.domain.BadRequestException
import io.flaggrid.shared.domain.ConflictException
import io.flaggrid.shared.domain.ForbiddenException
import io.flaggrid.shared.domain.NotFoundException
import io.flaggrid.shared.domain.UnauthorizedException
import jakarta.validation.ConstraintViolationException
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

@RestControllerAdvice
class ApiExceptionHandler {

    @ExceptionHandler(NotFoundException::class)
    fun handleNotFound(ex: NotFoundException): ResponseEntity<ApiProblem> =
        ResponseEntity.status(HttpStatus.NOT_FOUND)
            .body(ApiProblem(title = ex.title, status = 404, detail = ex.message, code = ex.code))

    @ExceptionHandler(ConflictException::class)
    fun handleConflict(ex: ConflictException): ResponseEntity<ApiProblem> =
        ResponseEntity.status(HttpStatus.CONFLICT)
            .body(ApiProblem(title = ex.title, status = 409, detail = ex.message, code = ex.code))

    @ExceptionHandler(UnauthorizedException::class)
    fun handleUnauthorized(ex: UnauthorizedException): ResponseEntity<ApiProblem> =
        ResponseEntity.status(HttpStatus.UNAUTHORIZED)
            .body(ApiProblem(title = ex.title, status = 401, detail = ex.message, code = ex.code))

    @ExceptionHandler(ForbiddenException::class)
    fun handleForbidden(ex: ForbiddenException): ResponseEntity<ApiProblem> =
        ResponseEntity.status(HttpStatus.FORBIDDEN)
            .body(ApiProblem(title = ex.title, status = 403, detail = ex.message, code = ex.code))

    @ExceptionHandler(BadRequestException::class)
    fun handleBadRequest(ex: BadRequestException): ResponseEntity<ApiProblem> =
        ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(ApiProblem(title = ex.title, status = 400, detail = ex.message, code = ex.code))

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun handleValidation(ex: MethodArgumentNotValidException): ResponseEntity<ApiProblem> =
        ResponseEntity.badRequest()
            .body(
                ApiProblem(
                    title = "Validation failed",
                    status = 400,
                    detail = ex.bindingResult.fieldErrors.joinToString("; ") { "${it.field}: ${it.defaultMessage}" },
                    code = "COMMON-VALIDATION",
                )
            )

    @ExceptionHandler(ConstraintViolationException::class, IllegalArgumentException::class)
    fun handleConstraintViolation(ex: Exception): ResponseEntity<ApiProblem> =
        ResponseEntity.badRequest()
            .body(
                ApiProblem(
                    title = "Validation failed",
                    status = 400,
                    detail = ex.message ?: "Request validation failed",
                    code = "COMMON-VALIDATION",
                )
            )

    @ExceptionHandler(DataIntegrityViolationException::class)
    fun handleDataIntegrity(ex: DataIntegrityViolationException): ResponseEntity<ApiProblem> =
        ResponseEntity.status(HttpStatus.CONFLICT)
            .body(
                ApiProblem(
                    title = "Conflict",
                    status = 409,
                    detail = ex.mostSpecificCause?.message ?: "Request conflicts with existing data",
                    code = "COMMON-CONFLICT",
                )
            )
}
