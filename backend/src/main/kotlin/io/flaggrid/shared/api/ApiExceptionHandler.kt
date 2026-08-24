package io.flaggrid.shared.api

import io.flaggrid.shared.domain.NotFoundException
import io.flaggrid.shared.domain.ConflictException
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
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
}
