package com.riyadm.apkrepacker.autotranslator.translator

import com.google.gson.JsonParser
import com.riyadm.apkrepacker.utils.common.DLog
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Machine translation of string resources through Google Translate's public `translate_a/single`
 * endpoint (client=gtx, JSON answer with dj=1), into the language [target] (a Google language code).
 * Blocking network calls: use off the main thread.
 */
open class Translator(private val target: String?) {

    /**
     * Translates every item in one request: the texts are sent one per line and the answer is
     * split at the line breaks again. Items keep a null translation when the request fails.
     */
    fun translate(items: List<TranslateItem>) {
        if (items.isEmpty()) return
        val joined = items.joinToString("\n") { it.originValue.orEmpty() }
        val result = request(joined) ?: return
        if (items.size == 1) {
            items[0].translatedValue = fixFormatSpecifiers(result)
            return
        }
        val lines = result.split('\n')
        items.forEachIndexed { index, item ->
            lines.getOrNull(index)?.takeIf { it.isNotEmpty() }?.let { item.translatedValue = fixFormatSpecifiers(it) }
        }
    }

    /** The translation of [value], or null when the request fails. */
    fun translate(value: String?): String? = request(value.orEmpty())?.let(::fixFormatSpecifiers)

    protected open fun encodeToUrl(str: String?): String? = URLEncoder.encode(str.orEmpty(), "UTF-8")

    /** The translated text: the "trans" parts of all "sentences" of the answer, in order. */
    private fun request(text: String): String? {
        val url = ENDPOINT + "&tl=" + encodeToUrl(target) + "&q=" + encodeToUrl(text)
        DLog.d("url=%s", url)
        val body = try {
            get(url)
        } catch (e: IOException) {
            DLog.e("Translator", e)
            return null
        }
        return try {
            val sentences = JsonParser.parseString(body).asJsonObject.getAsJsonArray("sentences") ?: return null
            sentences.joinToString("") { sentence ->
                sentence.asJsonObject.get("trans")?.takeUnless { it.isJsonNull }?.asString.orEmpty()
            }.ifEmpty { null }
        } catch (e: RuntimeException) {
            DLog.e("Translator", e)
            null
        }
    }

    private fun get(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.setRequestProperty("Referer", REFERER)
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw IOException("Google Translate answered ${connection.responseCode}")
            }
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Machine translation mangles Android format specifiers ("% 1 $ s", "%С" in Cyrillic, ...):
     * this puts them back together.
     */
    private fun fixFormatSpecifiers(text: String): String {
        if (!text.contains('%') && !text.contains('$')) return text
        return text.replace("%\\s{0,2}(\\d)\\s{0,2}\\$\\s{0,2}([dDsSдДсС])".toRegex(), "%$1\\$$2")
            .replace("%\\s{0,2}(\\d|\\w)".toRegex(), "%$1")
            .replace("%\\s{0,2}([dDдД])".toRegex(), "%d")
            .replace("%\\s{0,2}([sSсС])".toRegex(), "%s")
            .replace("%\\s{0,2}([dDдД])".toRegex(), "\\\$d")
            .replace("%\\s{0,2}([sSсС])".toRegex(), "\\\$s")
            .replace("([a-zA-Za-яА-Я:/.,])%(\\d|\\w)".toRegex(), "$1 %$2")
    }

    private companion object {
        const val ENDPOINT = "https://translate.google.com/translate_a/single?client=gtx&dt=t&dj=1&ie=UTF-8&sl=auto"
        const val REFERER = "https://translate.google.com/"
        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; WOW64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/80.0.3987.149 Safari/537.36"
        const val TIMEOUT_MS = 15_000
    }
}
