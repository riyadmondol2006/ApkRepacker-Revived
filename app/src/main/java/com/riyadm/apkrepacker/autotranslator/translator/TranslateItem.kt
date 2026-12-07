package com.riyadm.apkrepacker.autotranslator.translator

/** One string resource being translated: its [name], its text and, once known, the translation. */
class TranslateItem @JvmOverloads constructor(
    @JvmField var name: String?,
    @JvmField var originValue: String?,
    @JvmField var translatedValue: String? = null,
)
