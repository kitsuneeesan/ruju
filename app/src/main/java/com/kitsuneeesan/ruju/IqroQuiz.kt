package com.kitsuneeesan.ruju

import kotlin.random.Random

/**
 * How a question is asked. [READ]: see the Arabic, pick its rule, or what a waqaf sign means. The others use the item's clip: [LISTEN] hear
 * it, pick the writing; [LENGTH] the same between short and long vowels; [TRAP] between the same letters with other signs;
 * [RULE] name the tajwid rule heard; [PICK] see the Arabic, pick its recording.
 */
enum class Ask { READ, LISTEN, LENGTH, TRAP, RULE, PICK }

/** Put [answer] in order by tapping [bank]: the letters of [shown], or what is heard in [clips]. */
class Arrange(val answer: List<String>, val bank: List<String>, val shown: Item? = null, val clips: List<Item> = emptyList())

/** The Iqro questions that use sound, and the two "put in order" exercises. An item is only asked by ear if it has a clip. */
object IqroQuiz {
    /** The five questions that end a lesson of Iqro [book]; harder ones in the higher books. */
    fun kinds(book: Int): List<Ask> = when (book) {
        1 -> listOf(Ask.LISTEN, Ask.LISTEN, Ask.LISTEN, Ask.PICK, Ask.PICK)
        2, 3 -> listOf(Ask.LENGTH, Ask.LISTEN, Ask.LISTEN, Ask.PICK, Ask.PICK)
        4 -> listOf(Ask.TRAP, Ask.LISTEN, Ask.LISTEN, Ask.PICK, Ask.PICK)
        5 -> listOf(Ask.RULE, Ask.READ, Ask.TRAP, Ask.PICK, Ask.LISTEN)
        else -> listOf(Ask.RULE, Ask.READ, Ask.PICK, Ask.PICK, Ask.LISTEN)
    }

    /** The rules that can be told by ear, unlike the names of waqaf signs. */
    private val HEARD_RULES = setOf(Iqro.QAMARIYAH, Iqro.SYAMSIYAH, Iqro.MAD_WAJIB, Iqro.MAD_JAIZ, Iqro.MAD_ARIDH,
        Iqro.IZHAR, Iqro.IDGHAM_GHUNNAH, Iqro.IDGHAM, Iqro.IQLAB, Iqro.IKHFA)

    private const val VOWELS = "َُِ"
    private const val TANWIN = "ًٌٍ"
    private const val SHADDA = 'ّ'

    /** [ar]'s letters without any signs. */
    fun skeleton(ar: String) = ar.filter { it.isLetter() }

    /** The reading as heard: alif and hamzah with the same vowel sound the same. */
    fun sound(i: Item) = i.read.replace("ʾ", "")

    /** Whether [i] is read as at a stop, so its last sign isn't heard. */
    private fun stopped(i: Item): Boolean {
        val last = i.ar.takeLastWhile { !it.isLetter() }
        val end = i.read.lastOrNull() ?: return false
        return last.any { it in VOWELS } && end !in "aiu" || last.any { it in TANWIN } && end != 'n'
    }

    /** Whether [a] and [b] can be told apart by ear. */
    fun differs(a: Item, b: Item) = a.ar != b.ar && sound(a) != sound(b) && !(skeleton(a.ar) == skeleton(b.ar) && (stopped(a) || stopped(b)))

    /** Up to [n] wrong answers for [item] that sound different from it and from each other, most alike first. */
    fun others(item: Item, pool: List<Item>, rnd: Random, n: Int, ok: (Item) -> Boolean = { true }): List<Item> {
        val out = mutableListOf<Item>()
        // Written-out words can't be varied letter by letter, so there the words that sound nearest come first.
        val alike = if (item.parts != null) Hijaiyah.alike(item, pool, rnd, pool.size + 20)
            else pool.shuffled(rnd).sortedBy { distance(sound(item), sound(it)) }
        for (o in alike) {
            if (out.size == n) break
            if (ok(o) && differs(item, o) && out.all { differs(it, o) }) out += o
        }
        return out
    }

    /** How many characters to change, add or drop to turn [a] into [b]. */
    private fun distance(a: String, b: String): Int {
        var row = IntArray(b.length + 1) { it }
        for (i in a.indices) {
            val next = IntArray(b.length + 1).also { it[0] = i + 1 }
            for (j in b.indices) next[j + 1] = minOf(row[j + 1] + 1, next[j] + 1, row[j] + if (a[i] == b[j]) 0 else 1)
            row = next
        }
        return row[b.length]
    }

    private val LONGER = mapOf(Mark.A to Mark.AA, Mark.I to Mark.II, Mark.U to Mark.UU)
    private val SHORTER = LONGER.entries.associate { (s, l) -> l to s }

    /** Whether letter [l] can carry [m] here: alif only short vowels; ya and wau no sukun or long vowel of their own. */
    private fun fits(l: Letter, m: Mark) = when (l.ar) {
        "ا" -> m in LONGER
        "ي" -> m != Mark.II && m != Mark.SUKUN
        "و" -> m != Mark.UU && m != Mark.SUKUN
        else -> true
    }

    /** [item] with the mark of one letter changed to one of [to]. */
    private fun remarked(item: Item, to: (index: Int, Mark) -> List<Mark>): List<Item> = item.parts.orEmpty().let { p ->
        p.indices.flatMap { k ->
            val (l, m) = p[k]
            // The ya or wau of "ay"/"aw" stays: with a vowel it would be another word, not another sign.
            if (m == Mark.SUKUN && !fits(l, m)) emptyList()
            else to(k, m).filter { it != m && fits(l, it) }.map { x -> p.toMutableList().also { it[k] = l to x } }
        }.filter(Hijaiyah::clear).map { Hijaiyah.of(it, item.sep) }
    }

    /** [item] with one vowel made long or short, as far as the long vowels are in [pool] (already taught). */
    fun lengths(item: Item, pool: List<Item>): List<Item> {
        val taught = pool.flatMap { it.parts.orEmpty() }.map { it.second }.toSet()
        return remarked(item) { _, m -> listOfNotNull(LONGER[m]?.takeIf { it in taught }, SHORTER[m]) }.filter { differs(item, it) }
    }

    /** The same letters as [item] with another vowel, tanwin, sukun or tasydid somewhere; empty when there is no fair one. */
    fun traps(item: Item): List<Item> {
        val last = item.parts?.lastIndex ?: return respelled(item)
        return remarked(item) { k, m ->
            // Before a ya or wau with sukun only the vowel that makes it long is written: "ay" against "ii", "aw" against "uu".
            val next = item.parts.getOrNull(k + 1)?.takeIf { it.second == Mark.SUKUN }?.first?.ar
            val short = when (next) { "ي" -> listOf(Mark.I); "و" -> listOf(Mark.U); else -> LONGER.keys.toList() }
            when {
                m in SHORTER -> emptyList()
                k == last -> short + listOf(Mark.AN, Mark.IN, Mark.UN) + (if (k > 0) listOf(Mark.SUKUN) else emptyList())
                else -> short
            }
        }.filter { differs(item, it) }
    }

    /**
     * [traps] for the written-out words of Iqro 5–6: one short vowel swapped, or a tasydid dropped or added. Left alone are
     * the last sign of a word read at a stop (not heard), vowels before a letter that lengthens them or carries a hamzah, or before ta marbuthah (always fathah),
     * the tasydid after a silent lam, and the name of Allah.
     */
    private fun respelled(item: Item): List<Item> {
        if ("لله" in skeleton(item.ar)) return emptyList()
        val parts = Regex("[^\\p{M}]\\p{M}*").findAll(item.ar).map { it.value }.toList()
        val out = mutableListOf<String>()
        for (i in 1..parts.lastIndex) {
            val x = parts[i]
            val vowel = x.singleOrNull { it in VOWELS }
            if (vowel == null || x.drop(1).any { it != vowel && it != SHADDA } || x[0] in "اءأإؤئ") continue
            if (i == parts.lastIndex && item.read.last() !in "aiu") continue
            fun with(s: String) { out += (parts.take(i) + s + parts.drop(i + 1)).joinToString("") }
            if ((parts.getOrNull(i + 1)?.first() ?: ' ') !in "اويىؤئأإة") VOWELS.filter { it != vowel }.forEach { with(x.replace(vowel, it)) }
            val before = parts[i - 1]
            if (before.any { it in VOWELS } && SHADDA !in before) with(if (SHADDA in x) x.replace("$SHADDA", "") else "${x[0]}$SHADDA${x.drop(1)}")
        }
        return out.distinct().map { Item(it, "") }
    }

    /**
     * [item] of [lesson] asked as [ask], or null when that can't be done fairly. How something is read is only ever heard,
     * never written in Latin letters, so [Ask.READ] is for rules and for the waqaf signs, which have no clip.
     */
    fun ask(ask: Ask, item: Item, lesson: Lesson, pool: List<Item>, rnd: Random, hasClip: (Item) -> Boolean): Question? {
        if (ask == Ask.READ) return if (lesson.rules.isNotEmpty() || !hasClip(item)) Hijaiyah.read(item, lesson, rnd, pool) else null
        if (!hasClip(item)) return null
        fun question(options: List<String>, answer: String, latin: List<Item> = emptyList(), clips: List<Item> = emptyList()) =
            Question(item.ar, (options + answer).shuffled(rnd), answer, (latin.filter { it.read.isNotEmpty() } + item).associate { it.ar to it.read },
                ask = ask, item = item, clips = clips.associateBy { it.ar })
        fun writing(wrong: List<Item>, atLeast: Int) = wrong.distinctBy { it.ar }.take(3).takeIf { it.size >= atLeast }?.let { w -> question(w.map { it.ar }, item.ar, w) }
        return when (ask) {
            Ask.LISTEN -> writing(others(item, pool, rnd, 3), 1)
            Ask.LENGTH -> writing(lengths(item, pool).shuffled(rnd), 1)
            Ask.TRAP -> writing(traps(item).shuffled(rnd), 2)
            Ask.RULE -> if (lesson.rules.size < 2 || !HEARD_RULES.containsAll(lesson.rules)) null
                else question(lesson.rules.filter { it != item.note }.shuffled(rnd).take(3), item.note)
            Ask.PICK -> others(item, pool, rnd, 2, hasClip).takeIf { it.size == 2 }?.let { w -> question(w.map { it.ar }, item.ar, w, w + item) }
            Ask.READ -> null
        }
    }

    /**
     * One question per kind in [kinds], each over another item of [lessons], in random order. A kind no item can be asked as
     * becomes [Ask.LISTEN] (a rule that can't be heard is asked in writing first), and that [Ask.READ].
     */
    fun questions(lessons: List<Lesson>, kinds: List<Ask>, rnd: Random, pool: List<Item>, hasClip: (Item) -> Boolean): List<Question> {
        val left = lessons.flatMap { l -> l.items.map { it to l } }.distinctBy { it.first.ar }.shuffled(rnd).toMutableList()
        return kinds.mapNotNull { kind ->
            listOfNotNull(kind, Ask.READ.takeIf { kind == Ask.RULE }, Ask.LISTEN, Ask.READ).firstNotNullOfOrNull { k ->
                left.firstNotNullOfOrNull { (i, l) -> ask(k, i, l, pool, rnd, hasClip) }
            }?.also { q -> left.removeAll { it.first === q.item } }
        }.shuffled(rnd)
    }

    /** The quiz that ends [lesson] of Iqro [book]; from Iqro 4 on, one of its questions by ear goes back to the [earlier] lessons. */
    fun quiz(book: Int, lesson: Lesson, earlier: List<Lesson>, rnd: Random, pool: List<Item>, hasClip: (Item) -> Boolean): List<Question> {
        val kinds = kinds(book)
        if (book < 4 || earlier.isEmpty()) return questions(listOf(lesson), kinds, rnd, pool, hasClip)
        val back = kinds.filter { it != Ask.READ }.random(rnd)
        val own = questions(listOf(lesson), kinds - back, rnd, pool, hasClip)
        val asked = own.map { it.item?.ar }
        return (own + questions(earlier.map { l -> Lesson(l.items.filter { it.ar !in asked }, l.rules) }, listOf(back), rnd, pool, hasClip)).shuffled(rnd)
    }

    /** Take a connected word apart: its letters in order, among one or two look-alikes. */
    fun split(item: Item, rnd: Random): Arrange? {
        val parts = item.parts?.takeIf { it.size >= 2 } ?: return null
        val pieces = parts.map { (l, m) -> l.ar + m.sign }
        val wrong = parts.shuffled(rnd).flatMap { (l, m) -> Hijaiyah.alikeLetters(l).filter { fits(it, m) }.shuffled(rnd).map { it.ar + m.sign } }
            .ifEmpty { Hijaiyah.LETTERS.filter { it.c.length == 1 }.shuffled(rnd).map { it.ar + parts[0].second.sign } }
        return Arrange(pieces, (pieces + wrong.distinct().filter { it !in pieces }.take(2)).shuffled(rnd), shown = item)
    }

    /** Hear [n] of [items] in a row and put them in order; one more in the bank isn't heard. */
    fun sequence(items: List<Item>, n: Int, rnd: Random, hasClip: (Item) -> Boolean): Arrange? {
        val picked = mutableListOf<Item>()
        for (i in items.shuffled(rnd)) if (picked.size <= n && hasClip(i) && picked.all { differs(it, i) }) picked += i
        if (picked.size <= n) return null
        return Arrange(picked.take(n).map { it.ar }, picked.map { it.ar }.shuffled(rnd), clips = picked.take(n))
    }

    /** Hear a verse ([item], three words or more) and put its words in order. */
    fun verse(item: Item, rnd: Random, hasClip: (Item) -> Boolean): Arrange? {
        val words = item.ar.split(" ")
        return if (words.size >= 3 && hasClip(item)) Arrange(words, words.shuffled(rnd), clips = listOf(item)) else null
    }

    /** The two "put in order" exercises in the practice of a lesson of Iqro [book]: letters in 2, words by ear from 4 on. */
    fun arrange(book: Int, lesson: Lesson, rnd: Random, hasClip: (Item) -> Boolean): List<Arrange> {
        val items = lesson.items.shuffled(rnd)
        return when (book) {
            2 -> items.mapNotNull { split(it, rnd) }.take(2)
            1, 3 -> emptyList()
            else -> items.mapNotNull { if (book == 6 && lesson.rules.isEmpty()) verse(it, rnd, hasClip) else null }.take(2)
                .ifEmpty { List(2) { sequence(items, if (book == 4) 2 else 3, rnd, hasClip) }.filterNotNull() }
        }
    }
}
