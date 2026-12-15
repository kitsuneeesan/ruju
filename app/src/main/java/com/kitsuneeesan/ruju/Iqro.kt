package com.kitsuneeesan.ruju

import com.kitsuneeesan.ruju.Mark.A
import com.kitsuneeesan.ruju.Mark.AA
import com.kitsuneeesan.ruju.Mark.AN
import com.kitsuneeesan.ruju.Mark.I
import com.kitsuneeesan.ruju.Mark.II
import com.kitsuneeesan.ruju.Mark.IN
import com.kitsuneeesan.ruju.Mark.SUKUN
import com.kitsuneeesan.ruju.Mark.U
import com.kitsuneeesan.ruju.Mark.UN
import com.kitsuneeesan.ruju.Mark.UU
import kotlin.random.Random

/**
 * The six Iqro books (each lesson is quizzed at its end), following the order of the 42 "Bahan Ajar" of the classical
 * Iqro (KH. As'ad Humam) with every unit split into small lessons:
 * 1 single letters with fathah, 2 connected letters + mad asli, 3 kasrah & dhammah + long vowels + the suffixes ـهٖ ـهٗ,
 * 4 tanwin, ay/aw, mim & nun sukun, qalqalah, 5 tasydid, alif lam, Allah, waqaf, mad far'i,
 * 6 nun sukun rules, waqaf signs, fawatihussuwar, verses.
 * Books 1–4 are generated from [Hijaiyah.LETTERS] with fixed seeds, so the lessons are the same every time (a quiz
 * taken again gets other syllables of the same kind, see [fresh]); books 5–6 need real Quran words, so they are written out.
 */
object Iqro {
    const val QAMARIYAH = "Alif lam qamariyah"
    const val SYAMSIYAH = "Alif lam syamsiyah"
    const val MAD_WAJIB = "Mad wajib muttasil"
    const val MAD_JAIZ = "Mad jaiz munfasil"
    const val MAD_ARIDH = "Mad 'aridh lissukun"
    const val IZHAR = "Izhar"
    const val IDGHAM_GHUNNAH = "Idgham bighunnah"
    const val IDGHAM = "Idgham bilaghunnah"
    const val IQLAB = "Iqlab"
    const val IKHFA = "Ikhfa"

    val BOOKS: List<Book> by lazy { listOf(book1(), book2(), book3(), book4(), book5(), book6()) }

    /**
     * Indonesian for the English in the lessons (letter places, positions, stopping rules, waqaf signs); Arabic terms and
     * surah names stay as they are. Longest first, so a phrase is never cut by a shorter one inside it.
     */
    private val INDONESIAN = listOf(
        "At a stop fathatain reads a long a; hold the tasydid" to "Saat berhenti, fathatain dibaca a panjang; tahan tasydidnya",
        "At a stop fathatain reads a long a" to "Saat berhenti, fathatain dibaca a panjang",
        "At a stop: hold the tasydid, then echo (qalqalah)" to "Saat berhenti: tahan tasydidnya, lalu pantulkan (qalqalah)",
        "At a stop: press the tasydid and hold it 2 counts" to "Saat berhenti: tekan tasydidnya dan tahan 2 ketukan",
        "At a stop ta marbuthah reads h" to "Saat berhenti, ta marbuthah dibaca h",
        "At a stop the last vowel is dropped" to "Saat berhenti, harakat terakhir dibaca mati",
        "At a stop the tanwin is dropped" to "Saat berhenti, tanwin dibaca mati",
        "Tasydid: the letter is read twice" to "Tasydid: hurufnya dibaca dua kali",
        "Stop at one of the two" to "Berhenti di salah satunya",
        "May stop or go on" to "Boleh berhenti atau lanjut",
        "Better to go on" to "Lebih baik lanjut",
        "Better to stop" to "Lebih baik berhenti",
        "Do not stop" to "Jangan berhenti",
        "Must stop" to "Harus berhenti",
        "in the middle" to "di tengah",
        "at the start" to "di awal",
        "at the end" to "di akhir",
        "Throat" to "Tenggorokan",
        "Tongue" to "Lidah",
        "Lips" to "Bibir",
    ).sortedByDescending { it.first.length }

    /** [text] from a lesson as shown: in Indonesian when the app is, phrase by phrase ("Ba at the start", "Alif · Throat"). */
    fun note(text: String) = if (appInIndonesian()) INDONESIAN.fold(text) { t, (en, id) -> t.replace(en, id) } else text

    /**
     * A lesson like lesson [n] of Iqro [book] with other syllables, for a quiz taken again so it can't be learnt by heart:
     * books 1–4 are generated again with their seeds moved by [salt]; books 5–6 are written-out Quran words, so it draws
     * on the book's lessons so far that teach the same rules.
     */
    fun fresh(book: Int, n: Int, salt: Int): Lesson = when (book) {
        1 -> book1(salt).lessons[n - 1]
        2 -> book2(salt).lessons[n - 1]
        3 -> book3(salt).lessons[n - 1]
        4 -> book4(salt).lessons[n - 1]
        else -> BOOKS[book - 1].lessons.let { all ->
            // A word can be in more than one lesson (reviews); each once, or a quiz could ask it twice.
            Lesson(all.take(n).filter { it.rules == all[n - 1].rules }.flatMap { it.items }.distinctBy { it.ar }.distinctBy { it.read }, all[n - 1].rules)
        }
    }

    /** [lesson] with its readings, notes and rules as shown (see [note]); each maps to one text, so answers still match. */
    fun shown(lesson: Lesson) = Lesson(lesson.items.map(::shown), lesson.rules.map(::note))

    fun shown(i: Item) = Item(i.ar, note(i.read), note(i.note), i.group, i.parts, i.sep)

    private val ALIF = Hijaiyah.LETTERS[0]
    // Hamzah has its own lessons in Iqro 1; the generated words don't use it.
    private val CONSONANTS = Hijaiyah.LETTERS.drop(1).filter { it.ar != "ء" }
    private val JOINERS = CONSONANTS.filter { it.joins }
    private val SHORT = listOf(A, I, U)
    private val TANWIN = listOf(AN, IN, UN)
    private val POSITIONS = listOf("at the start", "in the middle", "at the end")

    private fun letters(s: String) = s.split(" ").map { g -> Hijaiyah.LETTERS.first { it.ar == g } }

    /** [n] items from [make] (given how many are made so far) with distinct Arabic and readings; null means "try again". */
    private fun distinct(n: Int, make: (Int) -> Item?): List<Item> {
        val out = mutableListOf<Item>()
        while (out.size < n) make(out.size)?.takeIf { i -> out.none { it.read == i.read || it.ar == i.ar } }?.let { out += it }
        return out
    }

    /**
     * A random letter for [mark]: alif only starts a word, with a short vowel; ya and wau don't carry their own long
     * vowel, and take no sukun (that would be a diphthong, not "ay"/"aw").
     */
    private fun pick(r: Random, mark: Mark, first: Boolean): Letter {
        if (first && mark in SHORT && r.nextInt(6) == 0) return ALIF
        return CONSONANTS.filter {
            !(it.ar == "ي" && (mark == II || mark == SUKUN)) && !(it.ar == "و" && (mark == UU || mark == SUKUN))
        }.random(r)
    }

    /** A random word with these [marks], or null when its reading would be unclear. */
    private fun gen(r: Random, vararg marks: Mark): Item? {
        val parts = marks.mapIndexed { i, m -> pick(r, m, i == 0) to m }
        return if (Hijaiyah.clear(parts)) Hijaiyah.word(*parts.toTypedArray()) else null
    }

    private fun Item.noted(note: String) = Item(ar, read, note, group, parts, sep)

    private val YA = Hijaiyah.LETTERS.first { it.ar == "ي" }
    private val WAU = Hijaiyah.LETTERS.first { it.ar == "و" }
    private val MIM = Hijaiyah.LETTERS.first { it.ar == "م" }
    private val NUN = Hijaiyah.LETTERS.first { it.ar == "ن" }

    /** A word of [len] fathah letters with one of [focus] at [pos]; the letter before it joins, so the connected form shows. */
    private fun withFocus(r: Random, focus: List<Letter>, len: Int, pos: Int): Item {
        val l = focus.random(r)
        val word = List(len) { p -> when (p) { pos -> l; pos - 1 -> JOINERS.random(r); else -> CONSONANTS.random(r) } }
        val where = POSITIONS[if (pos == 0) 0 else if (pos == len - 1) 2 else 1]
        return Hijaiyah.word(*word.map { it to A }.toTypedArray()).noted("${l.name} $where")
    }

    /** A word ending in [end] with sukun after [extra] letters with short vowels: "لَمْ", "مِنْ". */
    private fun endsWith(r: Random, end: Letter, extra: Int): Item? {
        val marks = List(extra) { SHORT.random(r) }
        val parts = List(extra) { pick(r, marks[it], it == 0) to marks[it] } + (end to SUKUN)
        return if (Hijaiyah.clear(parts)) Hijaiyah.word(*parts.toTypedArray()) else null
    }

    /** "بَيْ" / "بَوْ" ([y] after fathah with sukun), optionally followed by one more letter. */
    private fun diphthong(r: Random, y: Letter, tail: Boolean): Item? {
        val parts = listOf(pick(r, A, true) to A, y to SUKUN) + (if (tail) listOf(pick(r, A, false) to A) else emptyList())
        return if (Hijaiyah.clear(parts)) Hijaiyah.word(*parts.toTypedArray()) else null
    }

    /** "اَبْ", "اِجْ": alif with a short vowel, then a letter with sukun, optionally one more letter. */
    private fun alifSukun(r: Random, tail: Boolean): Item? {
        val x = CONSONANTS.filter { it.ar != "ي" && it.ar != "و" }.random(r)
        val parts = listOf(ALIF to SHORT.random(r), x to SUKUN) + (if (tail) listOf(pick(r, A, false) to SHORT.random(r)) else emptyList())
        return if (Hijaiyah.clear(parts)) Hijaiyah.word(*parts.toTypedArray()) else null
    }

    /** Iqro 1: the letters a few at a time with fathah (as in Bahan Ajar 1–8): the letters themselves, then runs of two or three. */
    private fun book1(salt: Int = 0): Book {
        val units = listOf("ا ب ت ث", "ج ح خ", "د ذ ر ز", "س ش ص", "ض ط ظ ع", "غ ف ق", "ك ل م ن", "و ه ء ي").map(::letters)
        val lessons = units.flatMapIndexed { i, unit ->
            val r = Random(10 + i + salt)
            val seen = units.take(i + 1).flatten()
            fun runs(n: Int, size: IntRange) = distinct(n) {
                val run = (listOf(unit.random(r)) + List(size.random(r) - 1) { seen.random(r) }).shuffled(r)
                Hijaiyah.of(run.map { it to A }, " ")
            }
            val singles = unit.map { l -> Hijaiyah.of(listOf(l to A), note = "${l.name} · ${l.makhraj}", group = l.group) }
            listOf(Lesson(singles + runs(4, 2..2)), Lesson(runs(6, 2..3)))
        }
        val r = Random(19 + salt)
        val review = Lesson(distinct(6) {
            val run = List(3) { Hijaiyah.LETTERS.random(r) }
            Hijaiyah.of(run.map { it to A }, " ")
        })
        return Book(lessons + review)
    }

    /** Iqro 2: connected letters, five groups, each as two- and three-letter words (Bahan Ajar 9–12); then mad asli with alif (13). */
    private fun book2(salt: Int = 0): Book {
        val groups = listOf("ب ت ث ن ي", "ج ح خ ع غ", "ف ق ك ل م", "س ش ص ض", "ط ظ ه").map(::letters)
        val connected = groups.flatMapIndexed { i, focus ->
            val r = Random(20 + i + salt)
            listOf(
                Lesson(distinct(6) { k -> withFocus(r, focus, 2, k % 2) }),
                Lesson(distinct(6) { k -> withFocus(r, focus, 3, k % 3) }),
            )
        }
        val r = Random(26 + salt)
        val mad = listOf(
            Lesson(distinct(6) { gen(r, AA) }),
            Lesson(distinct(6) { k -> if (k % 2 == 0) gen(r, AA, A) else gen(r, A, AA) }),
            Lesson(listOf(
                i("هٰذَا", "haadzaa"), i("تَعَالٰى", "ta'aalaa"), i("نَصَارٰى", "nashaaraa"),
                i("اٰدَمَ", "aadama"), i("عَلَا", "'alaa"), i("دَعَا", "da'aa"),
            )),
            Lesson(distinct(6) { val long = r.nextInt(3); gen(r, *Array(3) { if (it == long) AA else A }) }),
        )
        return Book(connected + mad)
    }

    /** Iqro 3: kasrah (Bahan Ajar 14, with ـهٖ and ta marbuthah), then dhammah (16, with ـهٗ), long vowels, mixed. */
    private fun book3(salt: Int = 0): Book {
        val r = List(13) { Random(30 + it + salt) }
        fun short(n: Int, last: Mark?, rnd: Random) = Array(n) { if (it == n - 1 && last != null) last else SHORT.random(rnd) }
        return Book(listOf(
            Lesson(distinct(6) { gen(r[0], I) }),
            Lesson(distinct(6) { k -> if (k % 2 == 0) gen(r[1], A, I) else gen(r[1], I, A) }),
            Lesson(distinct(6) { val m = Array(3) { SHORT.random(r[2]) }; if (I in m) gen(r[2], *m) else null }),
            Lesson(distinct(6) { k -> if (k < 3) gen(r[3], II) else if (k % 2 == 0) gen(r[3], A, II) else gen(r[3], II, A) }),
            Lesson(distinct(6) { k ->
                val n = 1 + k % 2
                gen(r[4], *short(n, I, r[4]))?.let { Item(it.ar + "هٖ", it.read + "hii") }
            }),
            Lesson(distinct(6) { gen(r[5], A, A)?.let { Item(it.ar + "ةِ", it.read + "ti") } }),
            Lesson(distinct(6) { gen(r[6], U) }),
            Lesson(distinct(6) { k -> if (k % 2 == 0) gen(r[7], A, U) else gen(r[7], U, A) }),
            Lesson(distinct(6) { val m = Array(3) { SHORT.random(r[8]) }; if (U in m) gen(r[8], *m) else null }),
            Lesson(distinct(6) { k -> if (k < 3) gen(r[9], UU) else if (k % 2 == 0) gen(r[9], A, UU) else gen(r[9], UU, A) }),
            Lesson(distinct(6) { k ->
                val n = 1 + k % 2
                gen(r[10], *short(n, listOf(A, U).random(r[10]), r[10]))?.let { Item(it.ar + "هٗ", it.read + "huu") }
            }),
            Lesson(distinct(6) { val marks = Array(3) { SHORT.random(r[11]) }; if (marks.all { it == A }) null else gen(r[11], *marks) }),
            Lesson(distinct(6) {
                val n = 2 + r[12].nextInt(2)
                val long = r[12].nextInt(n)
                gen(r[12], *Array(n) { if (it == long) listOf(AA, II, UU).random(r[12]) else SHORT.random(r[12]) })
            }),
        ))
    }

    /** Iqro 4: tanwin (Bahan Ajar 18–19), ay/aw (20), mim and nun sukun (21), alif + sukun (22–23), sukun, qalqalah, review. */
    private fun book4(salt: Int = 0): Book {
        val r = List(14) { Random(40 + it + salt) }
        val qalqalah = letters("ق ط ب ج د")
        return Book(listOf(
            Lesson(distinct(6) { gen(r[0], AN) }),
            Lesson(distinct(6) { k -> if (k < 3) gen(r[1], SHORT.random(r[1]), AN) else gen(r[1], SHORT.random(r[1]), SHORT.random(r[1]), AN) }),
            Lesson(distinct(6) { k -> if (k < 3) gen(r[2], IN) else gen(r[2], SHORT.random(r[2]), IN) }),
            Lesson(distinct(6) { k -> if (k < 3) gen(r[3], UN) else gen(r[3], SHORT.random(r[3]), UN) }),
            Lesson(distinct(6) { gen(r[4], SHORT.random(r[4]), SHORT.random(r[4]), TANWIN.random(r[4])) }),
            Lesson(distinct(6) { k -> diphthong(r[5], YA, k >= 3) }),
            Lesson(distinct(6) { k -> diphthong(r[6], WAU, k >= 3) }),
            Lesson(distinct(6) { k -> diphthong(r[7], if (k % 2 == 0) YA else WAU, k >= 2) }),
            Lesson(distinct(6) { k -> endsWith(r[8], MIM, if (k < 3) 1 else 2) }),
            Lesson(distinct(6) { k -> endsWith(r[9], NUN, if (k < 3) 1 else 2) }),
            Lesson(distinct(6) { k -> alifSukun(r[10], k >= 3) }),
            Lesson(distinct(6) { k ->
                if (k < 3) gen(r[11], SHORT.random(r[11]), SUKUN) else gen(r[11], SHORT.random(r[11]), SUKUN, SHORT.random(r[11]))
            }),
            Lesson(distinct(6) { k ->
                val first = SHORT.random(r[12]).let { pick(r[12], it, true) to it }
                // One per qalqalah letter at the end of a word, then one in the middle.
                val parts = if (k < 5) listOf(first, qalqalah[k] to SUKUN)
                else listOf(first, qalqalah.random(r[12]) to SUKUN, CONSONANTS.random(r[12]) to SHORT.random(r[12]))
                if (Hijaiyah.clear(parts)) Hijaiyah.word(*parts.toTypedArray()).noted("Qalqalah") else null
            }),
            Lesson(distinct(6) { k ->
                when (k % 3) {
                    0 -> gen(r[13], SHORT.random(r[13]), TANWIN.random(r[13]))
                    1 -> gen(r[13], SHORT.random(r[13]), SUKUN, SHORT.random(r[13]))
                    else -> gen(r[13], SHORT.random(r[13]), SUKUN, SHORT.random(r[13]), TANWIN.random(r[13]))
                }
            }),
        ))
    }

    private fun i(ar: String, read: String, note: String = "") = Item(ar, read, note)

    /** Iqro 5: tasydid, alif lam qamariyah/syamsiyah, Allah, reading at a stop (waqaf), mad far'i (Bahan Ajar 25–32). */
    private fun book5(): Book {
        val tasydid = "Tasydid: the letter is read twice"
        val alifLam = listOf(QAMARIYAH, SYAMSIYAH)
        val dropVowel = "At a stop the last vowel is dropped"
        val dropTanwin = "At a stop the tanwin is dropped"
        return Book(listOf(
            Lesson(listOf(
                i("رَبَّ", "rabba", tasydid), i("اِنَّ", "inna", tasydid), i("ثُمَّ", "tsumma", tasydid),
                i("اُمِّ", "ummi", tasydid), i("عَلَّمَ", "'allama", tasydid), i("حَقَّ", "ḥaqqa", tasydid),
            )),
            Lesson(listOf(
                i("كَبَّرَ", "kabbara", tasydid), i("يُكَبِّرُ", "yukabbiru", tasydid), i("رَتَّلَ", "rattala", tasydid),
                i("يُرَتِّلُ", "yurattilu", tasydid), i("اَذَّنَ", "adzdzana", tasydid), i("يُؤَذِّنُ", "yu'adzdzinu", tasydid),
                i("قَدَّمَ", "qaddama", tasydid), i("نَزَّلَ", "nazzala", tasydid),
            )),
            Lesson(listOf(
                i("اَلْحَمْدُ", "al-ḥamdu", QAMARIYAH), i("اَلْقَمَرُ", "al-qamaru", QAMARIYAH),
                i("اَلْكِتَابُ", "al-kitaabu", QAMARIYAH), i("اَلْبَيْتُ", "al-baitu", QAMARIYAH),
                i("اَلْعَلِيْمُ", "al-'aliimu", QAMARIYAH), i("اَلْمَلِكُ", "al-maliku", QAMARIYAH),
            ), alifLam),
            Lesson(listOf(
                i("اَلشَّمْسُ", "asy-syamsu", SYAMSIYAH), i("اَلنَّاسُ", "an-naasu", SYAMSIYAH),
                i("اَلرَّحْمٰنُ", "ar-raḥmaanu", SYAMSIYAH), i("اَلتَّوَّابُ", "at-tawwaabu", SYAMSIYAH),
                i("اَلدِّيْنُ", "ad-diinu", SYAMSIYAH), i("اَلسَّمَاۤءُ", "as-samaa'u", SYAMSIYAH),
            ), alifLam),
            Lesson(listOf(
                i("اَلْفَلَقُ", "al-falaqu", QAMARIYAH), i("اَلصِّرَاطُ", "ash-shiraathu", SYAMSIYAH),
                i("اَلْيَوْمُ", "al-yaumu", QAMARIYAH), i("اَلنُّوْرُ", "an-nuuru", SYAMSIYAH),
                i("اَلْغَفُوْرُ", "al-ghafuuru", QAMARIYAH), i("اَلظّٰلِمِيْنَ", "azh-zhaalimiina", SYAMSIYAH),
            ), alifLam),
            Lesson(listOf(
                i("اللّٰهُ", "allaahu"), i("وَاللّٰهُ", "wallaahu"), i("بِسْمِ اللّٰهِ", "bismillaahi"),
                i("رَسُوْلُ اللّٰهِ", "rasuulullaahi"), i("اَلْحَمْدُ لِلّٰهِ", "al-ḥamdu lillaahi"), i("اِنَّ اللّٰهَ", "innallaaha"),
            )),
            Lesson(listOf(
                i("نَسْتَعِيْنُ", "nasta'iin", dropVowel), i("اَلْعٰلَمِيْنَ", "al-'aalamiin", dropVowel),
                i("اَلصَّمَدُ", "ash-shamad", dropVowel), i("خَلَقَ", "khalaq", dropVowel),
                i("اَكْبَرُ", "akbar", dropVowel), i("يَقُوْلُ", "yaquul", dropVowel),
            )),
            Lesson(listOf(
                i("رَحِيْمٌ", "raḥiim", dropTanwin), i("اَحَدٌ", "aḥad", dropTanwin),
                i("قَدِيْرٌ", "qadiir", dropTanwin), i("كَبِيْرٌ", "kabiir", dropTanwin),
                i("رَحْمَةٌ", "raḥmah", "At a stop ta marbuthah reads h"), i("نِعْمَةٌ", "ni'mah", "At a stop ta marbuthah reads h"),
                i("عَلِيْمًا", "'aliimaa", "At a stop fathatain reads a long a"),
            )),
            Lesson(listOf(
                i("جَاۤءَ", "jaa'a", MAD_WAJIB), i("سَوَاۤءٌ", "sawaa'un", MAD_WAJIB), i("اَلسَّمَاۤءِ", "as-samaa'i", MAD_WAJIB),
                i("سُوْۤءٌ", "suu'un", MAD_WAJIB), i("جِيْۤءَ", "jii'a", MAD_WAJIB), i("شَاۤءَ", "syaa'a", MAD_WAJIB),
            )),
            Lesson(listOf(
                i("يٰۤاَيُّهَا", "yaa ayyuhaa", MAD_JAIZ), i("اِنَّاۤ اَعْطَيْنٰكَ", "innaa a'thainaaka", MAD_JAIZ),
                i("قُوْۤا اَنْفُسَكُمْ", "quu anfusakum", MAD_JAIZ), i("بِمَاۤ اُنْزِلَ", "bimaa unzila", MAD_JAIZ),
                i("فِيْۤ اَنْفُسِكُمْ", "fii anfusikum", MAD_JAIZ), i("لَاۤ اِلٰهَ", "laa ilaaha", MAD_JAIZ),
            )),
            Lesson(listOf(
                i("اَلرَّحِيْمِ", "ar-raḥiim", MAD_ARIDH), i("يَعْلَمُوْنَ", "ya'lamuun", MAD_ARIDH),
                i("اَلْمُتَّقِيْنَ", "al-muttaqiin", MAD_ARIDH), i("اَلْمُسْتَقِيْمَ", "al-mustaqiim", MAD_ARIDH),
                i("اَلدِّيْنِ", "ad-diin", MAD_ARIDH), i("يُؤْمِنُوْنَ", "yu'minuun", MAD_ARIDH),
            )),
            Lesson(listOf(
                i("جَاۤءَ", "jaa'a", MAD_WAJIB), i("سَوَاۤءٌ", "sawaa'un", MAD_WAJIB), i("اَلسَّمَاۤءِ", "as-samaa'i", MAD_WAJIB),
                i("يٰۤاَيُّهَا", "yaa ayyuhaa", MAD_JAIZ), i("اِنَّاۤ اَعْطَيْنٰكَ", "innaa a'thainaaka", MAD_JAIZ),
                i("قُوْۤا اَنْفُسَكُمْ", "quu anfusakum", MAD_JAIZ),
                i("اَلرَّحِيْمِ", "ar-raḥiim", MAD_ARIDH), i("يَعْلَمُوْنَ", "ya'lamuun", MAD_ARIDH),
            ), listOf(MAD_WAJIB, MAD_JAIZ, MAD_ARIDH)),
            Lesson(listOf(
                i("اَلضَّاۤلِّيْنَ", "adh-dhaalliin"), i("اَلصَّاۤخَّةُ", "ash-shaakhkhatu"), i("اَلْحَاۤقَّةُ", "al-ḥaaqqatu"),
                i("اَلطَّاۤمَّةُ", "ath-thaammatu"), i("دَاۤبَّةٍ", "daabbatin"), i("تُحَاۤجُّوْنَ", "tuḥaajjuun"),
            )),
        ))
    }

    /** Iqro 6: nun sukun and tanwin (izhar, idgham, iqlab, ikhfa), waqaf signs and readings at a stop, fawatihussuwar, verses (33–42). */
    private fun book6(): Book {
        val nun = listOf(IZHAR, IDGHAM_GHUNNAH, IDGHAM, IQLAB, IKHFA)
        val stop = "At a stop: press the tasydid and hold it 2 counts"
        return Book(listOf(
            Lesson(listOf(
                i("مَنْ اٰمَنَ", "man aamana", IZHAR), i("مِنْ عِلْمٍ", "min 'ilmin", IZHAR), i("يَنْهَوْنَ", "yanhauna", IZHAR),
                i("مِنْهُمْ", "minhum", IZHAR), i("عَذَابٌ اَلِيْمٌ", "'adzaabun aliimun", IZHAR), i("مِنْ خَيْرٍ", "min khairin", IZHAR),
            ), nun),
            Lesson(listOf(
                i("مَنْ يَّقُوْلُ", "may yaquulu", IDGHAM_GHUNNAH), i("مِنْ نِّعْمَةٍ", "min ni'matin", IDGHAM_GHUNNAH),
                i("مِنْ مَّاۤءٍ", "mim maa'in", IDGHAM_GHUNNAH), i("مِنْ وَّالٍ", "miw waalin", IDGHAM_GHUNNAH),
                i("وُجُوْهٌ يَّوْمَىِٕذٍ", "wujuuhuy yaumaidzin", IDGHAM_GHUNNAH), i("مِنْ نُّوْرٍ", "min nuurin", IDGHAM_GHUNNAH),
            ), nun),
            Lesson(listOf(
                i("مِنْ رَّبِّهِمْ", "mir rabbihim", IDGHAM), i("مِنْ لَّدُنْهُ", "mil ladunhu", IDGHAM),
                i("غَفُوْرٌ رَّحِيْمٌ", "ghafuurur raḥiimun", IDGHAM), i("مِنْ رَّسُوْلٍ", "mir rasuulin", IDGHAM),
                i("مِنْ لَّدُنْكَ", "mil ladunka", IDGHAM), i("هُدًى لِّلْمُتَّقِيْنَ", "hudal lil-muttaqiina", IDGHAM),
            ), nun),
            Lesson(listOf(
                i("مِنْۢ بَعْدِ", "mim ba'di", IQLAB), i("اَنْۢبِئْهُمْ", "ambi'hum", IQLAB), i("سَمِيْعٌۢ بَصِيْرٌ", "samii'um bashiirun", IQLAB),
                i("مَنْۢ بَخِلَ", "mam bakhila", IQLAB), i("لَيُنْۢبَذَنَّ", "layumbadzanna", IQLAB), i("اَنْۢبَتَتْ", "ambatat", IQLAB),
            ), nun),
            Lesson(listOf(
                i("مِنْ قَبْلِ", "ming qabli", IKHFA), i("اَنْتُمْ", "antum", IKHFA), i("يَنْصُرُكُمْ", "yanshurukum", IKHFA),
                i("مَنْ ذَا", "man dzaa", IKHFA), i("اَنْفُسَكُمْ", "anfusakum", IKHFA), i("عَنْ صَلَاتِهِمْ", "'an shalaatihim", IKHFA),
            ), nun),
            Lesson(listOf(
                i("مِنْ جُوْعٍ", "min juu'in", IKHFA), i("مِنْ دُوْنِهَا", "min duunihaa", IKHFA), i("مِنْ ذُرِّيَّةٍ", "min dzurriyyatin", IKHFA),
                i("مَنْ صَلَحَ", "man shalaḥa", IKHFA), i("مِنْ شَرِّ", "min syarri", IKHFA), i("مِنْ كُلِّ", "ming kulli", IKHFA),
            ), nun),
            Lesson(listOf(
                i("مِنْ شَرِّ", "min syarri", IKHFA), i("مِنْ كُلِّ", "ming kulli", IKHFA), i("اَنْعَمْتَ", "an'amta", IZHAR),
                i("فَمَنْ يَّعْمَلْ", "famay ya'mal", IDGHAM_GHUNNAH), i("هُدًى لِّلْمُتَّقِيْنَ", "hudal lil-muttaqiina", IDGHAM),
                i("مِنْۢ بَيْنِ", "mim baini", IQLAB),
            ), nun),
            Lesson(listOf(
                i("عَلِيْمٌ حَكِيْمٌ", "'aliimun ḥakiimun", IZHAR), i("مِنْ نُّوْرٍ", "min nuurin", IDGHAM_GHUNNAH),
                i("اَنْۢبَتَتْ", "ambatat", IQLAB), i("مِنْ فَضْلِهٖ", "min fadhlihii", IKHFA),
                i("يَنْطِقُوْنَ", "yanthiquuna", IKHFA), i("سَمِيْعٌ عَلِيْمٌ", "samii'un 'aliimun", IZHAR),
            ), nun),
            Lesson(listOf(
                i("م", "Must stop", "Waqaf lazim"), i("لا", "Do not stop", "'Adamul waqf"), i("ج", "May stop or go on", "Waqaf jaiz"),
                i("صلى", "Better to go on", "Washal awla"), i("قلى", "Better to stop", "Waqaf awla"),
                i("∴  ∴", "Stop at one of the two", "Mu'anaqah"),
            )),
            Lesson(listOf(
                i("لَهُنَّ", "lahunn", stop), i("ثُمَّ", "tsumm", stop), i("حَقًّا", "ḥaqqaa", "At a stop fathatain reads a long a; hold the tasydid"),
                i("تَبَّ", "tabb", "At a stop: hold the tasydid, then echo (qalqalah)"),
                i("اَلْحَقِّ", "al-ḥaqq", "At a stop: hold the tasydid, then echo (qalqalah)"), i("حَجَّ", "ḥajj", "At a stop: hold the tasydid, then echo (qalqalah)"),
            )),
            Lesson(listOf(
                i("الٓمٓ", "alif laam miim", "Al-Baqarah 1"), i("الٓرٰ", "alif laam raa", "Yunus 1"), i("يسٓ", "yaa siin", "Yasin 1"),
                i("طٰهٰ", "thaa haa", "Taha 1"), i("حٰمٓ", "ḥaa miim", "Ghafir 1"), i("كٓهٰيٰعٓصٓ", "kaaf haa yaa 'ain shaad", "Maryam 1"),
                i("طٰسٓمٓ", "thaa siin miim", "Asy-Syu'ara 1"), i("قٓ", "qaaf", "Qaf 1"),
            )),
            Lesson(listOf(
                i("قُلْ هُوَ اللّٰهُ اَحَدٌ", "qul huwallaahu aḥad", "Al-Ikhlas 1"), i("اَللّٰهُ الصَّمَدُ", "allaahush shamad", "Al-Ikhlas 2"),
                i("لَمْ يَلِدْ وَلَمْ يُوْلَدْ", "lam yalid wa lam yuulad", "Al-Ikhlas 3"),
                i("وَلَمْ يَكُنْ لَّهٗ كُفُوًا اَحَدٌ", "wa lam yakul lahuu kufuwan aḥad", "Al-Ikhlas 4"),
            )),
            Lesson(listOf(
                i("اِنَّاۤ اَعْطَيْنٰكَ الْكَوْثَرَ", "innaa a'thainaakal kautsar", "Al-Kautsar 1"),
                i("فَصَلِّ لِرَبِّكَ وَانْحَرْ", "fashalli lirabbika wanḥar", "Al-Kautsar 2"),
                i("اِنَّ شَانِئَكَ هُوَ الْاَبْتَرُ", "inna syaani'aka huwal abtar", "Al-Kautsar 3"),
                i("مٰلِكِ يَوْمِ الدِّيْنِ", "maaliki yaumid diin", "Al-Fatihah 4"),
                i("اِيَّاكَ نَعْبُدُ وَاِيَّاكَ نَسْتَعِيْنُ", "iyyaaka na'budu wa iyyaaka nasta'iin", "Al-Fatihah 5"),
            )),
        ))
    }
}
