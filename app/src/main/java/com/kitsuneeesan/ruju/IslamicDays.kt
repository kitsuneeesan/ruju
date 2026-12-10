package com.kitsuneeesan.ruju

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Important days of the Hijri year, from the Hijri date (Umm al-Qura) with the user's day offset. Texts are English and Indonesian. */
object IslamicDays {
    enum class Kind { DAY, FAST, NIGHT }

    /** An annual day: Hijri [month], days [from]..[to] (a single day when equal; the first day is when it starts). */
    class Day(val id: String, val month: Int, val from: Int, val to: Int, val kind: Kind, val title: Bi, val note: Bi)

    /** Something that repeats every week or month, shown without dates. */
    class Recurring(val title: Bi, val kind: Kind, val note: Bi)

    /** One coming (or running) day: its Gregorian [start]..[end]. */
    class Occ(val day: Day, val start: LocalDate, val end: LocalDate)

    private fun bi(en: String, id: String) = Bi(en, id)

    val ANNUAL = listOf(
        Day("muharram", 1, 1, 1, Kind.DAY, bi("Islamic New Year", "Tahun Baru Hijriah"),
            bi("The first day of Muharram, one of the four sacred months. Many Muslims use it to reflect and renew their intentions.",
                "Hari pertama Muharram, salah satu dari empat bulan haram. Banyak muslim memanfaatkannya untuk muhasabah dan memperbarui niat.")),
        Day("ashura", 1, 9, 10, Kind.FAST, bi("Tasu'a and Ashura", "Tasu'a dan Asyura"),
            bi("Fasting on the 10th of Muharram (Ashura) expiates the sins of the previous year, narrated by Muslim. The Prophet ﷺ intended to fast the 9th as well, so fasting both days is recommended.",
                "Puasa tanggal 10 Muharram (Asyura) menghapus dosa setahun sebelumnya, diriwayatkan Muslim. Nabi ﷺ berniat menambah puasa tanggal 9, sehingga dianjurkan berpuasa keduanya.")),
        Day("mawlid", 3, 12, 12, Kind.DAY, bi("Mawlid (the Prophet's birthday)", "Maulid Nabi"),
            bi("Remembered on 12 Rabi' al-Awwal. Many Muslims, especially in Indonesia, mark it with salawat and gatherings; scholars differ on how it should be observed.",
                "Diperingati pada 12 Rabiul Awal. Banyak muslim, terutama di Indonesia, memperingatinya dengan sholawat dan pengajian; ulama berbeda pendapat tentang cara memperingatinya.")),
        Day("isra", 7, 27, 27, Kind.DAY, bi("Isra Mi'raj", "Isra Mi'raj"),
            bi("The night journey from Makkah to Jerusalem and the ascent through the heavens, when the five daily prayers were prescribed (Al-Isra 17:1). The exact date is not agreed upon; 27 Rajab is the common one.",
                "Perjalanan malam dari Makkah ke Baitul Maqdis dan naik ke langit, saat sholat lima waktu diwajibkan (Al-Isra 17:1). Tanggal pastinya tidak disepakati; yang umum dipakai 27 Rajab.")),
        Day("nisfu", 8, 15, 15, Kind.DAY, bi("Nisfu Sha'ban", "Nisfu Sya'ban"),
            bi("The middle of Sha'ban. Many Muslims fast and pray on this night and day; scholars differ on the strength of the reports about it, so treat any extra worship as voluntary.",
                "Pertengahan Sya'ban. Banyak muslim berpuasa dan beribadah pada malam dan harinya; ulama berbeda pendapat tentang kekuatan riwayatnya, jadi anggap ibadah tambahan sebagai sunnah sukarela.")),
        Day("ramadan", 9, 1, 1, Kind.DAY, bi("First day of Ramadan", "1 Ramadan"),
            bi("The month of fasting begins (Al-Baqarah 183-185). The start is set by moon sighting, so it may differ by a day; see the day correction in Settings.",
                "Bulan puasa dimulai (Al-Baqarah 183-185). Awalnya ditetapkan dengan rukyat sehingga bisa berbeda sehari; lihat koreksi hari di Pengaturan.")),
        Day("nuzul", 9, 17, 17, Kind.DAY, bi("Nuzul al-Quran", "Nuzulul Quran"),
            bi("Remembered as the day the first revelation came to the Prophet ﷺ in the cave of Hira (Al-Alaq 96:1-5). The exact day is not agreed upon.",
                "Diperingati sebagai hari turunnya wahyu pertama kepada Nabi ﷺ di Gua Hira (Al-Alaq 96:1-5). Hari pastinya tidak disepakati.")),
        Day("qadr", 9, 21, 29, Kind.NIGHT, bi("Last ten nights of Ramadan (Laylat al-Qadr)", "Sepuluh malam terakhir Ramadan (Lailatul Qadar)"),
            bi("Seek Laylat al-Qadr, better than a thousand months (Al-Qadr 97:3), especially on the odd nights 21, 23, 25, 27 and 29 (Bukhari). Each night begins at Maghrib of the day before.",
                "Carilah Lailatul Qadar, lebih baik dari seribu bulan (Al-Qadr 97:3), terutama pada malam ganjil 21, 23, 25, 27 dan 29 (Bukhari). Setiap malam dimulai sejak Maghrib hari sebelumnya.")),
        Day("eidfitr", 10, 1, 1, Kind.DAY, bi("Eid al-Fitr", "Idul Fitri"),
            bi("The end of Ramadan. Fasting is not allowed on this day. Sunnah: the Eid prayer and takbir; Zakat al-Fitr is paid before the prayer.",
                "Berakhirnya Ramadan. Berpuasa pada hari ini tidak diperbolehkan. Sunnah: sholat Id dan takbir; zakat fitrah ditunaikan sebelum sholat.")),
        Day("shawwal", 10, 2, 7, Kind.FAST, bi("Six days of Shawwal", "Puasa enam hari Syawal"),
            bi("Fasting Ramadan and then six days of Shawwal is like fasting the whole year (Muslim). They can be taken on any days of the month, together or apart; the list shows the earliest start.",
                "Puasa Ramadan lalu enam hari Syawal seperti berpuasa setahun penuh (Muslim). Boleh pada hari apa saja di bulan itu, berurutan atau terpisah; daftar ini menampilkan awal yang paling cepat.")),
        Day("arafah", 12, 9, 9, Kind.FAST, bi("Day of Arafah", "Hari Arafah"),
            bi("For those not on Hajj, fasting this day expiates the sins of the previous and the coming year (Muslim).",
                "Bagi yang tidak sedang berhaji, puasa hari ini menghapus dosa setahun sebelum dan sesudahnya (Muslim).")),
        Day("eidadha", 12, 10, 10, Kind.DAY, bi("Eid al-Adha", "Idul Adha"),
            bi("The Eid prayer and the sacrifice (qurbani), remembering Ibrahim's obedience. The sacrifice may be offered on this day and the three days after.",
                "Sholat Id dan penyembelihan kurban, mengenang ketaatan Nabi Ibrahim. Kurban boleh disembelih pada hari ini dan tiga hari sesudahnya.")),
        Day("tashriq", 12, 11, 13, Kind.DAY, bi("Days of Tashriq", "Hari Tasyrik"),
            bi("Days of eating, drinking and remembering Allah (Muslim); fasting is not allowed on them. Say takbir after the prayers.",
                "Hari makan, minum dan berzikir kepada Allah (Muslim); berpuasa pada hari-hari ini tidak diperbolehkan. Bertakbirlah setelah sholat.")),
    )

    val RECURRING = listOf(
        Recurring(bi("Monday and Thursday fasts", "Puasa Senin dan Kamis"), Kind.FAST,
            bi("Deeds are presented to Allah on Mondays and Thursdays, and the Prophet ﷺ liked to be fasting when his deeds were presented (at-Tirmidhi).",
                "Amal diperlihatkan kepada Allah pada hari Senin dan Kamis, dan Nabi ﷺ suka dalam keadaan berpuasa saat amalnya diperlihatkan (at-Tirmidzi).")),
        Recurring(bi("Ayyam al-Bidh (the white days)", "Ayyamul Bidh (hari-hari putih)"), Kind.FAST,
            bi("Fasting the 13th, 14th and 15th of each Hijri month is recommended (an-Nasa'i, at-Tirmidhi). Not fasted in Ramadan, and the 13th of Dhu al-Hijjah is a day of Tashriq.",
                "Puasa tanggal 13, 14 dan 15 setiap bulan Hijriah dianjurkan (an-Nasa'i, at-Tirmidzi). Tidak berlaku di Ramadan, dan 13 Dzulhijjah adalah hari Tasyrik.")),
        Recurring(bi("Friday (Jumu'ah)", "Hari Jumat"), Kind.DAY,
            bi("The best day of the week. Sunnah: ghusl, going early to the mosque, sending salawat on the Prophet ﷺ, and reading Surah Al-Kahf (reported by al-Hakim and al-Bayhaqi).",
                "Hari terbaik dalam sepekan. Sunnah: mandi, berangkat lebih awal ke masjid, memperbanyak sholawat kepada Nabi ﷺ, dan membaca Surat Al-Kahfi (diriwayatkan al-Hakim dan al-Baihaqi).")),
    )

    /**
     * The annual days that are running or still to come within [horizon] days of [from], soonest first. Each starts on
     * the Hijri date of its first day; a running one (started up to a month ago, still on) is included.
     */
    fun upcoming(from: LocalDate, offset: Int, horizon: Int = 380): List<Occ> {
        val found = ArrayList<Occ>()
        var d = from.minusDays(30)
        val last = from.plusDays(horizon.toLong())
        while (!d.isAfter(last)) {
            val h = Hijri.date(d, offset)
            val m = h.get(java.time.temporal.ChronoField.MONTH_OF_YEAR)
            val day = h.get(java.time.temporal.ChronoField.DAY_OF_MONTH)
            for (a in ANNUAL) if (a.month == m && a.from == day) {
                val end = d.plusDays((a.to - a.from).toLong())
                if (!end.isBefore(from)) found += Occ(a, d, end)
            }
            d = d.plusDays(1)
        }
        // The window can be longer than a Hijri year (354 days): keep only the first time each day comes round.
        return found.sortedBy { it.start }.distinctBy { it.day.id }
    }

    /** Days from [today] until [o] starts; 0 while it is running. */
    fun daysUntil(today: LocalDate, o: Occ) = if (!today.isBefore(o.start)) 0 else ChronoUnit.DAYS.between(today, o.start).toInt()
}
