package com.kitsuneeesan.ruju

import android.content.Context
import java.util.Locale

/** Whether the app is showing Indonesian (the phone's language; Android reports it as "in" or "id"). */
fun appInIndonesian() = Locale.getDefault().language.let { it == "in" || it == "id" }

/** Text in English and Indonesian; [text] picks the phone's language, [tr] the translation setting (for meanings). */
class Bi(val en: String, val id: String) {
    val text get() = if (appInIndonesian()) id else en

    fun tr(c: Context) = if (Quran.lang(c) == Quran.Lang.ID) id else en
}

private fun bi(en: String, id: String) = Bi(en, id)

/** The stick figure drawn beside a step. */
enum class Pose { STAND, RAISE, HEART, DROP, RUKU, ITIDAL, DUA, SUJUD, SIT, SIT_FINGER, SALAM, W_HANDS, W_MOUTH, W_FACE, W_ARMS, W_HEAD, W_FEET, W_ORDER }

/** One step of a guide: what to do ([title], [note]) and what to say ([arabic], [read], [meaning]). */
class PrayStep(val pose: Pose, val title: Bi, val arabic: String = "", val read: String = "", val meaning: Bi? = null, val note: Bi? = null)

/** A group of steps under a heading (a rak'ah, the final sitting, …). */
class Section(val title: Bi, val steps: List<PrayStep>)

class Guide(val title: Bi, val sections: List<Section>)

/**
 * How to perform wudhu and the five daily prayers, following the Shafi'i school (the most common in Indonesia).
 * Quran passages (Al-Fatihah, Al-Ikhlas) are quran.com's Uthmani text; the other recitations are written out by hand.
 */
object Prayer {
    /** Rak'ahs of Fajr, Dhuhr, Asr, Maghrib and Isha. */
    val RAKAHS = intArrayOf(2, 4, 4, 3, 4)

    /** Recited aloud in the first two rak'ahs (Fajr, Maghrib, Isha). */
    fun aloud(prayer: Int) = prayer == 0 || prayer == 3 || prayer == 4

    private val FATIHAH = listOf(
        "بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ", "ٱلْحَمْدُ لِلَّهِ رَبِّ ٱلْعَـٰلَمِينَ", "ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ", "مَـٰلِكِ يَوْمِ ٱلدِّينِ",
        "إِيَّاكَ نَعْبُدُ وَإِيَّاكَ نَسْتَعِينُ", "ٱهْدِنَا ٱلصِّرَٰطَ ٱلْمُسْتَقِيمَ", "صِرَٰطَ ٱلَّذِينَ أَنْعَمْتَ عَلَيْهِمْ غَيْرِ ٱلْمَغْضُوبِ عَلَيْهِمْ وَلَا ٱلضَّآلِّينَ",
    )
    private val IKHLAS = listOf("قُلْ هُوَ ٱللَّهُ أَحَدٌ", "ٱللَّهُ ٱلصَّمَدُ", "لَمْ يَلِدْ وَلَمْ يُولَدْ", "وَلَمْ يَكُن لَّهُۥ كُفُوًا أَحَدٌۢ")

    private val TASYAHUD = "اَلتَّحِيَّاتُ الْمُبَارَكَاتُ الصَّلَوَاتُ الطَّيِّبَاتُ لِلّٰهِ، اَلسَّلَامُ عَلَيْكَ أَيُّهَا النَّبِيُّ وَرَحْمَةُ اللّٰهِ وَبَرَكَاتُهُ، " +
        "اَلسَّلَامُ عَلَيْنَا وَعَلٰى عِبَادِ اللّٰهِ الصَّالِحِيْنَ، أَشْهَدُ أَنْ لَا إِلٰهَ إِلَّا اللّٰهُ، وَأَشْهَدُ أَنَّ مُحَمَّدًا رَسُوْلُ اللّٰهِ"
    private val TASYAHUD_READ = "attahiyyaatul mubaarakaatush shalawaatuth thayyibaatu lillaah. Assalaamu 'alaika ayyuhan nabiyyu wa rahmatullaahi wa barakaatuh. " +
        "Assalaamu 'alainaa wa 'alaa 'ibaadillaahish shaalihiin. Asyhadu al laa ilaaha illallaah, wa asyhadu anna muhammadar rasuulullaah"
    private val TASYAHUD_MEANING = bi(
        "All greetings, blessings, prayers and good things belong to Allah. Peace be upon you, O Prophet, and the mercy of Allah and His blessings. " +
            "Peace be upon us and upon the righteous servants of Allah. I bear witness that there is no god but Allah, and I bear witness that Muhammad is the Messenger of Allah.",
        "Segala penghormatan, keberkahan, doa dan kebaikan hanya milik Allah. Salam sejahtera atasmu, wahai Nabi, begitu pula rahmat Allah dan berkah-Nya. " +
            "Salam sejahtera atas kami dan atas hamba-hamba Allah yang saleh. Aku bersaksi bahwa tidak ada tuhan selain Allah, dan aku bersaksi bahwa Muhammad adalah utusan Allah.",
    )

    /** Everything said before standing up for the rak'ah that follows the first sitting, or before the closing salam. */
    val WUDHU: Guide = Guide(
        bi("Wudhu", "Wudhu"),
        listOf(Section(bi("Steps", "Langkah"), listOf(
            PrayStep(Pose.HEART, bi("Intention (niat)", "Niat"), "نَوَيْتُ الْوُضُوْءَ لِرَفْعِ الْحَدَثِ الْأَصْغَرِ فَرْضًا لِلّٰهِ تَعَالَى",
                "nawaitul wudhuu-a li raf'il hadatsil ashghari fardhan lillaahi ta'aalaa",
                bi("I intend to perform wudhu to remove minor impurity, as an obligation for Allah Ta'ala.", "Aku berniat berwudhu untuk menghilangkan hadas kecil, fardhu karena Allah Ta'ala."),
                bi("The intention is in the heart; saying it aloud helps. It is an obligation (fard) at the moment you first wash the face.",
                    "Niat ada di dalam hati; melafalkannya membantu. Niat wajib (fardhu) saat pertama membasuh wajah.")),
            PrayStep(Pose.HEART, bi("Begin with Bismillah", "Mulai dengan Bismillah"), "بِسْمِ اللّٰهِ", "bismillaah", bi("In the name of Allah.", "Dengan nama Allah."), bi("Sunnah.", "Sunnah.")),
            PrayStep(Pose.W_HANDS, bi("Wash both hands", "Basuh kedua telapak tangan"),
                note = bi("Up to the wrists, three times (sunnah).", "Sampai pergelangan, tiga kali (sunnah).")),
            PrayStep(Pose.W_MOUTH, bi("Rinse mouth and nose", "Berkumur dan membersihkan hidung"),
                note = bi("Rinse the mouth three times, then sniff water into the nose and blow it out, three times (sunnah).",
                    "Berkumur tiga kali, lalu menghirup air ke hidung dan mengeluarkannya, tiga kali (sunnah).")),
            PrayStep(Pose.W_FACE, bi("Wash the face", "Basuh wajah"),
                note = bi("From the hairline to the chin and from ear to ear, three times. Make the intention in your heart with the first wash (fard).",
                    "Dari batas rambut sampai dagu dan dari telinga ke telinga, tiga kali. Berniat di hati pada basuhan pertama (fardhu).")),
            PrayStep(Pose.W_ARMS, bi("Wash the arms", "Basuh kedua tangan"),
                note = bi("Right, then left, up to and including the elbows, three times (fard).", "Kanan lalu kiri, sampai siku (termasuk siku), tiga kali (fardhu).")),
            PrayStep(Pose.W_HEAD, bi("Wipe the head", "Usap kepala"),
                note = bi("Wipe at least part of the head with wet hands (fard). The sunnah is to wipe the whole head, once, then the ears.",
                    "Usap sebagian kepala dengan tangan basah (fardhu). Sunnahnya mengusap seluruh kepala, sekali, lalu kedua telinga.")),
            PrayStep(Pose.W_FEET, bi("Wash the feet", "Basuh kedua kaki"),
                note = bi("Right, then left, up to and including the ankles, three times; rub between the toes (fard).",
                    "Kanan lalu kiri, sampai mata kaki (termasuk mata kaki), tiga kali; sela-sela jari digosok (fardhu).")),
            PrayStep(Pose.W_ORDER, bi("In order", "Berurutan (tertib)"),
                note = bi("Do the steps in the order above, one after another without a long pause (fard).", "Lakukan langkah-langkah di atas berurutan tanpa jeda lama (fardhu).")),
            PrayStep(Pose.DUA, bi("Du'a after wudhu", "Doa setelah wudhu"),
                "أَشْهَدُ أَنْ لَا إِلٰهَ إِلَّا اللّٰهُ وَحْدَهُ لَا شَرِيْكَ لَهُ، وَأَشْهَدُ أَنَّ مُحَمَّدًا عَبْدُهُ وَرَسُوْلُهُ. اَللّٰهُمَّ اجْعَلْنِيْ مِنَ التَّوَّابِيْنَ وَاجْعَلْنِيْ مِنَ الْمُتَطَهِّرِيْنَ",
                "asyhadu al laa ilaaha illallaahu wahdahu laa syariika lah, wa asyhadu anna muhammadan 'abduhu wa rasuuluh. Allaahummaj'alnii minat tawwaabiina waj'alnii minal mutathahhiriin",
                bi("I bear witness that there is no god but Allah alone, with no partner, and I bear witness that Muhammad is His servant and Messenger. O Allah, make me among those who repent and among those who purify themselves.",
                    "Aku bersaksi bahwa tidak ada tuhan selain Allah semata, tidak ada sekutu bagi-Nya, dan aku bersaksi bahwa Muhammad adalah hamba dan utusan-Nya. Ya Allah, jadikan aku termasuk orang yang bertobat dan orang yang menyucikan diri."),
                bi("Face the qiblah and raise the hands while saying it.", "Menghadap kiblat dan mengangkat tangan saat membacanya.")),
        ))),
    )

    private class Spec(val name: Bi, val ar: String, val read: String, val count: String, val countRead: String)

    private val SPECS = listOf(
        Spec(bi("Fajr", "Subuh"), "الصُّبْحِ", "fardhash shubhi", "رَكْعَتَيْنِ", "rak'ataini"),
        Spec(bi("Dhuhr", "Dzuhur"), "الظُّهْرِ", "fardhazh zhuhri", "أَرْبَعَ رَكَعَاتٍ", "arba'a raka'aatin"),
        Spec(bi("Asr", "Ashar"), "الْعَصْرِ", "fardhal 'ashri", "أَرْبَعَ رَكَعَاتٍ", "arba'a raka'aatin"),
        Spec(bi("Maghrib", "Maghrib"), "الْمَغْرِبِ", "fardhal maghribi", "ثَلَاثَ رَكَعَاتٍ", "tsalaatsa raka'aatin"),
        Spec(bi("Isha", "Isya"), "الْعِشَاءِ", "fardhal 'isyaa-i", "أَرْبَعَ رَكَعَاتٍ", "arba'a raka'aatin"),
    )

    private fun recitation(prayer: Int, rakah: Int) = when {
        rakah > 2 -> bi("Silent: recite it quietly.", "Dibaca pelan (sirr).")
        aloud(prayer) -> bi("Recite aloud (imam); a follower recites quietly.", "Dibaca keras (jahr) oleh imam; makmum membaca pelan.")
        else -> bi("Recite quietly.", "Dibaca pelan (sirr).")
    }

    private fun fatihah(prayer: Int, rakah: Int) = PrayStep(Pose.HEART, bi("Al-Fatihah", "Al-Fatihah"), FATIHAH.joinToString("\n"),
        "bismillaahir rahmaanir rahiim\nalhamdu lillaahi rabbil 'aalamiin\nar rahmaanir rahiim\nmaaliki yaumid diin\niyyaaka na'budu wa iyyaaka nasta'iin\nihdinash shiraathal mustaqiim\n" +
            "shiraathal ladziina an'amta 'alaihim ghairil maghdhuubi 'alaihim wa lad dhaalliin",
        bi("In the name of Allah, the Most Gracious, the Most Merciful.\nAll praise is for Allah, Lord of the worlds,\nthe Most Gracious, the Most Merciful,\nMaster of the Day of Judgment.\nYou alone we worship and You alone we ask for help.\nGuide us to the straight path,\nthe path of those You have blessed, not of those who earned anger nor of those who went astray.",
            "Dengan nama Allah Yang Maha Pengasih, Maha Penyayang.\nSegala puji bagi Allah, Tuhan semesta alam,\nYang Maha Pengasih, Maha Penyayang,\nPemilik hari pembalasan.\nHanya kepada-Mu kami menyembah dan hanya kepada-Mu kami memohon pertolongan.\nTunjukilah kami jalan yang lurus,\n(yaitu) jalan orang-orang yang telah Engkau beri nikmat, bukan (jalan) mereka yang dimurkai, dan bukan (pula jalan) mereka yang sesat."),
        bi("Obligatory in every rak'ah, with the Bismillah as its first verse (Shafi'i). ", "Wajib di setiap rakaat, dengan Bismillah sebagai ayat pertama (mazhab Syafi'i). ").let { Bi(it.en + recitation(prayer, rakah).en, it.id + recitation(prayer, rakah).id) })

    private fun surah(prayer: Int) = PrayStep(Pose.HEART, bi("A short surah", "Surah pendek"), IKHLAS.joinToString("\n"),
        "qul huwallaahu ahad\nallaahush shamad\nlam yalid wa lam yuulad\nwa lam yakul lahuu kufuwan ahad",
        bi("Say: He is Allah, the One.\nAllah, the Eternal Refuge.\nHe neither begets nor is born,\nnor is there anyone equal to Him.",
            "Katakanlah (Muhammad), Dialah Allah, Yang Maha Esa.\nAllah tempat meminta segala sesuatu.\n(Allah) tidak beranak dan tidak pula diperanakkan,\ndan tidak ada sesuatu yang setara dengan Dia."),
        bi("Sunnah in the first two rak'ahs, after Al-Fatihah. Any surah or verses will do; Al-Ikhlas is shown here. ", "Sunnah di dua rakaat pertama, setelah Al-Fatihah. Boleh surah atau ayat apa saja; di sini ditampilkan Al-Ikhlas. ")
            .let { Bi(it.en + recitation(prayer, 1).en, it.id + recitation(prayer, 1).id) })

    private val RUKU = PrayStep(Pose.RUKU, bi("Ruku' (bowing)", "Rukuk"), "سُبْحَانَ رَبِّيَ الْعَظِيْمِ وَبِحَمْدِهِ", "subhaana rabbiyal 'azhiimi wa bihamdih",
        bi("Glory be to my Lord, the Almighty, and praise be to Him.", "Maha Suci Tuhanku Yang Maha Agung, dan dengan memuji-Nya."),
        bi("Say Allahu akbar while bowing. Hands on the knees, back flat, head level with the back. Stay still (tuma'ninah) and say the tasbih three times.",
            "Ucapkan Allahu akbar sambil membungkuk. Kedua tangan di lutut, punggung rata, kepala sejajar punggung. Tenang (tuma'ninah), baca tasbih tiga kali."))

    private val ITIDAL = PrayStep(Pose.ITIDAL, bi("I'tidal (standing up)", "I'tidal (bangun dari rukuk)"),
        "سَمِعَ اللّٰهُ لِمَنْ حَمِدَهُ\nرَبَّنَا لَكَ الْحَمْدُ مِلْءَ السَّمٰوَاتِ وَمِلْءَ الْأَرْضِ وَمِلْءَ مَا شِئْتَ مِنْ شَيْءٍ بَعْدُ",
        "sami'allaahu liman hamidah\nrabbanaa lakal hamdu mil'as samaawaati wa mil'al ardhi wa mil'a maa syi'ta min syai-in ba'du",
        bi("Allah hears the one who praises Him.\nOur Lord, all praise is Yours, filling the heavens, filling the earth and filling whatever You will beyond that.",
            "Allah mendengar orang yang memuji-Nya.\nWahai Tuhan kami, bagi-Mu segala puji, sepenuh langit, sepenuh bumi dan sepenuh apa saja yang Engkau kehendaki sesudahnya."),
        bi("Rise saying the first line, hands raised to the shoulders. Stand upright and still, then say the second line.",
            "Bangun sambil membaca kalimat pertama, kedua tangan diangkat setinggi bahu. Berdiri tegak dan tenang, lalu baca kalimat kedua."))

    private val QUNUT = PrayStep(Pose.DUA, bi("Qunut (Fajr only)", "Qunut (khusus Subuh)"),
        "اَللّٰهُمَّ اهْدِنِيْ فِيْمَنْ هَدَيْتَ، وَعَافِنِيْ فِيْمَنْ عَافَيْتَ، وَتَوَلَّنِيْ فِيْمَنْ تَوَلَّيْتَ، وَبَارِكْ لِيْ فِيْمَا أَعْطَيْتَ، وَقِنِيْ شَرَّ مَا قَضَيْتَ، " +
            "فَإِنَّكَ تَقْضِيْ وَلَا يُقْضٰى عَلَيْكَ، وَإِنَّهُ لَا يَذِلُّ مَنْ وَالَيْتَ، تَبَارَكْتَ رَبَّنَا وَتَعَالَيْتَ، فَلَكَ الْحَمْدُ عَلٰى مَا قَضَيْتَ، " +
            "أَسْتَغْفِرُكَ وَأَتُوْبُ إِلَيْكَ، وَصَلَّى اللّٰهُ عَلٰى سَيِّدِنَا مُحَمَّدٍ النَّبِيِّ الْأُمِّيِّ وَعَلٰى آلِهِ وَصَحْبِهِ وَسَلَّمَ",
        "allaahummah dinii fiiman hadait, wa 'aafinii fiiman 'aafait, wa tawallanii fiiman tawallait, wa baarik lii fiimaa a'thait, wa qinii syarra maa qadhait, " +
            "fa innaka taqdhii wa laa yuqdhaa 'alaik, wa innahu laa yadzillu man waalait, tabaarakta rabbanaa wa ta'aalait, falakal hamdu 'alaa maa qadhait, " +
            "astaghfiruka wa atuubu ilaik, wa shallallaahu 'alaa sayyidinaa muhammadin nabiyyil ummiyyi wa 'alaa aalihii wa shahbihii wa sallam",
        bi("O Allah, guide me among those You have guided, grant me well-being among those You have granted well-being, take me into Your care among those You have cared for, bless me in what You have given, and protect me from the evil of what You have decreed. " +
            "You decree and none decrees over You. None You befriend is ever humiliated. Blessed are You, our Lord, and Exalted. To You is the praise for what You have decreed. " +
            "I seek Your forgiveness and turn to You in repentance. May Allah send blessings and peace upon our master Muhammad, the unlettered Prophet, and upon his family and companions.",
            "Ya Allah, tunjukilah aku bersama orang-orang yang telah Engkau tunjuki, berilah aku kesehatan bersama orang-orang yang telah Engkau beri kesehatan, pimpinlah aku bersama orang-orang yang telah Engkau pimpin, " +
                "berkahilah apa yang Engkau berikan kepadaku, dan lindungilah aku dari keburukan yang Engkau tetapkan. Sesungguhnya Engkau yang menetapkan dan tidak ada yang menetapkan atas-Mu. " +
                "Tidak akan hina orang yang Engkau bela. Maha Suci Engkau, wahai Tuhan kami, lagi Maha Tinggi. Bagi-Mu segala puji atas apa yang Engkau tetapkan. " +
                "Aku memohon ampun dan bertobat kepada-Mu. Semoga Allah mencurahkan rahmat dan salam atas junjungan kami Nabi Muhammad, nabi yang ummi, beserta keluarga dan sahabatnya."),
        bi("Sunnah (Shafi'i), in the second rak'ah, after standing up from ruku'. Hands raised with palms up; the follower says \"aamiin\" to the imam's du'a.",
            "Sunnah (mazhab Syafi'i), di rakaat kedua setelah bangun dari rukuk. Kedua tangan diangkat, telapak ke atas; makmum mengucap \"aamiin\" untuk doa imam."))

    private val SUJUD = PrayStep(Pose.SUJUD, bi("Sujud (prostration)", "Sujud"), "سُبْحَانَ رَبِّيَ الْأَعْلٰى وَبِحَمْدِهِ", "subhaana rabbiyal a'laa wa bihamdih",
        bi("Glory be to my Lord, the Most High, and praise be to Him.", "Maha Suci Tuhanku Yang Maha Tinggi, dan dengan memuji-Nya."),
        bi("Say Allahu akbar while going down. Forehead (with the nose), both palms, both knees and the toes of both feet touch the floor. Stay still and say the tasbih three times.",
            "Ucapkan Allahu akbar sambil turun. Dahi (bersama hidung), kedua telapak tangan, kedua lutut dan ujung jari kedua kaki menempel di lantai. Tenang dan baca tasbih tiga kali."))

    private val SIT_BETWEEN = PrayStep(Pose.SIT, bi("Sitting between the two sujud", "Duduk di antara dua sujud"),
        "رَبِّ اغْفِرْ لِيْ وَارْحَمْنِيْ وَاجْبُرْنِيْ وَارْفَعْنِيْ وَارْزُقْنِيْ وَاهْدِنِيْ وَعَافِنِيْ وَاعْفُ عَنِّيْ",
        "rabbighfir lii warhamnii wajburnii warfa'nii warzuqnii wahdinii wa 'aafinii wa'fu 'annii",
        bi("My Lord, forgive me, have mercy on me, mend me, raise me, provide for me, guide me, grant me well-being and pardon me.",
            "Ya Tuhanku, ampunilah aku, rahmatilah aku, cukupkanlah kekuranganku, angkatlah derajatku, berilah aku rezeki, tunjukilah aku, sehatkanlah aku dan maafkanlah aku."),
        bi("Say Allahu akbar and sit up, sitting on the left foot with the right foot upright (iftirasy).",
            "Ucapkan Allahu akbar dan duduk, duduk di atas kaki kiri dengan kaki kanan ditegakkan (iftirasy)."))

    private val SUJUD_AGAIN = PrayStep(Pose.SUJUD, bi("Second sujud", "Sujud kedua"),
        note = bi("Say Allahu akbar and prostrate again, exactly as before.", "Ucapkan Allahu akbar dan sujud lagi seperti sebelumnya."))

    private fun sit(awal: Boolean) = if (awal) PrayStep(Pose.SIT_FINGER, bi("First tashahhud", "Tasyahud awal"), TASYAHUD + "، اَللّٰهُمَّ صَلِّ عَلٰى سَيِّدِنَا مُحَمَّدٍ",
        "$TASYAHUD_READ. Allaahumma shalli 'alaa sayyidinaa muhammad", TASYAHUD_MEANING.let { Bi(it.en + " O Allah, send blessings upon our master Muhammad.", it.id + " Ya Allah, limpahkan rahmat atas junjungan kami Nabi Muhammad.") },
        bi("Sit with the left foot flat and the right foot upright (iftirasy), hands on the thighs. Raise the right index finger at \"illallaah\".",
            "Duduk iftirasy: kaki kiri datar, kaki kanan tegak, kedua tangan di atas paha. Angkat jari telunjuk kanan saat \"illallaah\"."))
    else PrayStep(Pose.SIT_FINGER, bi("Final tashahhud", "Tasyahud akhir"),
        TASYAHUD + "\nاَللّٰهُمَّ صَلِّ عَلٰى سَيِّدِنَا مُحَمَّدٍ وَعَلٰى آلِ سَيِّدِنَا مُحَمَّدٍ، كَمَا صَلَّيْتَ عَلٰى سَيِّدِنَا إِبْرَاهِيْمَ وَعَلٰى آلِ سَيِّدِنَا إِبْرَاهِيْمَ، " +
            "وَبَارِكْ عَلٰى سَيِّدِنَا مُحَمَّدٍ وَعَلٰى آلِ سَيِّدِنَا مُحَمَّدٍ، كَمَا بَارَكْتَ عَلٰى سَيِّدِنَا إِبْرَاهِيْمَ وَعَلٰى آلِ سَيِّدِنَا إِبْرَاهِيْمَ، فِي الْعَالَمِيْنَ إِنَّكَ حَمِيْدٌ مَجِيْدٌ",
        "$TASYAHUD_READ.\nAllaahumma shalli 'alaa sayyidinaa muhammadin wa 'alaa aali sayyidinaa muhammad, kamaa shallaita 'alaa sayyidinaa ibraahiima wa 'alaa aali sayyidinaa ibraahiim, " +
            "wa baarik 'alaa sayyidinaa muhammadin wa 'alaa aali sayyidinaa muhammad, kamaa baarakta 'alaa sayyidinaa ibraahiima wa 'alaa aali sayyidinaa ibraahiim, fil 'aalamiina innaka hamiidum majiid",
        TASYAHUD_MEANING.let {
            Bi(it.en + "\nO Allah, send blessings upon Muhammad and the family of Muhammad, as You sent blessings upon Ibrahim and the family of Ibrahim, and bless Muhammad and the family of Muhammad, as You blessed Ibrahim and the family of Ibrahim, in all the worlds. You are indeed Praiseworthy and Glorious.",
                it.id + "\nYa Allah, limpahkan rahmat atas Nabi Muhammad dan keluarganya, sebagaimana Engkau melimpahkan rahmat atas Nabi Ibrahim dan keluarganya, dan berkahilah Nabi Muhammad dan keluarganya, sebagaimana Engkau memberkahi Nabi Ibrahim dan keluarganya, di seluruh alam. Sesungguhnya Engkau Maha Terpuji lagi Maha Mulia.")
        },
        bi("Sit with the left foot tucked under the right shin and the hips on the floor, right foot upright (tawarruk). Raise the right index finger at \"illallaah\".",
            "Duduk tawarruk: kaki kiri dimasukkan ke bawah betis kanan, pinggul menyentuh lantai, kaki kanan tegak. Angkat jari telunjuk kanan saat \"illallaah\"."))

    private val SALAM = PrayStep(Pose.SALAM, bi("Salam", "Salam"), "اَلسَّلَامُ عَلَيْكُمْ وَرَحْمَةُ اللّٰهِ", "assalaamu 'alaikum wa rahmatullaah",
        bi("Peace and the mercy of Allah be upon you.", "Semoga keselamatan dan rahmat Allah tercurah atas kalian."),
        bi("Turn the head to the right and say it, then turn to the left and say it again. The prayer is finished.",
            "Menoleh ke kanan sambil membaca, lalu menoleh ke kiri dan membaca lagi. Sholat selesai."))

    private val AFTER = PrayStep(Pose.SIT, bi("After the prayer", "Setelah sholat"),
        "أَسْتَغْفِرُ اللّٰهَ ×3\nسُبْحَانَ اللّٰهِ ×33\nاَلْحَمْدُ لِلّٰهِ ×33\nاَللّٰهُ أَكْبَرُ ×33",
        "astaghfirullaah ×3\nsubhaanallaah ×33\nalhamdulillaah ×33\nallaahu akbar ×33",
        bi("I seek forgiveness from Allah.\nGlory be to Allah.\nAll praise is for Allah.\nAllah is the Greatest.", "Aku memohon ampun kepada Allah.\nMaha Suci Allah.\nSegala puji bagi Allah.\nAllah Maha Besar."),
        bi("Optional (sunnah): remembrance and a du'a of your own. The full sequence is in \"Dzikir after prayer\".", "Opsional (sunnah): berzikir dan berdoa. Urutan lengkapnya ada di \"Dzikir setelah sholat\"."))

    private fun stand(rakah: Int, raise: Boolean) = PrayStep(if (raise) Pose.RAISE else Pose.HEART,
        bi(if (raise) "Stand up for rak'ah $rakah" else "Stand up for rak'ah $rakah", "Berdiri untuk rakaat ke-$rakah"),
        "اَللّٰهُ أَكْبَرُ", "Allaahu akbar", bi("Allah is the Greatest.", "Allah Maha Besar."),
        bi(if (raise) "Say it while standing, hands raised to the shoulders, then fold the hands on the chest as before." else "Say it while standing up, then fold the hands on the chest as before.",
            if (raise) "Ucapkan sambil berdiri dengan mengangkat kedua tangan setinggi bahu, lalu sedekapkan tangan seperti semula." else "Ucapkan sambil berdiri, lalu sedekapkan tangan seperti semula."))

    /** Dzikir after the obligatory prayer. Quran passages are quran.com's text (Uthmani, transliteration, Kemenag translation); the rest is written by hand. */
    val DZIKIR: Guide = Guide(
        bi("Dzikir after prayer", "Dzikir setelah sholat"),
        listOf(
            Section(bi("Seeking forgiveness and peace", "Memohon ampun dan keselamatan"), listOf(
                PrayStep(Pose.SIT, bi("Istighfar, three times", "Istighfar, tiga kali"), "أَسْتَغْفِرُ اللّٰهَ الْعَظِيْمَ", "astaghfirullaahal 'azhiim",
                    bi("I seek forgiveness from Allah, the Almighty.", "Aku memohon ampun kepada Allah Yang Maha Agung."),
                    bi("Say it three times, quietly. Muslim narrates the short form astaghfirullaah three times.", "Baca tiga kali dengan pelan. Hadis Muslim menyebut astaghfirullaah tiga kali.")),
                PrayStep(Pose.SIT, bi("Allaahumma antas salaam", "Allaahumma antas salaam"),
                    "اَللّٰهُمَّ أَنْتَ السَّلَامُ وَمِنْكَ السَّلَامُ تَبَارَكْتَ يَا ذَا الْجَلَالِ وَالْإِكْرَامِ",
                    "allaahumma antas salaam, wa minkas salaam, tabaarakta yaa dzal jalaali wal ikraam",
                    bi("O Allah, You are Peace and from You comes peace. Blessed are You, O Possessor of majesty and honour.",
                        "Ya Allah, Engkaulah Yang Maha Sejahtera dan dari-Mu datang kesejahteraan. Maha Berkah Engkau, wahai Pemilik keagungan dan kemuliaan."),
                    bi("Narrated by Muslim.", "Diriwayatkan oleh Muslim.")),
            )),
            Section(bi("Tahlil and protection", "Tahlil dan perlindungan"), listOf(
                PrayStep(Pose.SIT, bi("Tahlil", "Tahlil"),
                    "لَا إِلٰهَ إِلَّا اللّٰهُ وَحْدَهُ لَا شَرِيْكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ، يُحْيِيْ وَيُمِيْتُ، وَهُوَ عَلٰى كُلِّ شَيْءٍ قَدِيْرٌ",
                    "laa ilaaha illallaahu wahdahu laa syariika lah, lahul mulku wa lahul hamdu, yuhyii wa yumiitu, wa huwa 'alaa kulli syai-in qadiir",
                    bi("There is no god but Allah alone, with no partner. His is the dominion and His is the praise. He gives life and causes death, and He has power over all things.",
                        "Tidak ada tuhan selain Allah semata, tiada sekutu bagi-Nya. Milik-Nya kerajaan dan milik-Nya segala puji. Dia menghidupkan dan mematikan, dan Dia Mahakuasa atas segala sesuatu."),
                    bi("Many Shafi'is read it ten times after Fajr and Maghrib, and otherwise as many times as they like.", "Banyak ulama Syafi'iyah membacanya sepuluh kali setelah Subuh dan Maghrib, selain itu sebanyak yang dikehendaki.")),
                PrayStep(Pose.SIT, bi("Seeking protection from the Fire", "Memohon perlindungan dari neraka"),
                    "اَللّٰهُمَّ أَجِرْنِيْ مِنَ النَّارِ", "allaahumma ajirnii minan naar",
                    bi("O Allah, protect me from the Fire.", "Ya Allah, lindungilah aku dari api neraka."),
                    bi("Seven times, after Fajr and Maghrib.", "Tujuh kali, setelah Subuh dan Maghrib.")),
            )),
            Section(bi("Ayat Kursi", "Ayat Kursi"), listOf(
                PrayStep(Pose.SIT, bi("Ayat Kursi (Al-Baqarah 255)", "Ayat Kursi (Al-Baqarah 255)"), "ٱللَّهُ لَآ إِلَـٰهَ إِلَّا هُوَ ٱلْحَىُّ ٱلْقَيُّومُ ۚ لَا تَأْخُذُهُۥ سِنَةٌۭ وَلَا نَوْمٌۭ ۚ لَّهُۥ مَا فِى ٱلسَّمَـٰوَٰتِ وَمَا فِى ٱلْأَرْضِ ۗ مَن ذَا ٱلَّذِى يَشْفَعُ عِندَهُۥٓ إِلَّا بِإِذْنِهِۦ ۚ يَعْلَمُ مَا بَيْنَ أَيْدِيهِمْ وَمَا خَلْفَهُمْ ۖ وَلَا يُحِيطُونَ بِشَىْءٍۢ مِّنْ عِلْمِهِۦٓ إِلَّا بِمَا شَآءَ ۚ وَسِعَ كُرْسِيُّهُ ٱلسَّمَـٰوَٰتِ وَٱلْأَرْضَ ۖ وَلَا يَـُٔودُهُۥ حِفْظُهُمَا ۚ وَهُوَ ٱلْعَلِىُّ ٱلْعَظِيمُ",
                    "al-lahu lā ilāha illā huwa l-ḥayu l-qayūmu lā takhudhuhu sinatun walā nawmun lahu mā fī l-samāwāti wamā fī l-arḍi man dhā alladhī yashfaʿu ʿindahu illā bi-idh'nihi yaʿlamu mā bayna aydīhim wamā khalfahum walā yuḥīṭūna bishayin min ʿil'mihi illā bimā shāa wasiʿa kur'siyyuhu l-samāwāti wal-arḍa walā yaūduhu ḥif'ẓuhumā wahuwa l-ʿaliyu l-ʿaẓīmu", bi("Allah, there is no god but Him, the Ever-Living, the Sustainer of all existence. Neither drowsiness nor sleep overtakes Him. To Him belongs whatever is in the heavens and on the earth. Who can intercede with Him except by His permission? He knows what is before them and what is behind them, and they encompass nothing of His knowledge except what He wills. His Kursi extends over the heavens and the earth, and preserving them does not tire Him. He is the Most High, the Most Great.",
                        "Allah, tidak ada tuhan selain Dia. Yang Mahahidup, Yang terus menerus mengurus (makhluk-Nya), tidak mengantuk dan tidak tidur. Milik-Nya apa yang ada di langit dan apa yang ada di bumi. Tidak ada yang dapat memberi syafaat di sisi-Nya tanpa izin-Nya. Dia mengetahui apa yang dihadapan mereka dan apa yang di belakang mereka, dan mereka tidak mengetahui sesuatu apa pun tentang ilmu-Nya melainkan apa yang Dia kehendaki. Kursi-Nya meliputi langit dan bumi. Dan Dia tidak merasa berat memelihara keduanya, dan Dia Mahatinggi, Mahabesar."),
                    bi("Read once.", "Dibaca sekali.")),
            )),
            Section(bi("Tasbih, tahmid and takbir", "Tasbih, tahmid dan takbir"), listOf(
                PrayStep(Pose.SIT, bi("33 times each", "Masing-masing 33 kali"),
                    "سُبْحَانَ اللّٰهِ ×٣٣\nاَلْحَمْدُ لِلّٰهِ ×٣٣\nاَللّٰهُ أَكْبَرُ ×٣٣",
                    "subhaanallaah ×33\nalhamdulillaah ×33\nallaahu akbar ×33",
                    bi("Glory be to Allah.\nAll praise is for Allah.\nAllah is the Greatest.", "Maha Suci Allah.\nSegala puji bagi Allah.\nAllah Maha Besar."),
                    bi("Say each one 33 times, in this order. Muslim narrates that whoever does this after every prayer has their sins forgiven, even if they are like the foam of the sea.",
                        "Baca masing-masing 33 kali, berurutan. Hadis Muslim: siapa yang melakukannya setiap selesai sholat, dosanya diampuni walau sebanyak buih di lautan.")),
                PrayStep(Pose.SIT, bi("To complete one hundred", "Penyempurna seratus"),
                    "لَا إِلٰهَ إِلَّا اللّٰهُ وَحْدَهُ لَا شَرِيْكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلٰى كُلِّ شَيْءٍ قَدِيْرٌ",
                    "laa ilaaha illallaahu wahdahu laa syariika lah, lahul mulku wa lahul hamdu wa huwa 'alaa kulli syai-in qadiir",
                    bi("There is no god but Allah alone, with no partner. His is the dominion and His is the praise, and He has power over all things.",
                        "Tidak ada tuhan selain Allah semata, tiada sekutu bagi-Nya. Milik-Nya kerajaan dan milik-Nya segala puji, dan Dia Mahakuasa atas segala sesuatu."),
                    bi("The 33 + 33 + 33 make ninety-nine; this makes one hundred (Muslim).", "33 + 33 + 33 menjadi sembilan puluh sembilan; bacaan ini menggenapkannya menjadi seratus (HR. Muslim).")),
            )),
            Section(bi("The three protective surahs", "Tiga surah perlindungan"), listOf(
                PrayStep(Pose.SIT, bi("Al-Ikhlas", "Al-Ikhlas"), IKHLAS.joinToString("\n"),
                    "qul huwallaahu ahad\nallaahush shamad\nlam yalid wa lam yuulad\nwa lam yakul lahuu kufuwan ahad",
                    bi("Say: He is Allah, the One.\nAllah, the Eternal Refuge.\nHe neither begets nor is born,\nnor is there anyone equal to Him.",
                        "Katakanlah (Muhammad), Dialah Allah, Yang Maha Esa.\nAllah tempat meminta segala sesuatu.\n(Allah) tidak beranak dan tidak pula diperanakkan,\ndan tidak ada sesuatu yang setara dengan Dia."),
                    bi("Read once; three times each after Fajr and Maghrib.", "Dibaca sekali; tiga kali setelah Subuh dan Maghrib.")),
                PrayStep(Pose.SIT, bi("Al-Falaq", "Al-Falaq"), "قُلْ أَعُوذُ بِرَبِّ ٱلْفَلَقِ\nمِن شَرِّ مَا خَلَقَ\nوَمِن شَرِّ غَاسِقٍ إِذَا وَقَبَ\nوَمِن شَرِّ ٱلنَّفَّـٰثَـٰتِ فِى ٱلْعُقَدِ\nوَمِن شَرِّ حَاسِدٍ إِذَا حَسَدَ", "qul aʿūdhu birabbi l-falaqi\nmin sharri mā khalaqa\nwamin sharri ghāsiqin idhā waqaba\nwamin sharri l-nafāthāti fī l-ʿuqadi\nwamin sharri ḥāsidin idhā ḥasada",
                    bi("Say: I seek refuge in the Lord of daybreak,\nfrom the evil of what He has created,\nfrom the evil of the darkness when it settles,\nfrom the evil of those who blow on knots,\nand from the evil of an envier when he envies.",
                        "Katakanlah, Aku berlindung kepada Tuhan yang menguasai subuh (fajar),\ndari kejahatan (makhluk yang) Dia ciptakan,\ndan dari kejahatan malam apabila telah gelap gulita,\ndan dari kejahatan (perempuan-perempuan) penyihir yang meniup pada buhul-buhul (talinya),\ndan dari kejahatan orang yang dengki apabila dia dengki."),
                    bi("Read once; three times after Fajr and Maghrib.", "Dibaca sekali; tiga kali setelah Subuh dan Maghrib.")),
                PrayStep(Pose.SIT, bi("An-Nas", "An-Nas"), "قُلْ أَعُوذُ بِرَبِّ ٱلنَّاسِ\nمَلِكِ ٱلنَّاسِ\nإِلَـٰهِ ٱلنَّاسِ\nمِن شَرِّ ٱلْوَسْوَاسِ ٱلْخَنَّاسِ\nٱلَّذِى يُوَسْوِسُ فِى صُدُورِ ٱلنَّاسِ\nمِنَ ٱلْجِنَّةِ وَٱلنَّاسِ", "qul aʿūdhu birabbi l-nāsi\nmaliki l-nāsi\nilāhi l-nāsi\nmin sharri l-waswāsi l-khanāsi\nalladhī yuwaswisu fī ṣudūri l-nāsi\nmina l-jinati wal-nāsi",
                    bi("Say: I seek refuge in the Lord of mankind,\nthe Sovereign of mankind,\nthe God of mankind,\nfrom the evil of the sneaking whisperer,\nwho whispers in the hearts of mankind,\nfrom among the jinn and mankind.",
                        "Katakanlah, Aku berlindung kepada Tuhannya manusia,\nRaja manusia,\nsembahan manusia,\ndari kejahatan (bisikan) setan yang bersembunyi,\nyang membisikkan (kejahatan) ke dalam dada manusia,\ndari (golongan) jin dan manusia."),
                    bi("Read once; three times after Fajr and Maghrib.", "Dibaca sekali; tiga kali setelah Subuh dan Maghrib.")),
            )),
            Section(bi("Closing du'a", "Doa penutup"), listOf(
                PrayStep(Pose.RAISE, bi("Help me to remember You", "Mohon pertolongan untuk berzikir"),
                    "اَللّٰهُمَّ أَعِنِّيْ عَلٰى ذِكْرِكَ وَشُكْرِكَ وَحُسْنِ عِبَادَتِكَ", "allaahumma a'innii 'alaa dzikrika wa syukrika wa husni 'ibaadatik",
                    bi("O Allah, help me to remember You, to thank You and to worship You well.", "Ya Allah, bantulah aku untuk berzikir kepada-Mu, bersyukur kepada-Mu dan beribadah kepada-Mu dengan baik."),
                    bi("Narrated by Abu Dawud and an-Nasa'i.", "Diriwayatkan oleh Abu Dawud dan an-Nasa'i.")),
                PrayStep(Pose.RAISE, bi("Good in this life and the next (Al-Baqarah 201)", "Kebaikan dunia dan akhirat (Al-Baqarah 201)"),
                    "رَبَّنَآ ءَاتِنَا فِى ٱلدُّنْيَا حَسَنَةًۭ وَفِى ٱلْـَٔاخِرَةِ حَسَنَةًۭ وَقِنَا عَذَابَ ٱلنَّارِ", "rabbanā ātinā fī l-dun'yā ḥasanatan wafī l-ākhirati ḥasanatan waqinā ʿadhāba l-nāri",
                    bi("Our Lord, give us good in this world and good in the Hereafter, and protect us from the punishment of the Fire.", "Ya Tuhan kami, berilah kami kebaikan di dunia dan kebaikan di akhirat, dan lindungilah kami dari azab neraka."),
                    bi("Then make your own du'a, and wipe your face with your hands.", "Lalu berdoalah dengan doa sendiri, dan usapkan kedua tangan ke wajah.")),
            )),
        ),
    )

    /** The guides of the list: 0 wudhu, 1 dzikir after prayer, 2..6 the five prayers. */
    fun guide(i: Int): Guide = when (i) { 0 -> WUDHU; 1 -> DZIKIR; else -> salat(i - 2) }

    /** The guide for prayer 0..4 (Fajr … Isha). */
    fun salat(prayer: Int): Guide {
        val s = SPECS[prayer]
        val n = RAKAHS[prayer]
        val niat = PrayStep(Pose.HEART, bi("Intention (niat)", "Niat"), "أُصَلِّيْ فَرْضَ ${s.ar} ${s.count} مُسْتَقْبِلَ الْقِبْلَةِ أَدَاءً لِلّٰهِ تَعَالَى",
            "ushallii ${s.read} ${s.countRead} mustaqbilal qiblati adaa-an lillaahi ta'aalaa",
            bi("I intend to pray the obligatory ${s.name.en} prayer of $n rak'ahs, facing the qiblah, on time, for Allah Ta'ala.",
                "Aku berniat sholat fardhu ${s.name.id} $n rakaat, menghadap kiblat, pada waktunya, karena Allah Ta'ala."),
            bi("The intention is in the heart, made together with the first takbir. As imam add إِمَامًا, as follower add مَأْمُوْمًا before أَدَاءً.",
                "Niat di dalam hati, bersamaan dengan takbir pertama. Sebagai imam tambahkan إِمَامًا, sebagai makmum tambahkan مَأْمُوْمًا sebelum أَدَاءً."))
        val first = listOf(
            PrayStep(Pose.RAISE, bi("Takbiratul ihram", "Takbiratul ihram"), "اَللّٰهُ أَكْبَرُ", "Allaahu akbar", bi("Allah is the Greatest.", "Allah Maha Besar."),
                bi("Raise both hands until the thumbs are level with the earlobes, palms facing the qiblah. Then place the right hand over the left, below the chest and above the navel. Look at the place of prostration.",
                    "Angkat kedua tangan sampai ibu jari sejajar daun telinga, telapak menghadap kiblat. Lalu letakkan tangan kanan di atas tangan kiri, di bawah dada dan di atas pusar. Pandangan ke tempat sujud.")),
            PrayStep(Pose.HEART, bi("Du'a iftitah", "Doa iftitah"),
                "اللهُ اَكْبَرُ كَبِرًا وَالْحَمْدُ لِلهِ كَثِيْرًا وَسُبْحَانَ اللهِ بُكْرَةً وَاَصِيْلًا\nاِنِّى وَجَّهْتُ وَجْهِيَ لِلَّذِيْ فَطَرَ السَّمَاوَاتِ وَالْاَرْضَ حَنِيْفًا مُسْلِمًا وَمَا اَنَا مِنَ الْمُشْرِكِيْنَ\nاِنَّ صَلَاتِيْ وَنُسُكِيْ وَمَحْيَايَ وَمَمَاتِيْ لِلهِ رَبِّ الْعَالَمِيْنَ\nلَا شَرِيْكَ لَهُ وَبِذٰلِكَ اُمِرْتُ وَاَنَا مِنَ الْمُسْلِمِيْنَ",
                "Allaahu akbar kabiiraa walhamdu lillaahi katsiiraa, wa subhaanallaahi bukratan wa ashiilaa.\nInnii wajjahtu wajhiya lilladzii fatharas samaawaati wal ardha haniifan musliman wa maa ana minal musyrikiin.\nInna shalaatii wa nusukii wa mahyaaya wa mamaatii lillaahi rabbil 'aalamiin.\nLaa syariika lahu wa bidzaalika umirtu wa ana minal muslimiin",
                bi("Allah is the Greatest, greatly so; all praise is for Allah, abundantly; glory be to Allah morning and evening.\nI have turned my face to Him who created the heavens and the earth, upright and submitting, and I am not of the polytheists.\nIndeed my prayer, my sacrifice, my life and my death are for Allah, Lord of the worlds.\nHe has no partner. This I have been commanded, and I am among the Muslims.",
                    "Allah Maha Besar dengan sebesar-besarnya, segala puji bagi Allah dengan pujian yang banyak, dan Maha Suci Allah pagi dan petang.\nSesungguhnya aku hadapkan wajahku kepada Zat yang menciptakan langit dan bumi dengan lurus dan berserah diri, dan aku bukan termasuk orang musyrik.\nSesungguhnya sholatku, ibadahku, hidupku dan matiku hanya untuk Allah, Tuhan semesta alam.\nTidak ada sekutu bagi-Nya. Demikianlah aku diperintahkan, dan aku termasuk orang-orang muslim."),
                bi("Sunnah, in the first rak'ah only. Recite it quietly.", "Sunnah, hanya di rakaat pertama. Dibaca pelan.")),
            PrayStep(Pose.HEART, bi("Ta'awwudh", "Ta'awudz"), "أَعُوْذُ بِاللّٰهِ مِنَ الشَّيْطَانِ الرَّجِيْمِ", "a'uudzu billaahi minasy syaithaanir rajiim",
                bi("I seek refuge in Allah from the accursed Satan.", "Aku berlindung kepada Allah dari setan yang terkutuk."), bi("Sunnah. Recite it quietly.", "Sunnah. Dibaca pelan.")),
            fatihah(prayer, 1), surah(prayer), RUKU, ITIDAL, SUJUD, SIT_BETWEEN, SUJUD_AGAIN,
        )
        val second = listOf(
            stand(2, raise = false),
            PrayStep(Pose.HEART, bi("Recite as before", "Baca seperti sebelumnya"),
                note = bi("Al-Fatihah and a short surah as in rak'ah 1; skip the du'a iftitah.", "Al-Fatihah dan surah pendek seperti rakaat 1; tanpa doa iftitah.")),
            PrayStep(Pose.RUKU, bi("Ruku' and i'tidal", "Rukuk dan i'tidal"), note = bi("As in rak'ah 1.", "Seperti rakaat 1.")),
        ) + (if (prayer == 0) listOf(QUNUT) else emptyList()) + listOf(
            PrayStep(Pose.SUJUD, bi("Two sujud and the sitting between", "Dua sujud dan duduk di antaranya"), note = bi("As in rak'ah 1.", "Seperti rakaat 1.")),
        )
        val sections = mutableListOf(
            Section(bi("Before you begin", "Sebelum mulai"), listOf(PrayStep(Pose.STAND, bi("Get ready", "Bersiap"),
                note = bi("Be in wudhu, with clean clothes and place. Cover the aurah and face the qiblah. The prayer time must have started.",
                    "Dalam keadaan berwudhu, pakaian dan tempat bersih. Menutup aurat dan menghadap kiblat. Waktu sholat sudah masuk.")))),
            Section(bi("Rak'ah 1", "Rakaat 1"), listOf(niat) + first),
            Section(bi("Rak'ah 2", "Rakaat 2"), second),
        )
        if (n > 2) {
            sections += Section(bi("First sitting", "Duduk pertama"), listOf(sit(awal = true)))
            val rest = (3..n).map { r ->
                Section(bi("Rak'ah $r", "Rakaat $r"), if (r == 3) listOf(
                    stand(3, raise = true), PrayStep(Pose.HEART, bi("Al-Fatihah only", "Hanya Al-Fatihah"), note = bi("Recite Al-Fatihah quietly, with no surah after it.", "Baca Al-Fatihah dengan pelan, tanpa surah sesudahnya.")),
                    PrayStep(Pose.RUKU, bi("Ruku', i'tidal, two sujud", "Rukuk, i'tidal, dua sujud"), note = bi("As in rak'ah 1.", "Seperti rakaat 1."))
                ) else listOf(
                    stand(4, raise = false), PrayStep(Pose.HEART, bi("As in rak'ah 3", "Seperti rakaat 3"), note = bi("Al-Fatihah only, then ruku', i'tidal and two sujud.", "Hanya Al-Fatihah, lalu rukuk, i'tidal dan dua sujud.")),
                ))
            }
            sections += rest
        }
        sections += Section(bi("Final sitting", "Duduk terakhir"), listOf(sit(awal = false), SALAM))
        sections += Section(bi("Afterwards", "Sesudahnya"), listOf(AFTER))
        return Guide(s.name, sections)
    }
}
