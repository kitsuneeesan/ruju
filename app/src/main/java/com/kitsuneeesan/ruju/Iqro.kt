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
 * The six Iqro books (each lesson is quizzed at its end):
 * 1 single letters with fathah, 2 connected letters + mad asli, 3 kasrah & dhammah + long vowels,
 * 4 tanwin, sukun, qalqalah, 5 tasydid, alif lam, waqaf, mad far'i, 6 nun sukun rules, waqaf signs, fawatihussuwar, verses.
 * Books 1–4 are generated from [Hijaiyah.LETTERS] with fixed seeds, so the lessons are the same every time;
 * books 5–6 need real Quran words, so they are written out.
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

    private val ALIF = Hijaiyah.LETTERS[0]
    private val CONSONANTS = Hijaiyah.LETTERS.drop(1)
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

    private fun Item.noted(note: String) = Item(ar, read, note, group)

    /** Iqro 1: the letters one by one with fathah, then two or three separate letters read in one go. */
    private fun book1(): Book {
        val groups = listOf("ا ب ت ث ج", "ح خ د ذ ر", "ز س ش ص ض", "ط ظ ع غ ف", "ق ك ل م ن", "و ه ي").map(::letters)
        return Book(groups.mapIndexed { i, group ->
            val r = Random(10 + i)
            val seen = groups.take(i + 1).flatten()
            val singles = group.map { l -> Item(l.ar + A.sign, l.c + "a", "${l.name} · ${l.makhraj}", l.group) }
            val runs = distinct(if (i == 0) 2 else 3) {
                val run = (listOf(group.random(r)) + List(1 + r.nextInt(2)) { seen.random(r) }).shuffled(r)
                Item(run.joinToString(" ") { it.ar + A.sign }, run.joinToString(" ") { it.c + "a" })
            }
            Lesson(singles + runs)
        })
    }

    /** Iqro 2: each letter at the start, middle and end of a word, all fathah; then mad asli (fathah + alif). */
    private fun book2(): Book {
        val connected = listOf("ب ت ث ج ح خ", "د ذ ر ز س ش", "ص ض ط ظ ع غ", "ف ق ك ل م ن و ه ي").map(::letters).mapIndexed { i, focus ->
            val r = Random(20 + i)
            Lesson(distinct(focus.size) { k ->
                val l = focus[k]
                val pos = k % 3
                // The letter before must join it, or the connected form wouldn't show.
                val word = List(3) { p -> when (p) { pos -> l; pos - 1 -> JOINERS.random(r); else -> CONSONANTS.random(r) } }
                Hijaiyah.word(*word.map { it to A }.toTypedArray()).noted("${l.name} ${POSITIONS[pos]}")
            })
        }
        val r1 = Random(25)
        val r2 = Random(26)
        val mad = Lesson(distinct(6) { k -> if (k < 3) gen(r1, AA) else if (r1.nextBoolean()) gen(r1, AA, A) else gen(r1, A, AA) })
        val words = Lesson(distinct(6) { val long = r2.nextInt(3); gen(r2, *Array(3) { if (it == long) AA else A }) })
        return Book(connected + mad + words)
    }

    /** Iqro 3: kasrah, dhammah, mixed short vowels, long ii/uu, then words with long vowels. */
    private fun book3(): Book {
        val r = List(5) { Random(30 + it) }
        return Book(listOf(
            Lesson(distinct(6) { gen(r[0], I) }),
            Lesson(distinct(6) { gen(r[1], U) }),
            Lesson(distinct(6) { val marks = Array(3) { SHORT.random(r[2]) }; if (marks.all { it == A }) null else gen(r[2], *marks) }),
            Lesson(distinct(6) { k -> gen(r[3], if (k % 2 == 0) II else UU) }),
            Lesson(distinct(6) {
                val n = 2 + r[4].nextInt(2)
                val long = r[4].nextInt(n)
                gen(r[4], *Array(n) { if (it == long) listOf(AA, II, UU).random(r[4]) else SHORT.random(r[4]) })
            }),
        ))
    }

    /** Iqro 4: tanwin, tanwin in words, sukun, qalqalah, review. */
    private fun book4(): Book {
        val r = List(5) { Random(40 + it) }
        val qalqalah = letters("ق ط ب ج د")
        return Book(listOf(
            Lesson(distinct(6) { k -> gen(r[0], TANWIN[k % 3]) }),
            Lesson(distinct(6) { gen(r[1], SHORT.random(r[1]), SHORT.random(r[1]), TANWIN.random(r[1])) }),
            Lesson(distinct(6) { k ->
                if (k < 3) gen(r[2], SHORT.random(r[2]), SUKUN) else gen(r[2], SHORT.random(r[2]), SUKUN, SHORT.random(r[2]))
            }),
            Lesson(distinct(6) { k ->
                val first = SHORT.random(r[3]).let { pick(r[3], it, true) to it }
                // One per qalqalah letter at the end of a word, then one in the middle.
                val parts = if (k < 5) listOf(first, qalqalah[k] to SUKUN)
                else listOf(first, qalqalah.random(r[3]) to SUKUN, CONSONANTS.random(r[3]) to SHORT.random(r[3]))
                if (Hijaiyah.clear(parts)) Hijaiyah.word(*parts.toTypedArray()).noted("Qalqalah") else null
            }),
            Lesson(distinct(6) { k ->
                when (k % 3) {
                    0 -> gen(r[4], SHORT.random(r[4]), TANWIN.random(r[4]))
                    1 -> gen(r[4], SHORT.random(r[4]), SUKUN, SHORT.random(r[4]))
                    else -> gen(r[4], SHORT.random(r[4]), SUKUN, SHORT.random(r[4]), TANWIN.random(r[4]))
                }
            }),
        ))
    }

    private fun i(ar: String, read: String, note: String = "") = Item(ar, read, note)

    /** Iqro 5: tasydid, alif lam qamariyah/syamsiyah, reading at a stop (waqaf), mad far'i. */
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
                i("نَسْتَعِيْنُ", "nasta'iin", dropVowel), i("اَلْعٰلَمِيْنَ", "al-'aalamiin", dropVowel),
                i("رَحِيْمٌ", "raḥiim", dropTanwin), i("اَحَدٌ", "aḥad", dropTanwin),
                i("رَحْمَةٌ", "raḥmah", "At a stop ta marbuthah reads h"),
                i("عَلِيْمًا", "'aliimaa", "At a stop fathatain reads a long a"),
            )),
            Lesson(listOf(
                i("جَاۤءَ", "jaa'a", MAD_WAJIB), i("سَوَاۤءٌ", "sawaa'un", MAD_WAJIB), i("اَلسَّمَاۤءِ", "as-samaa'i", MAD_WAJIB),
                i("يٰۤاَيُّهَا", "yaa ayyuhaa", MAD_JAIZ), i("اِنَّاۤ اَعْطَيْنٰكَ", "innaa a'thainaaka", MAD_JAIZ),
                i("قُوْۤا اَنْفُسَكُمْ", "quu anfusakum", MAD_JAIZ),
                i("اَلرَّحِيْمِ", "ar-raḥiim", MAD_ARIDH), i("يَعْلَمُوْنَ", "ya'lamuun", MAD_ARIDH),
            ), listOf(MAD_WAJIB, MAD_JAIZ, MAD_ARIDH)),
        ))
    }

    /** Iqro 6: nun sukun and tanwin (izhar, idgham, iqlab, ikhfa), waqaf signs, fawatihussuwar, Al-Ikhlas. */
    private fun book6(): Book {
        val nun = listOf(IZHAR, IDGHAM_GHUNNAH, IDGHAM, IQLAB, IKHFA)
        return Book(listOf(
            Lesson(listOf(
                i("مَنْ اٰمَنَ", "man aamana", IZHAR), i("مِنْ عِلْمٍ", "min 'ilmin", IZHAR), i("يَنْهَوْنَ", "yanhauna", IZHAR),
                i("مِنْهُمْ", "minhum", IZHAR), i("عَذَابٌ اَلِيْمٌ", "'adzaabun aliimun", IZHAR), i("مِنْ خَيْرٍ", "min khairin", IZHAR),
            ), nun),
            Lesson(listOf(
                i("مَنْ يَّقُوْلُ", "may yaquulu", IDGHAM_GHUNNAH), i("مِنْ نِّعْمَةٍ", "min ni'matin", IDGHAM_GHUNNAH),
                i("مِنْ مَّاۤءٍ", "mim maa'in", IDGHAM_GHUNNAH), i("مِنْ وَّالٍ", "miw waalin", IDGHAM_GHUNNAH),
                i("مِنْ رَّبِّهِمْ", "mir rabbihim", IDGHAM), i("مِنْ لَّدُنْهُ", "mil ladunhu", IDGHAM),
                i("غَفُوْرٌ رَّحِيْمٌ", "ghafuurur raḥiimun", IDGHAM),
            ), nun),
            Lesson(listOf(
                i("مِنْۢ بَعْدِ", "mim ba'di", IQLAB), i("اَنْۢبِئْهُمْ", "ambi'hum", IQLAB), i("سَمِيْعٌۢ بَصِيْرٌ", "samii'um bashiirun", IQLAB),
                i("مَنْۢ بَخِلَ", "mam bakhila", IQLAB), i("لَيُنْۢبَذَنَّ", "layumbadzanna", IQLAB),
            ), nun),
            Lesson(listOf(
                i("مِنْ قَبْلِ", "ming qabli", IKHFA), i("اَنْتُمْ", "antum", IKHFA), i("يَنْصُرُكُمْ", "yanshurukum", IKHFA),
                i("مَنْ ذَا", "man dzaa", IKHFA), i("اَنْفُسَكُمْ", "anfusakum", IKHFA), i("عَنْ صَلَاتِهِمْ", "'an shalaatihim", IKHFA),
            ), nun),
            Lesson(listOf(
                i("مِنْ شَرِّ", "min syarri", IKHFA), i("مِنْ كُلِّ", "ming kulli", IKHFA), i("اَنْعَمْتَ", "an'amta", IZHAR),
                i("فَمَنْ يَّعْمَلْ", "famay ya'mal", IDGHAM_GHUNNAH), i("هُدًى لِّلْمُتَّقِيْنَ", "hudal lil-muttaqiina", IDGHAM),
                i("مِنْۢ بَيْنِ", "mim baini", IQLAB),
            ), nun),
            Lesson(listOf(
                i("م", "Must stop", "Waqaf lazim"), i("لا", "Do not stop", "'Adamul waqf"), i("ج", "May stop or go on", "Waqaf jaiz"),
                i("صلى", "Better to go on", "Washal awla"), i("قلى", "Better to stop", "Waqaf awla"),
                i("∴  ∴", "Stop at one of the two", "Mu'anaqah"),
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
        ))
    }
}
