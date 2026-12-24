package app.books.reader

/**
 * Stack of in-reader positions for footnote/endnote return navigation.
 * Push before leaving the reading spot; pop on system/in-app Back to restore
 * via spine reload + [BooksReader.goPage] / [BooksReader.jumpToFragment].
 */
data class ReaderReturnFrame(
    val spineIndex: Int,
    val pageIndex: Int,
    val fragment: String? = null,
)

class ReaderReturnStack {
    private val frames = ArrayDeque<ReaderReturnFrame>()

    val size: Int get() = frames.size

    fun isEmpty(): Boolean = frames.isEmpty()

    fun isNotEmpty(): Boolean = frames.isNotEmpty()

    fun clear() {
        frames.clear()
    }

    fun push(frame: ReaderReturnFrame) {
        frames.addLast(frame)
    }

    fun pop(): ReaderReturnFrame? =
        if (frames.isEmpty()) null else frames.removeLast()

    fun peek(): ReaderReturnFrame? = frames.lastOrNull()
}
