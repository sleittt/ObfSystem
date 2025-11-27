import java.io.File
import java.nio.file.Files
import java.util.regex.Pattern
import kotlin.collections.ArrayList
import kotlin.collections.HashMap
import kotlin.collections.HashSet

object JavaCodeProcessor {
    private val KEYWORDS = listOf(
        "abstract", "assert", "boolean", "break", "byte", "case", "catch",
        "char", "class", "const", "continue", "default", "do", "double",
        "else", "enum", "extends", "final", "finally", "float", "for",
        "goto", "if", "implements", "import", "instanceof", "int",
        "interface", "long", "native", "new", "package", "private",
        "protected", "public", "return", "short", "static", "strictfp",
        "super", "switch", "synchronized", "this", "throw", "throws",
        "transient", "try", "void", "volatile", "while"
    )

    @JvmStatic
    fun main(args: Array<String>) {
        print("Введите путь к директории: ")
        val dirPath = readLine() ?: return

        val dir = File(dirPath)
        if (!dir.isDirectory) {
            println("Неверный путь к директории.")
            return
        }

        val javaFiles = dir.listFiles { _, name -> name.endsWith(".java") }
        if (javaFiles.isNullOrEmpty()) {
            println("Файлы .java не найдены.")
            return
        }

        javaFiles.forEach { file ->
            try {
                processJavaFile(file)
            } catch (e: Exception) {
                println("Ошибка при обработке файла ${file.name}: ${e.message}")
            }
        }

        println("Обработка завершена.")
    }

    private fun processJavaFile(file: File) {
        val content = Files.readString(file.toPath())

        // Извлечение строк
        val extracted = extractStrings(content)
        val codeWithoutStrings = extracted.code
        val strings = extracted.strings

        // Удаление комментариев
        val codeWithoutComments = removeComments(codeWithoutStrings)

        // Сжатие кода
        val compressedCode = compressCode(codeWithoutComments)

        // Поиск имени класса
        val oldClassName = findClassName(compressedCode)

        // Поиск идентификаторов
        val identifiers = findIdentifiers(compressedCode)
        identifiers.removeAll(KEYWORDS)
        identifiers.remove("true")
        identifiers.remove("false")
        identifiers.remove("null")

        // Генерация карты замены идентификаторов
        val identifierMap = generateIdentifierMap(identifiers)

        // Замена идентификаторов
        var newCode = replaceIdentifiers(compressedCode, identifierMap)

        // Восстановление строк
        newCode = restoreStrings(newCode, strings)

        // Определение нового имени файла
        val newFile = if (oldClassName != null && identifierMap.containsKey(oldClassName)) {
            val newClassName = identifierMap[oldClassName]!!
            File(file.parentFile, "$newClassName.java")
        } else {
            file
        }

        // Запись нового файла
        Files.write(newFile.toPath(), newCode.toByteArray())

        // Удаление старого файла, если имя изменилось
        if (newFile != file) {
            file.delete()
        }

        println("Обработан файл: ${file.name}" +
                if (oldClassName != null) " -> ${newFile.name}" else "")
    }

    private fun extractStrings(code: String): StringPair {
        val strings = mutableListOf<String>()
        val pattern = Pattern.compile("(\"([^\"\\\\]|\\\\.)*\")|(\"\")|('([^'\\\\]|\\\\.)*')|('')")
        val matcher = pattern.matcher(code)
        val sb = StringBuffer()
        var index = 0

        while (matcher.find()) {
            strings.add(matcher.group())
            matcher.appendReplacement(sb, "STRING_PLACEHOLDER_${index++}")
        }
        matcher.appendTail(sb)

        return StringPair(sb.toString(), strings)
    }

    private fun removeComments(code: String): String {
        // Удаление многострочных комментариев
        var result = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL).matcher(code).replaceAll("")
        // Удаление однострочных комментариев
        result = Pattern.compile("//.*", Pattern.MULTILINE).matcher(result).replaceAll("")
        return result
    }

    private fun compressCode(code: String): String {
        return code.replace("\\s+".toRegex(), " ")
    }

    private fun findClassName(code: String): String? {
        val pattern = Pattern.compile("\\bclass\\s+([a-zA-Z_$][a-zA-Z0-9_$]*)")
        val matcher = pattern.matcher(code)
        return if (matcher.find()) matcher.group(1) else null
    }

    private fun findIdentifiers(code: String): MutableSet<String> {
        val identifiers = HashSet<String>()
        val pattern = Pattern.compile("\\b[a-zA-Z_$][a-zA-Z0-9_$]*\\b")
        val matcher = pattern.matcher(code)

        while (matcher.find()) {
            identifiers.add(matcher.group())
        }
        return identifiers
    }

    private fun generateIdentifierMap(identifiers: Set<String>): Map<String, String> {
        val idList = identifiers.sortedByDescending { it.length }
        val newNames = generateNewNames(idList.size)
        val map = HashMap<String, String>()

        idList.forEachIndexed { index, oldId ->
            map[oldId] = newNames[index]
        }
        return map
    }

    private fun generateNewNames(count: Int): List<String> {
        val names = mutableListOf<String>()

        // Генерация односимвольных имен
        for (c in 'a'..'z') {
            if (names.size >= count) break
            names.add(c.toString())
        }

        // Генерация двухсимвольных имен при необходимости
        if (names.size < count) {
            for (c1 in 'a'..'z') {
                for (c2 in 'a'..'z') {
                    if (names.size >= count) break
                    names.add("$c1$c2")
                }
                if (names.size >= count) break
            }
        }

        // Генерация трехсимвольных имен при необходимости
        if (names.size < count) {
            for (c1 in 'a'..'z') {
                for (c2 in 'a'..'z') {
                    for (c3 in 'a'..'z') {
                        if (names.size >= count) break
                        names.add("$c1$c2$c3")
                    }
                    if (names.size >= count) break
                }
                if (names.size >= count) break
            }
        }

        return names
    }

    private fun replaceIdentifiers(code: String, identifierMap: Map<String, String>): String {
        var result = code
        val sortedIdentifiers = identifierMap.keys.sortedByDescending { it.length }

        sortedIdentifiers.forEach { oldId ->
            val newId = identifierMap[oldId]!!
            result = result.replace("\\b${Pattern.quote(oldId)}\\b".toRegex(), newId)
        }
        return result
    }

    private fun restoreStrings(code: String, strings: List<String>): String {
        var result = code
        strings.forEachIndexed { index, string ->
            result = result.replace("STRING_PLACEHOLDER_$index", string)
        }
        return result
    }

    // Вспомогательный класс для хранения пары значений
    private data class StringPair(val code: String, val strings: List<String>)
}