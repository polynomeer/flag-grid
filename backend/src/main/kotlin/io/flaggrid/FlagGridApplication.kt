package io.flaggrid

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication

@SpringBootApplication
class FlagGridApplication

fun main(args: Array<String>) {
    runApplication<FlagGridApplication>(*args)
}
