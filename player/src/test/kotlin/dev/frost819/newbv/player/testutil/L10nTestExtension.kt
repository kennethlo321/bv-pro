package dev.frost819.newbv.player.testutil

import dev.frost819.newbv.core.l10n.L10n
import org.junit.jupiter.api.extension.BeforeAllCallback
import org.junit.jupiter.api.extension.ExtensionContext
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * JVM 單元測試冇 Android 資源：直接讀 app / player 嘅字串 XML，令 `str(R.string.xxx)` 返回繁體文字。
 *
 * 經 META-INF/services 自動註冊（junit-platform.properties 開咗 autodetection）。
 */
class L10nTestExtension : BeforeAllCallback {
    override fun beforeAll(context: ExtensionContext) {
        if (L10n.testLookup != null) return
        val texts = loadTexts()
        val ids = HashMap<Int, String>()
        for (rClass in listOf("dev.frost819.newbv.R\$string", "dev.frost819.newbv.player.R\$string")) {
            val cls = runCatching { Class.forName(rClass) }.getOrNull() ?: continue
            for (field in cls.fields) ids[field.getInt(null)] = field.name
        }
        L10n.testLookup = { id ->
            val name = ids[id] ?: error("unknown string id $id")
            texts[name] ?: error("no text for $name")
        }
    }

    private fun loadTexts(): Map<String, String> {
        var root = File(System.getProperty("user.dir")).absoluteFile
        while (!File(root, "settings.gradle.kts").exists()) root = root.parentFile ?: error("project root not found")
        val out = HashMap<String, String>()
        // 先讀簡體（values），再用繁體（values-zh-rTW）覆蓋
        for (dir in listOf("values", "values-zh-rTW")) {
            for (module in listOf("app", "player")) {
                val files = File(root, "$module/src/main/res/$dir").listFiles { f -> f.name.startsWith("strings") } ?: continue
                for (file in files) {
                    val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
                    val nodes = doc.getElementsByTagName("string")
                    for (i in 0 until nodes.length) {
                        val node = nodes.item(i)
                        val name = node.attributes.getNamedItem("name").nodeValue
                        out[name] = unescape(node.textContent)
                    }
                }
            }
        }
        return out
    }

    private fun unescape(s: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                sb.append(
                    when (val e = s[i + 1]) {
                        'n' -> '\n'
                        't' -> '\t'
                        else -> e
                    },
                )
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }
}
