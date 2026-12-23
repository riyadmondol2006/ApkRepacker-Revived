package com.riyadm.patchengine.resource

import com.riyadm.apkrepacker.R
import com.riyadm.patchengine.RuleProblem
import com.riyadm.patchengine.copyEntry
import com.riyadm.patchengine.interfaces.IPatchContext
import com.riyadm.patchengine.project.ProjectFiles
import com.riyadm.patchengine.project.SmaliFolders
import com.riyadm.patchengine.project.ZipUnpacker
import com.riyadm.patchengine.utils.replaceContent
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/**
 * Merges [bundle], a zip laid out like a project, into the project: its resources get ids that are
 * free there, its values files are joined with the project's, its smali code is changed to the new
 * ids, and all other files are copied. A resource that both have stays as it is in the project:
 * aapt2 refuses to build an app that defines one twice.
 */
internal class BundleMerge(
    private val project: ProjectFiles,
    private val context: IPatchContext,
    private val bundle: ZipFile,
) {
    /** The bundle's resource ids and what they are in the project. */
    private val newIds = HashMap<Int, Int>()

    /** What the values files of a folder define so far, by the folder's path. */
    private val defined = HashMap<String, MutableSet<String>>()

    fun merge() {
        // Everything that can stop the merge comes before the first change to the project.
        val bundleTable = bundle.entries().asSequence().firstOrNull { it.name.replace('\\', '/').trimStart('/') == PUBLIC_XML }
        val projectTable = project.resolve(PUBLIC_XML)?.takeIf { it.isFile }
        if (bundleTable == null || projectTable == null) throw RuleProblem(R.string.patch_error_publicxml_notfound)
        val bundleItems = bundle.getInputStream(bundleTable).use(ResourceItem::parse) ?: throw invalidTable("the bundle's")
        val projectItems = ResourceItem.parseFrom(projectTable) ?: throw invalidTable("the project's")

        val added = assignIds(bundleItems, PublicIds(projectItems))
        if (added.isNotEmpty()) addToTable(projectTable, added)
        ZipUnpacker(project, context).unpack(bundle, ::place)
    }

    private fun invalidTable(whose: String) = RuleProblem.other("$whose $PUBLIC_XML is not valid XML")

    /** Fills [newIds]; the resources the project doesn't have yet, with their new ids. */
    private fun assignIds(items: List<ResourceItem>, ids: PublicIds): List<ResourceItem> {
        val added = ArrayList<ResourceItem>()
        for (item in items) {
            if (item.type.isNullOrEmpty() || item.name.isNullOrEmpty()) continue
            // A resource the project has too keeps its id: aapt2 refuses a second entry.
            val id = ids.idOf(item.type, item.name) ?: ids.add(item.type, item.name).also { added += it }.id
            if (item.id != 0 && id != 0) newIds[item.id] = id
        }
        return added
    }

    private fun addToTable(table: File, items: List<ResourceItem>) {
        val lines = items.joinToString("\n") {
            "    <public type=\"${escape(it.type)}\" name=\"${escape(it.name)}\" id=\"${ResourceItem.id2String(it.id)}\" />"
        }
        try {
            table.replaceContent(ValuesXml(table.readBytes().decodeToString()).plusLines(lines).encodeToByteArray())
        } catch (_: IOException) {
            // Without the entries the rest of the bundle would only break the project.
            throw RuleProblem(R.string.patch_error_write_to, PUBLIC_XML)
        }
    }

    private fun escape(text: String?): String = text.orEmpty()
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    /** Writes one file of the bundle to its place in the project. */
    private fun place(entry: ZipEntry, file: File) {
        val path = project.pathOf(file)
        when {
            path == PUBLIC_XML -> Unit
            VALUES.matches(path) -> join(entry, file, path)
            SmaliFolders.contain(path) && path.endsWith(".smali") -> writeSmali(entry, file)
            else -> bundle.copyEntry(entry, file)
        }
    }

    private fun join(entry: ZipEntry, file: File, path: String) {
        val bytes = read(entry)
        val added = valuesOrNull(bytes)
        if (added == null) {
            // Not a file that can be joined. A new one is still copied, so that the build can say what's wrong with it.
            if (file.isFile) throw IOException("$path: no <resources> element")
            file.writeBytes(bytes)
            return
        }
        val known = defined.getOrPut(path.substringBeforeLast('/')) { definedIn(file.parentFile!!) }
        val double = added.keys.filterTo(HashSet()) { it in known }
        if (file.isFile) {
            val existing = valuesOrNull(file.readBytes()) ?: throw IOException("$path: no <resources> element")
            file.replaceContent(existing.plus(added, without = double).encodeToByteArray())
        } else {
            file.writeBytes(if (double.isEmpty()) bytes else added.minus(double).encodeToByteArray())
        }
        known += added.keys
        if (double.isNotEmpty()) context.info("$path: kept the project's ${double.sorted().joinToString()}", false)
    }

    private fun definedIn(folder: File): MutableSet<String> =
        folder.listFiles { file -> file.isFile && file.name.endsWith(".xml") && file.name != "public.xml" }.orEmpty()
            .flatMapTo(HashSet()) { valuesOrNull(it.readBytes())?.keys.orEmpty() }

    private fun valuesOrNull(bytes: ByteArray): ValuesXml? = try {
        ValuesXml(bytes.decodeToString())
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun writeSmali(entry: ZipEntry, file: File) {
        val bytes = read(entry)
        val code = bytes.decodeToString()
        val changed = SmaliIds.replace(code, newIds)
        // Without an id the file is copied byte for byte.
        file.writeBytes(if (changed == code) bytes else changed.encodeToByteArray())
    }

    private fun read(entry: ZipEntry): ByteArray = bundle.getInputStream(entry).use { it.readBytes() }

    private companion object {
        const val PUBLIC_XML = "res/values/public.xml"
        val VALUES = Regex("res/values(?:-[^/]+)?/[^/]+\\.xml")
    }
}
