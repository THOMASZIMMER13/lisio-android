package org.grakovne.lissen.common

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Every text of the app must exist in French: a missing one shows up in English in the middle of
 * a French screen, and TalkBack then reads it with the French voice. Fails on the first key the
 * English file has and the French one lacks, so a new text cannot ship untranslated.
 */
class FrenchTranslationsTest {
  private fun keys(path: String): Set<String> {
    val file = File(path).takeIf { it.exists() } ?: File("app/$path")
    val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
    return listOf("string", "plurals", "string-array")
      .flatMap { tag ->
        val nodes = document.getElementsByTagName(tag)
        (0 until nodes.length).map { nodes.item(it) as Element }
      }.filter { it.getAttribute("translatable") != "false" }
      .map { it.getAttribute("name") }
      .toSet()
  }

  @Test
  fun everyEnglishTextHasAFrenchTranslation() {
    val english = keys("src/main/res/values/strings.xml")
    val french = keys("src/main/res/values-fr/strings.xml")

    val missing = english - french

    assertTrue(missing.isEmpty(), "Missing in values-fr/strings.xml: ${missing.sorted()}")
  }

  @Test
  fun theFrenchFileHasNoLeftoverKeys() {
    val english = keys("src/main/res/values/strings.xml")
    val french = keys("src/main/res/values-fr/strings.xml")

    val leftovers = french - english

    assertTrue(leftovers.isEmpty(), "Not in values/strings.xml any more: ${leftovers.sorted()}")
  }
}
