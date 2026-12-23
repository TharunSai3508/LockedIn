package com.tharunsaiputta.lockedin.appfunctions

import com.tharunsaiputta.lockedin.game.escape.model.EscapeAction
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/** Checks the file that Android indexes: it holds every word a caller gets to read about the functions. */
class DescriptionsTest {
    private val schema: Element = checkNotNull(javaClass.getResourceAsStream("/assets/game_app_function_service.xml"))
        .use { DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(it).documentElement }

    @Test
    fun `every function, parameter and result is described`() {
        val functions = schema.all("appfunction")
        assertEquals(EscapeAction.entries.map { it.functionId }.toSet(), functions.map { it.text("id") }.toSet())
        for (function in functions) {
            val parts = listOf(function) + function.children("parameters") + function.children("response")
            parts.forEach { assertTrue(it.text("description").isNotBlank(), "${function.text("id")} ${it.tagName}") }
        }
    }

    @Test
    fun `every field of every result type is described`() {
        val fields = schema.all("properties")
        assertTrue(fields.size >= 30, "Found only ${fields.size} fields")
        for (field in fields) {
            val description = field.text("description").ifBlank {
                field.children("dataTypeMetadata").firstOrNull()?.text("description").orEmpty()
            }
            assertTrue(description.isNotBlank(), "Not described: ${field.text("name")}")
        }
    }

    @Test
    fun `no description mentions a function`() {
        // Names that are also everyday words, like "inspect", can't be told apart from plain text.
        val names = EscapeAction.entries.map { it.functionName }.filter { name -> name.any(Char::isUpperCase) }
        for (description in schema.all("description").map { it.textContent }) {
            assertTrue(names.none { it in description }, description)
        }
    }

    private fun Element.all(tag: String): List<Element> =
        getElementsByTagName(tag).let { nodes -> List(nodes.length) { nodes.item(it) as Element } }

    private fun Element.children(tag: String): List<Element> = all(tag).filter { it.parentNode === this }

    private fun Element.text(tag: String): String = children(tag).firstOrNull()?.textContent.orEmpty()
}
