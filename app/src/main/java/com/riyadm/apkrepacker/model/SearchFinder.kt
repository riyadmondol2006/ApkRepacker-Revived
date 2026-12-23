package com.riyadm.apkrepacker.model

import com.riyadm.apkrepacker.search.FileListing
import java.io.File
import java.util.Locale

/** Finds files under [currentPath] whose name contains the query, limited to the given extensions. */
class SearchFinder {

    var currentPath: File? = null
    var fileList: List<File> = emptyList()
        private set
    var extensions: Collection<String> = emptyList()

    fun query(query: String) {
        val needle = query.lowercase(Locale.getDefault())
        fileList = FileListing.listFiles(currentPath!!, extensions, true)
            .filter { it.name.lowercase(Locale.getDefault()).contains(needle) }
            .sorted()
    }
}
