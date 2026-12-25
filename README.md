<div align="center">

<br/>
<br/>

<img src="docs/logo.png" alt="Ruju icon" width="160" />

# Ruju

### Prayer Times, Ramadan, Quran, Zakat, Qibla & Learning for Android

<br/>

[![Version](https://img.shields.io/badge/version-0.10.0-A8E6B4?style=for-the-badge&labelColor=0d1117)](https://github.com/kitsuneeesan/ruju/raw/main/release/ruju.apk)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white&labelColor=0d1117)](#download)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white&labelColor=0d1117)](#build)
[![Prayer times](https://img.shields.io/badge/prayer%20times-EQuran.id-F2A65A?style=for-the-badge&labelColor=0d1117)](https://equran.id/apidev/shalat)
[![Quran](https://img.shields.io/badge/quran-quran.com-6FA8DC?style=for-the-badge&labelColor=0d1117)](https://api-docs.quran.com)

<br/>

[**Download**](#download) · [**Features**](#features) · [**Usage**](#usage) · [**Build**](#build) · [**Disclaimer**](#disclaimer)

</div>

> [!IMPORTANT]
> Prayer times come from the public [EQuran.id](https://equran.id/apidev/shalat) API for regencies/cities in Indonesia (data: Bimas Islam, Kemenag), saved a year ahead so they work offline. Outside Indonesia they are calculated on the phone with [adhan-kotlin](https://github.com/batoulapps/adhan-kotlin), using the country's usual method. Quran text, transliteration and the translations, Indonesian (Kementerian Agama) and English (Saheeh International), come from [quran.com](https://quran.com), as do the surah names. This project is not affiliated with either.

---

<div align="center">

<img src="docs/home.png" alt="Ruju: Home, the surah list, the mushaf view and a verse being made into a picture to share" width="100%" /><br/>
<sub>Home · Quran · Mushaf view · Share a verse</sub>

<br/>
<br/>

<img src="docs/learn.png" alt="Ruju: Learn, the solar system of Iqro books, the lessons of one book as moons, and a lesson" width="100%" /><br/>
<sub>Learn · Iqro books as planets · Lessons as moons · A lesson</sub>

<br/>
<br/>

<img src="docs/daily.png" alt="Ruju: the fasting record, the zakat calculator, important Islamic days and the prayer guide" width="100%" /><br/>
<sub>Fasting · Zakat · Important days · How to pray</sub>

<br/>
<br/>

<img src="docs/widgets.png" alt="Prayer times widgets (4x2, 4x1, 2x3, 2x2, 2x1) in dark and light mode" width="100%" />

<h1><a id="features"></a>Features</h1>

<table>
  <tr>
    <td width="50%" valign="top">

#### Prayer Times
- **One widget, every size.** It rearranges itself as you resize it: a 2x1 glance, a 4x1 row, a 2x2 or 2x3 list, an analog clock at 3x2 and the full card at 4x2.
- **Analog clock at 3x2.** The five prayers sit on the dial at their hours, so you can watch the hour hand reach the next one. Beside it: the prayer in focus, its time and the countdown.
- **Focus on the prayer happening now.** The running prayer is highlighted with time left until its end. Fajr ends at sunrise, Isha at the next Fajr.
- **Deadline bar** that shifts from the accent colour to amber to red as the prayer's time runs out.
- **Next prayer at a glance** in the schedule list.
- **Tap to refresh.** Tapping reloads the schedule and re-detects your location without opening anything.
- **Prayer Orbit:** a widget with the day drawn as a wave, the sun above the horizon and the moon below it, over the five times.
- **Lock screen (Samsung One UI).** A 2x1 prayer widget you can add to the lock screen.

#### Ramadan
- **Imsak and iftar on the widget.** In Ramadan the 4x2 and 2x3 prayer widgets add a line with the time and countdown to imsak (while you may still eat) or to iftar (while you fast). From the evening before the first fast it counts down to the first imsak.
- **Imsak reminder** with its own sound, only on Ramadan days.
- **Hijri date** (Umm al-Qura) on Home, which you can shift by a day either way to match your local moon sighting.
- **Imsakiyah.** The month's imsak, Fajr, Maghrib and Isha in one table, with today highlighted.
- **Fasting record and qadha.** Record each day of Ramadan (fasted, or not fasted and whether it needs making up, with an optional reason), add days owed from earlier Ramadans, and tick off each fast made up; what is left is worked out per Ramadan, oldest first. A day with no answer is just "not recorded" and counts for nothing, and Ruju never decides what is owed. The Ramadan period can be corrected (29 or 30 days, a day earlier or later), the Imsakiyah table shows your record per day, and a recap after Ramadan lets you go through the days not yet decided. Gentle, optional reminders: each evening of Ramadan for days not recorded yet, and 30 and 7 days before the next Ramadan while days are left to make up. Notifications say nothing personal on the lock screen, and all of it stays on the phone.

#### Adhan
- **A reminder for each prayer you switch on,** right on time, like an alarm clock.
- **The full adhan at alarm volume** with a Stop button on the notification; Fajr has its own recording. The APK includes the recordings; this repository's source does not, so a build of your own shows the notification only until you add them. See [Build](#build) to add your own.

#### Daily Prayer
- **Tick off each prayer** on Home once its time has started, from the row of five times or the button on the main card.
- **A reminder at every prayer,** apart from the adhan, with a **Prayed** button that ticks it. Until it's ticked it comes again, up to three times spread over the prayer's time (the last half an hour before it ends; Isha until midnight). Set how many in Settings.
- **Prayer streak:** the days in a row with all five prayers ticked, kept apart from the learning streak.
- **Qibla compass.** It opens with a figure-8 calibration that shows the compass accuracy live, while it finds where you are. Then it shows the bearing from north and buzzes once when you face the Kaaba. The location stays on the phone.
- **Important Islamic days** on a Home card and in a full list: the yearly days, the recurring sunnah fasts, Fridays and the last ten nights of Ramadan, each with a short note.

#### Zakat Calculator
- **Three sums in plain words:** *Fitrah* per person at the end of Ramadan (rice or money), *Salary* for this month's income, and *Savings* for money, gold, silver, shares and a business's current assets less its short-term debts. Each says in a sentence what it is, and the answer follows as you type.
- **Figures you can see and change.** The fitr amount and the income nisab start at BAZNAS's for 2026, with a warning once the year is over; the wealth nisab is 85 grams of gold at the price you type. The amounts you own or earn are never saved.

#### How to Pray
- **Wudhu and the five daily prayers, step by step:** the posture, the Arabic, its transliteration and meaning for every step.
- **Dzikir after prayer:** istighfar, Ayat al-Kursi, tasbih, tahmid and takbir 33 times each, the last three surahs and a closing du'a.

    </td>
    <td width="50%" valign="top">

#### Quran Reader
- **All 114 surahs in the app,** with search, a "continue reading" card and a ✓ on every surah saved offline. Each is Arabic, transliteration and translation, with larger or smaller Arabic text and a bismillah header.
- **Or as a mushaf:** flowing, justified Arabic with ornamental verse marks. Tap a verse for its transliteration, meaning, audio and bookmark.
- **Bookmarks, go to verse, and search** by surah name, by number (`2:255`) or by the words of a verse.
- **Share a verse as a picture:** one verse or several, on a colour, a picture or your own photo, with a choice of text colour, size and font.
- **Translation in Indonesian or English.** Kementerian Agama or Saheeh International, following the app's language unless you pick one in Settings. The same choice sets the meanings of surah names and of the prayer guide and dzikir.
- **Murottal player.** Play the whole Quran, Juz Amma, a memorisation pack, a range of surahs or one surah (hold it for *Play next* / *Add to queue*). Verse by verse with the basmala before each surah, it keeps playing with the screen off, from the notification, the lock screen and headset buttons: tap ⏮/⏭ for a verse, hold for a surah; repeat, shuffle, a sleep timer. It uses the same downloaded verses as the reader and Juz Amma, fetching the next ones as it plays (optionally over Wi-Fi only). The sleep timer sits at the top of the player. A mini player sits above the tabs and picks up where you stopped.
- **Pick up where you left off.** Your last verse is remembered, and tapping a Quran widget opens the app at that verse.

#### Learn to Read
- **A solar system to travel through.** Each Iqro book is a planet in real-time 3D and its moons are the lessons; Uranus and Neptune hold the surahs of Juz Amma. Swipe to fly to the next planet, slide the moons to pick a lesson and tap it to start, drag the planet to turn it, pinch to zoom. Every lesson comes with a verse, hadith or saying about learning.
- **A simple view for lighter phones.** The same Iqro lessons on one plain page, without the planets or Juz Amma, which keeps its own place in the Learn tab. Ruju picks it by itself on phones with 3 GB of memory or less, suggests it once if the planets stutter, and lets you choose in Settings.
- **A level check** for those who can already read some: up to 15 short questions while the camera flies from planet to planet, ending at the book to start from.
- **The Iqro method, books 1–6.** Single letters with fathah, connected letters, kasrah and dhammah with long vowels, tanwin and sukun, tasydid and alif lam, and finally ikhfa, iqlab and idgham with waqaf signs and the opening letters of surahs.
- **By ear, without Latin letters.** Every one of the 500-odd readings has its recording (an AI voice, made ahead of time and shipped with the app), so lessons and quizzes never spell a sound out in Latin letters: hear it and pick the writing, or see the writing and pick its recording.
- **Read the sound, not the letter name,** the way Iqro is taught. Each lesson runs: swipe the cards → pick the letter → yes/no → drag & drop → a short quiz. Pass the quiz (4 of 5) to finish the lesson; lessons and books open one after another. A quiz taken again asks new syllables of the same kind, so it can't be learnt by heart.
- **Made for beginners.** Iqro 1–4 are generated syllables and words; Iqro 5–6 use real Quran words, hand-picked. Notes and waqaf signs read in Indonesian when the app does.
- **A helper, not a teacher.** Learning to recite the Qur'an must be done with a teacher who listens to you and corrects you; the app is for review between lessons.

#### Quran Reading Target
- **Pick what to read and by when:** the whole Quran (khatam), a range of surahs or one juz, and a number of days from 1 to 365 (presets for a week, a month, three months and a year). Ruju works out how many surahs a day that comes to.
- **A card on Home** with the range, days left, a progress bar, the pace you need and the surah to read next. It counts by itself as you read in Ruju: a verse counts once it has been on screen long enough to read, so scrolling past doesn't. If the guess is off, or you read a printed mushaf, tap ✓ on a verse to mark it as read up to there; tap the card to see the last verse you read, continue from there, or change the target.
- **A widget in five looks,** not one layout squeezed: a 2x1 percentage, a 4x1 row, a 2x2 stack, a 4x2 card and a large 4x3 panel with three figures (read, per day, days left).
- Juz are matched to whole surahs, not to the exact verse.

#### Juz Amma (memorisation)
- **Al-Fatihah and all 37 surahs of Juz Amma, in five packs** in the suggested order: Al-Fatihah first (it is recited in every rak'ah), then very short, short, medium and long surahs. Every pack is open and shows how many of its surahs you've memorised.
- **Study** verse by verse with the recitation (Mishary Alafasy, downloaded per surah), and hide the text to test yourself.
- **Practise five verses at a time.** In *Continue the verse*, the verse plays as each question opens and a right answer moves straight on; each part starts from the last verse of the one before, and *Continue the whole surah* opens once every part is done. *Complete the word* often hides the rhyme at the end of the verse. *Put in order* cuts each verse by its length, then has you order the verses themselves. Finish a part and its verses join into one passage and are recited in full.
- **Transliteration your way:** always, only after answering, or never. The final quiz never shows it.
- **Recite from memory (setor hafalan).** The verse before is shown and the next one covered: say it, reveal it, and rate yourself fluent, unsure or forgot. A forgotten verse comes again at the end.
- **A ✓ means memorised:** it takes a final quiz sized to the surah (every part and every join between parts) and a recitation with nothing forgotten.
- **Review today (murajaah).** Mistakes are kept per verse, and a surah with its ✓ comes back verse by verse after 1, 3, 7, 14 and 30 days.
- **Guess the surah** from a few short verses (or one long one), recited as the question opens, against surahs of the same pack or opening. Just those verses can be downloaded, without the whole surah.
- The text ships with the app, so it works offline from the first launch.

#### Quran Verse Widget
- **A verse a day,** from Al-Fatihah 1:1 to An-Nas 114:6, then from the start again.
- **Or a random verse:** the *Random Verse* widget picks a new one from anywhere in the Quran every 3 hours, or when you shuffle.
- **Arabic with its transliteration right underneath,** line by line, then the translation.
- **Long verses come in pages.** Tap the verse for the next page. ‹ › switch verses.
- **Share it straight from the home screen:** the share button opens the verse as a picture card over the home screen, ready to send.
- **4x2 and 4x1,** switching layout as you resize.
- **Pick its background:** transparent, glass (blurred like the prayer widgets), one of five pictures, or your own photo.
- **Works offline.** Each surah is saved on the phone after its first download. You can save all 114 at once from the widget settings.

#### Look & Feel
- **A calm night sky.** The app is a quiet dark-blue night palette with pale blue and gold accents and a few twinkling stars behind each screen. Home draws the day's sun path from Fajr to Isha and shows the moon's phase for the Hijri date; Learn turns the Juz Amma pack you are memorising into a constellation. Animations play once as a screen opens and are skipped when the phone's animations are turned off. With the phone in light mode it turns to a soft dawn palette instead. The colours are fixed, not taken from your wallpaper.
- **Home your way:** hold a card below the prayer times to move or resize it.
- **A floating dock** with Home, Quran and Learn, and a mini player above it while the murottal plays. It hides on full-screen pages such as the reader, the compass and the fasting record.
- **Frosted glass, the One UI way.** On Samsung One UI 7+, the launcher blurs the wallpaper behind the widgets, just like its own. Four opacity levels, from see-through to solid. On other launchers it's a tinted glass panel.
- **Light or dark with the system theme.** The widgets follow it too; on Android 12+ their accent follows your wallpaper palette (Material You).
- **Speaks your language.** English, or Indonesian when the phone is set to Indonesian.
- **Set once, for every widget.** Opacity and location live in the app's Settings (the gear on Home), so adding another widget asks nothing. Only the Quran widgets have a background of their own.
- **Automatic location** from the phone, matched to the API's regency/city list, or used to calculate the times when you are abroad. A manual picker is available for Indonesia.

    </td>
  </tr>
</table>

<img src="docs/widget-clock.png" alt="Analog clock widget, 3x2, in dark and light mode" width="100%" /><br/>
<sub>Prayer Times · Analog clock · 3x2</sub>

<br/>
<br/>

<img src="docs/widgets-more.png" alt="Prayer Orbit (4x2, 2x2) and Quran Reading Target (2x2, 4x2, 4x1) widgets in dark and light mode" width="100%" /><br/>
<sub>Prayer Orbit · 4x2, 2x2 &nbsp;|&nbsp; Quran Reading Target · 2x2, 4x2, 4x1</sub>

<br/>
<br/>

<table>
  <tr>
    <td width="50%" align="center" valign="middle">
      <img src="docs/widget-quran-4x2.png" alt="Quran verse widget, 4x2" width="100%" /><br/>
      <sub>Quran Verse · 4x2</sub>
    </td>
    <td width="50%" align="center" valign="middle">
      <img src="docs/widget-quran-4x1.png" alt="Quran verse widget, 4x1" width="100%" /><br/>
      <sub>Quran Verse · Row · 4x1</sub>
    </td>
  </tr>
</table>

</div>

---

<div align="center">

<h1><a id="download"></a>Download</h1>

<a href="https://github.com/kitsuneeesan/ruju/raw/main/release/ruju.apk"><img src="https://cdn.jsdelivr.net/gh/JMcrafter26/badges@main/src/assets/supported/android/cozy.svg" alt="Download for Android" height="55"/></a>

Grab [`release/ruju.apk`](https://github.com/kitsuneeesan/ruju/raw/main/release/ruju.apk) (Android 8.0+).
Sideloading requires enabling "Install unknown apps" for whichever app you open it with.

</div>

---

<div align="center">

<h1><a id="usage"></a>Usage</h1>

</div>

1. Install the APK and open **Ruju**: Home shows today's prayers, Quran and Learn are one tap away.
2. For widgets, long-press the home screen → **Widgets** → **Ruju**, then pick a widget (you can resize it later):

   | Widget | Starts at | Shows |
   |---|---|---|
   | Prayer Times | 4x2 | The running prayer plus the full schedule |
   | Prayer Times · Row | 4x1 | The five times in a row |
   | Next Prayer | 2x2 | The running prayer plus all five times |
   | Prayer Orbit | 4x2 | The sun and moon along the day, with the five times |
   | Quran Verse | 4x2 | Today's verse |
   | Quran Verse · Row | 4x1 | Today's verse, one line at a time |
   | Random Verse | 4x2 | A verse picked at random, new every 3 hours |
   | Quran Reading Target | 4x2 | How much of your target is read, whether you are on schedule, verses to read each day, and a button to the next verse; a ring, a dashed bar or a half circle depending on the size, from 2x1 up to 4x3 |

   Resize a prayer widget to 3x2 for the analog clock, or to 2x3 for the tall list.
3. Open Ruju → the gear on Home, and allow location (or turn off *Automatic location* and pick your province/city). The Quran widgets open a background picker when they are added.

**Lock screen (Samsung):** long-press the lock screen → **Edit** → **Widgets** → **Ruju**.

Optional extras in Settings, for all widgets at once:

| Option | Why |
|---|---|
| **Opacity** | Four levels, like One UI's own: the lower the level, the more of the (blurred) wallpaper shows through. |
| **Adhan notifications** | Switch on the prayers you want a reminder for. *Test adhan* rings one now. |
| **Allow countdown to update every minute** | Grants exact alarms, so the countdown never lags behind the clock. |
| **Follow location while app is closed** | Grants background location, so the widget can follow you while you travel. |
| **Save all surahs offline** | Downloads the whole Quran, so the verse widget never needs a connection. |

---

<div align="center">

<h1><a id="build"></a>Build</h1>

</div>

Requires JDK 17 and the Android SDK (platform 36). The widgets use no libraries; the app screens use Jetpack Compose with Material 3.

```sh
./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Widget layouts are generated from `tools/gen_widgets.py`; edit it and run `python3 tools/gen_widgets.py`.
The Quran widget's preset pictures come from `tools/gen_backgrounds.py` (needs Pillow). The surah list in `assets/surahs.json` comes from `tools/gen_surahs.py`, which reads quran.com's chapters responses saved in `tools/quran_chapters.json` (English) and `tools/quran_chapters_id.json` (Indonesian meanings).
Al-Fatihah and Juz Amma ship in `assets/juzamma/`, generated by `tools/gen_juzamma.py` (`python3 tools/gen_juzamma.py 1 112` regenerates just those surahs); the memorisation packs are `Hafalan.PACKS`.
The solar system is `SolarRenderer.kt` (plain OpenGL ES 3, no library) and `SolarScreen.kt`; `SimpleIqro.kt` is the plain page, for devices without ES 3 or with little memory (`IqroView`). Its maps in `assets/planets` are by [Solar System Scope](https://www.solarsystemscope.com/textures/) ([CC BY 4.0](https://creativecommons.org/licenses/by/4.0/), resized) and, for the moons, [NASA](https://github.com/nasa/NASA-3D-Resources).

The Iqro lessons are in `Iqro.kt` (generators for books 1–4, written-out Quran words for 5–6) and their logic in `Hijaiyah.kt`.
The app's colours and type live in `Theme.kt` (`RujuColors`, the night and dawn schemes, the starfield). The widgets take theirs from `res/values/colors.xml` (light) and `res/values-night/colors.xml` (dark); `values-v31` / `values-night-v31` take the accent from Material You. The design brief and mock-ups are in `docs/design/`. The reading-target widget's layouts are the `w_baca*.xml` files, picked by size in `BacaWidget.kt`.

**Adhan recordings** are not in the repository. For a personal build, put `adhan.mp3` and `adhan_fajr.mp3` in `app/src/main/res/raw/` (gitignored). Without them the adhan is a plain notification.

**Samsung One UI.** Samsung's lock screen only lists widgets that declare Samsung's own attributes (`targetHost`, `widgetSize`, `widgetStyle`); they are declared in `res/values/attrs.xml`. The home-screen widgets declare `widgetStyle="colorful"` and a `widgetSize` as well: together with a see-through root view whose id is `@android:id/background` (see `setPanel` in `PrayerWidget.kt`), that makes One UI Home blur the wallpaper behind them. It also lays them out at the real cell size and clips them to its own shape, so 1-row widgets are always pill-shaped, like Samsung's own.

Debug builds can also follow your recitation in the reader (*Follow me*, on the phone, with `dev.tilawa:tilawa-android`); release builds leave it out. The Iqro recordings are made by `tools/gen_iqro_audio.py` (needs your own `GEMINI_API_KEY`) from `tools/iqro_manifest.json`.

Debug builds include two extra screens:

```sh
adb shell am start -n com.kitsuneeesan.ruju.debug/com.kitsuneeesan.ruju.PreviewActivity                      # every layout
adb shell am start -n com.kitsuneeesan.ruju.debug/com.kitsuneeesan.ruju.ShowcaseActivity --es scene night    # screenshots (night | day | quran; --ez more true: Orbit, target; --ez baca true: every size of the target, with --ez wide true the 3-column ones)
```

---

<div align="center">

<h1><a id="disclaimer"></a>Disclaimer</h1>

</div>

- **Check with your local mosque.** Times are as published by the API. Some regions follow different conventions. The Qibla direction and Hijri dates are calculated and can be off too.
- **Learning aids, not a teacher.** The prayer guide, dzikir, Iqro and Juz Amma are reminders for review. Learn to recite with a teacher.
- **Privacy:** your location is only used to work out your regency/city name, through Android's Geocoder (which may use an online service), and on the phone itself for the Qibla bearing and for prayer times outside Indonesia. The app only sends the province/city name to EQuran.id; the Quran widget and reader only download surahs from quran.com, and recitation audio is fetched only when you tap a download button. A photo picked as the Quran widget's background is copied into the app's own storage and stays on the phone. Full policy: [privacy.html](https://kitsuneeesan.github.io/ruju/privacy.html).
- **APK signing:** the APK is a debug-signed build.
