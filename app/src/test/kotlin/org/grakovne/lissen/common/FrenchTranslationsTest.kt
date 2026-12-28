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
  /** Every key of the strings*.xml files of [folder] (Lissen's strings.xml and Lisio's own ones). */
  private fun keys(folder: String): Set<String> {
    val directory = File(folder).takeIf { it.exists() } ?: File("app/$folder")
    val files = directory.listFiles { file -> file.name.startsWith("strings") && file.extension == "xml" }.orEmpty()
    assertTrue(files.isNotEmpty(), "No strings file in $directory")
    return files.flatMap { keysOf(it) }.toSet()
  }

  private fun keysOf(file: File): Set<String> {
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
    val english = keys("src/main/res/values")
    val french = keys("src/main/res/values-fr")

    val missing = english - french

    assertTrue(missing.isEmpty(), "Missing in values-fr/strings.xml: ${missing.sorted()}")
  }

  @Test
  fun theFrenchFileHasNoLeftoverKeys() {
    val english = keys("src/main/res/values")
    val french = keys("src/main/res/values-fr")

    val leftovers = french - english

    assertTrue(leftovers.isEmpty(), "Not in values/strings.xml any more: ${leftovers.sorted()}")
  }
}
