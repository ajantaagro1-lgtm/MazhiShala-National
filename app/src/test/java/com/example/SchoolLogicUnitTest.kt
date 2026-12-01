package com.example

import com.example.data.SecurityUtils
import com.example.model.GradeCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class SchoolLogicUnitTest {

    @Test
    fun `grades cover 1 to 12 and Marathi formatting works`() {
        assertEquals((1..12).toList(), GradeCatalog.grades)
        assertEquals("इयत्ता १२ वी (अ)", GradeCatalog.classDisplay(12, "अ"))
        assertEquals("१०", GradeCatalog.toMarathiNumber(10))
    }

    @Test
    fun `admin default password is 9784 and hashes deterministically`() {
        assertEquals("9784", SecurityUtils.DEFAULT_ADMIN_PASSWORD)
        val hash1 = SecurityUtils.sha256Hex("9784")
        val hash2 = SecurityUtils.sha256Hex("9784")
        val changed = SecurityUtils.sha256Hex("Shala@2026")
        assertEquals(64, hash1.length)
        assertEquals(hash1, hash2)
        assertNotEquals(hash1, changed)
    }
}
