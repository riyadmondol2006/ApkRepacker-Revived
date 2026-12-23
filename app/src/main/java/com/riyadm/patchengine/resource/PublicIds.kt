package com.riyadm.patchengine.resource

/** The resource ids of a project, and new ones that fit in. New ids belong to the app's own package. */
internal class PublicIds(items: List<ResourceItem>) {

    private val ids = HashMap<Pair<String?, String?>, Int>()

    /** The first byte of the app's ids; a merged split or a library may have added ids of other packages. */
    private val appPackage: Int = appPackageOf(items)

    /** The highest id of each type in the app's package. */
    private val highest = HashMap<String?, Int>()

    /** The highest number in use for a type: the third byte from the right of its ids. */
    private var highestType = 0

    init {
        items.forEach(::note)
    }

    private fun note(item: ResourceItem) {
        ids[item.type to item.name] = item.id
        if (item.id == 0 || packageOf(item.id) != appPackage) return
        // The ids of one package have the same first byte, so their order doesn't depend on the sign.
        highest[item.type] = maxOf(highest[item.type] ?: item.id, item.id)
        highestType = maxOf(highestType, item.id shr TYPE_SHIFT and 0xff)
    }

    /** The id of a resource, 0 when it has no valid one; null when there is no such resource. */
    fun idOf(type: String?, name: String?): Int? = ids[type to name]

    /** Adds a resource with the next free id of its type, or the first id of a new type. */
    fun add(type: String?, name: String?): ResourceItem {
        val last = highest[type]
        val id = if (last != null) {
            check(last and 0xffff != 0xffff) { "No resource id left for type $type" }
            last + 1
        } else {
            check(highestType < 0xff) { "No resource id left for a new type" }
            (appPackage shl PACKAGE_SHIFT) + (highestType + 1 shl TYPE_SHIFT)
        }
        return ResourceItem(type, name, id).also(::note)
    }

    private companion object {
        const val USUAL_PACKAGE = 0x7f
        const val PACKAGE_SHIFT = 24
        const val TYPE_SHIFT = 16

        fun packageOf(id: Int): Int = id ushr PACKAGE_SHIFT

        /** `0x7f` for any normal app. Without such ids, the package most of the ids have. */
        fun appPackageOf(items: List<ResourceItem>): Int {
            val counts = items.filter { it.id != 0 }.groupingBy { packageOf(it.id) }.eachCount()
            return if (USUAL_PACKAGE in counts) USUAL_PACKAGE else counts.maxByOrNull { it.value }?.key ?: USUAL_PACKAGE
        }
    }
}
