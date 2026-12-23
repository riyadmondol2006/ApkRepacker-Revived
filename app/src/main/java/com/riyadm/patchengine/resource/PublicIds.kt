package com.riyadm.patchengine.resource

/** The resource ids of a project, and new ones that fit in. */
internal class PublicIds(items: List<ResourceItem>) {

    private val ids = HashMap<Pair<String?, String?>, Int>()

    /** The highest id of each type. */
    private val highest = HashMap<String?, UInt>()

    /** The highest number in use for a type: the third byte from the right of its ids. */
    private var highestType = 0

    init {
        items.forEach(::note)
    }

    private fun note(item: ResourceItem) {
        ids[item.type to item.name] = item.id
        if (item.id == 0) return
        highest[item.type] = maxOf(highest[item.type] ?: 0u, item.id.toUInt())
        highestType = maxOf(highestType, item.id shr TYPE_SHIFT and 0xff)
    }

    /** The id of a resource, 0 when it has no valid one; null when there is no such resource. */
    fun idOf(type: String?, name: String?): Int? = ids[type to name]

    /** Adds a resource with the next free id of its type, or the first id of a new type. */
    fun add(type: String?, name: String?): ResourceItem {
        val last = highest[type]?.toInt()
        val id = if (last != null) {
            check(last and 0xffff != 0xffff) { "No resource id left for type $type" }
            last + 1
        } else {
            check(highestType < 0xff) { "No resource id left for a new type" }
            APP_PACKAGE + (highestType + 1 shl TYPE_SHIFT)
        }
        return ResourceItem(type, name, id).also(::note)
    }

    private companion object {
        const val APP_PACKAGE = 0x7f000000
        const val TYPE_SHIFT = 16
    }
}
