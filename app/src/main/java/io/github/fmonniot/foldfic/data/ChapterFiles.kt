package io.github.fmonniot.foldfic.data

import java.io.File

/** Chapter text lives in files, because a long chapter can exceed what a database row can return. */
class ChapterFiles(private val root: File) {
    private fun dir(storyId: Long) = File(root, storyId.toString())
    private fun file(storyId: Long, number: Int) = File(dir(storyId), "$number.html")

    fun has(storyId: Long, number: Int) = file(storyId, number).exists()

    fun read(storyId: Long, number: Int): String? =
        file(storyId, number).takeIf { it.exists() }?.readText()

    /** Written aside and then renamed, so an interrupted save never leaves half a chapter. */
    fun write(storyId: Long, number: Int, html: String) {
        dir(storyId).mkdirs()
        val temp = File(dir(storyId), "$number.tmp")
        temp.writeText(html)
        check(temp.renameTo(file(storyId, number))) { "Could not store chapter $number" }
    }

    fun delete(storyId: Long) {
        dir(storyId).deleteRecursively()
    }
}
