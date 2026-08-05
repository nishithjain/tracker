package com.example.dailymobilitytracker

import com.example.dailymobilitytracker.domain.GreetingHelper
import com.example.dailymobilitytracker.domain.NameValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class NameValidatorTest {
    @Test
    fun acceptsValidNames() {
        listOf(
            "Deepak",
            "Deepak K V",
            "Mary Jane",
            "Anne-Marie",
            "O'Connor",
            "Dr. Deepak"
        ).forEach { name ->
            assertTrue(NameValidator.validate(name).isSuccess)
        }
    }

    @Test
    fun rejectsDigitsAndShortNames() {
        assertTrue(NameValidator.validate("A").isFailure)
        assertTrue(NameValidator.validate("Deepak2").isFailure)
        assertTrue(NameValidator.validate("<script>").isFailure)
    }

    @Test
    fun normalizesWhitespace() {
        assertEquals("Deepak K V", NameValidator.normalize("  Deepak   K  V  "))
    }

    @Test
    fun extractsFirstName() {
        assertEquals("Deepak", NameValidator.firstName("Deepak K V"))
    }
}

class GreetingHelperTest {
    @Test
    fun morningAfternoonEvening() {
        assertEquals(
            "Good morning, Deepak",
            GreetingHelper.greeting("Deepak", LocalDateTime.of(2026, 1, 1, 9, 0))
        )
        assertEquals(
            "Good afternoon, Deepak",
            GreetingHelper.greeting("Deepak", LocalDateTime.of(2026, 1, 1, 13, 0))
        )
        assertEquals(
            "Good evening, Deepak",
            GreetingHelper.greeting("Deepak", LocalDateTime.of(2026, 1, 1, 19, 0))
        )
    }
}
