package com.riyadm.patchengine

import com.riyadm.patchengine.interfaces.IPatchContext
import com.riyadm.patchengine.parser.PatchReader
import java.io.InputStream

/** Reads patch.txt; docs/PATCH_FORMAT.md describes the format. */
object PatchParser {

    /**
     * Parses [input], which the caller closes. Mistakes go to [logger] with their line number and
     * never stop the parsing. The project isn't touched.
     */
    @JvmStatic
    fun parse(input: InputStream, logger: IPatchContext): Patch = PatchReader(input, logger).read()
}
