package app.wordpocket.core.text

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test

/** Guard against moving application labels back into Kotlin. Runs without Android or a device. */
class StringResourcesTest {
    private val main = listOf(File("src/main"), File("app/src/main"))
        .first { File(it, "res/values/strings.xml").isFile }

    @Test fun applicationLabelsAreResourcesNotKotlinLiterals() {
        val literal = Regex("\"(?:[^\"\\\\]|\\\\.)*\"")
        val violations = File(main, "java").walkTopDown().filter { it.extension == "kt" }.flatMap { file ->
            literal.findAll(file.readText()).filter { it.value.any { c -> c in 'А'..'я' || c == 'Ё' || c == 'ё' } }
                .map { "${file.relativeTo(main)}: ${it.value}" }
        }.toList()
        assertTrue(violations.joinToString("\n"), violations.isEmpty())
        val hardcodedUi = Regex("(?:Text|contentDescription\\s*=|onClickLabel\\s*=)\\s*\\(?\\s*\"")
        val uiViolations = File(main, "java").walkTopDown().filter { it.extension == "kt" }
            .filter { hardcodedUi.containsMatchIn(it.readText()) }.map { it.relativeTo(main).path }.toList()
        assertTrue(uiViolations.joinToString("\n"), uiViolations.isEmpty())
    }

    @Test fun resourceNamesAreUniqueAndAllReferencesExist() {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File(main, "res/values/strings.xml"))
        val strings = document.getElementsByTagName("string")
        val names = (0 until strings.length).map { strings.item(it).attributes.getNamedItem("name").nodeValue }
        assertEquals(names.size, names.toSet().size)
        val references = File(main, "java").walkTopDown().filter { it.extension == "kt" }.flatMap { file ->
            Regex("R\\.string\\.(\\w+)").findAll(file.readText()).map { it.groupValues[1] }
        }.toSet()
        assertTrue("Missing resources: ${references - names.toSet()}", names.containsAll(references))
    }
}
