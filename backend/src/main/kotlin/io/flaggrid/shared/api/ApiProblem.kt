package io.flaggrid.shared.api

data class ApiProblem(
    val title: String,
    val status: Int,
    val detail: String? = null,
    val code: String,
    val traceId: String = "local",
)
