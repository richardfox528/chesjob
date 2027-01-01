package com.rich.chester_app

import com.rich.chester_app.data.canonicalEmploymentType
import com.rich.chester_app.data.canonicalEmploymentTypes
import org.junit.Assert.assertEquals
import org.junit.Test

class EmploymentTypeTest {
    @Test
    fun canonicalizesCommonEmploymentTypeAliases() {
        assertEquals("full_time", canonicalEmploymentType("Full time"))
        assertEquals("full_time", canonicalEmploymentType("full_time"))
        assertEquals("full_time", canonicalEmploymentType("Full-Time"))
        assertEquals("contract", canonicalEmploymentType("Contractor"))
        assertEquals("contract", canonicalEmploymentType("contract"))
        assertEquals("part_time", canonicalEmploymentType("Part-time"))
        assertEquals("", canonicalEmploymentType("   "))
    }

    @Test
    fun deduplicatesCanonicalEmploymentTypeOptions() {
        assertEquals(
            listOf("contract", "full_time", "internship"),
            canonicalEmploymentTypes(
                listOf("Contractor", "contract", "full_time", "Full time", "Intern"),
            ),
        )
    }
}
