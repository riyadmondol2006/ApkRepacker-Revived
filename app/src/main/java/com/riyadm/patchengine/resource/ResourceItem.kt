package com.riyadm.patchengine.resource

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.ext.DefaultHandler2
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.StringReader
import javax.xml.parsers.ParserConfigurationException
import javax.xml.parsers.SAXParserFactory

/** One `<public>` element of a res/values/public.xml: the [id] of a resource, 0 when it has no valid one. */
data class ResourceItem(val type: String?, val name: String?, val id: Int) {

    companion object {

        private val ID = Regex("0[xX]([0-9a-fA-F]{1,8})")

        /** The entries of [file] in their order, or null when it is missing or not XML. */
        @JvmStatic
        fun parseFrom(file: File?): List<ResourceItem>? = try {
            file?.inputStream()?.use(::parse)
        } catch (_: IOException) {
            null
        }

        /** The entries of a public.xml from anywhere, a patch included; null when it isn't XML. */
        internal fun parse(input: InputStream): List<ResourceItem>? {
            val collector = PublicCollector()
            return try {
                val parser = SAXParserFactory.newInstance().newSAXParser()
                parser.setProperty("http://xml.org/sax/properties/lexical-handler", collector)
                parser.parse(input, collector)
                collector.items
            } catch (_: SAXException) {
                null
            } catch (_: ParserConfigurationException) {
                null
            }
        }

        /** The id as public.xml has it: `0x` and always eight lower-case digits. */
        @JvmStatic
        fun id2String(id: Int): String = "0x" + Integer.toHexString(id).padStart(8, '0')

        private fun idFrom(text: String?): Int =
            text?.let(ID::matchEntire)?.groupValues?.get(1)?.toLong(radix = 16)?.toInt() ?: 0
    }

    /** Untrusted XML: a DOCTYPE, the way to external files and to entity bombs, makes the file invalid. */
    private class PublicCollector : DefaultHandler2() {

        val items = ArrayList<ResourceItem>()

        override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) {
            // Which of the two names is filled in depends on the parser.
            val element = if (qName.isNullOrEmpty()) localName else qName
            if (element != "public") return
            items += ResourceItem(
                type = attributes.getValue("type").orEmpty(),
                name = attributes.getValue("name").orEmpty(),
                id = idFrom(attributes.getValue("id")),
            )
        }

        override fun startDTD(name: String?, publicId: String?, systemId: String?) =
            throw SAXException("DOCTYPE is not allowed")

        override fun resolveEntity(name: String?, publicId: String?, baseURI: String?, systemId: String?) =
            InputSource(StringReader(""))
    }
}
