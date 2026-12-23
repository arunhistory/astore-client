package com.arunhistory.store

import java.time.LocalDate
import java.time.Period

enum class AgeConfirmation { NONE, WARNING, ADULT, BLOCKED, PROFILE }

object AgeConfirmationPolicy {
    fun decision(
        rating: String,
        birth: String?,
        today: LocalDate,
    ): AgeConfirmation {
        val date = birth?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (date == null || date.isAfter(today)) return AgeConfirmation.PROFILE
        val age = Period.between(date, today).years
        return when (rating) {
            "all" -> AgeConfirmation.NONE
            "12" -> if (age < 12) AgeConfirmation.WARNING else AgeConfirmation.NONE
            "15" -> if (age < 15) AgeConfirmation.WARNING else AgeConfirmation.NONE
            "18" -> if (age < 18) AgeConfirmation.BLOCKED else AgeConfirmation.ADULT
            else -> AgeConfirmation.BLOCKED
        }
    }
}
