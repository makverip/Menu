package pl.spizarnia.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FamilyCodeTest {

  @Test
  fun normalizesDashedLowercaseInput() {
    assertEquals("ABCDEFGHJKMN", FamilyCode.normalize("abcd-efgh-jkmn"))
    assertEquals("ABCDEFGHJKMN", FamilyCode.normalize(" ABCD EFGH JKMN "))
  }

  @Test
  fun rejectsLegacyAndMalformedCodes() {
    assertNull(FamilyCode.normalize("AB12CD")) // old locally generated 6-char code
    assertNull(FamilyCode.normalize("FAM-ABCDE"))
    assertNull(FamilyCode.normalize("ABCDEFGHJKM0")) // ambiguous 0
    assertNull(FamilyCode.normalize("ABCDEFGHJKMNP")) // too long
    assertNull(FamilyCode.normalize(""))
    assertFalse(FamilyCode.isValid("ABCDEFGHJKMI"))
    assertTrue(FamilyCode.isValid("23456789ABCD"))
  }

  @Test
  fun formatsIntoGroupsOfFour() {
    assertEquals("ABCD-EFGH-JKMN", FamilyCode.format("ABCDEFGHJKMN"))
    assertEquals("", FamilyCode.format(""))
    assertEquals(FamilyCode.MAX_INPUT_LENGTH, FamilyCode.format("ABCDEFGHJKMN").length)
  }

  @Test
  fun alphabetMatchesServer() {
    // Must stay in sync with CODE_ALPHABET / CODE_LENGTH in lib/family.js.
    assertEquals("23456789ABCDEFGHJKMNPQRSTUVWXYZ", FamilyCode.ALPHABET)
    assertEquals(12, FamilyCode.LENGTH)
  }
}
