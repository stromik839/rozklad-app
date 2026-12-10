package rozklad.app.o.core

import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.time.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CoreTest {
    private fun res(name: String) = javaClass.classLoader.getResource(name)!!.readText(Charsets.UTF_8)

    private fun keyPair() = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

    private fun signRaw(json: String, kp: java.security.KeyPair): ByteArray {
        val der = Signature.getInstance("SHA256withECDSA").run {
            initSign(kp.private)
            update(json.toByteArray(Charsets.UTF_8))
            sign()
        }
        return Sign.derToRaw(der)
    }

    // ---------- старі коди v9 ----------

    @Test
    fun `code made by the old app is read`() {
        val d = Codes.decode(res("v1.rz1"))
        assertEquals(res("v1.json"), d.json)
        assertFalse(d.signed)
    }

    @Test
    fun `old schedule becomes v2 with weekdays`() {
        val s = readShared(Codes.decode(res("v1.rz1")).json)
        assertEquals(emptyList(), s.errors)
        assertEquals("abc123", s.id)
        assertEquals(3, s.rev)
        assertEquals(WEEKDAYS, s.bells!!.days)
        assertEquals(3, s.bells!!.bells.size)
        val a = s.lessons!!.first { it.name == "7-А" }
        assertEquals(listOf("Математика", "Укр. мова"), a.lessons[1])
        assertEquals(listOf("Фізика", "", "Хімія"), a.lessons[4])
        assertNull(a.lessons[3])   // порожній день не зберігається
        assertEquals(2, s.duty!!.single().day)
        val (sch, err) = toSchedule(s)
        assertEquals(emptyList(), err)
        assertEquals(listOf("Історія"), sch!!.lessonsOf("7-А", 2))
    }

    @Test
    fun `code inside a message is found, case does not matter`() {
        val code = res("v1.rz1")
        val d = Codes.decode("Ось розклад: ${code.lowercase()} — відкрий у застосунку")
        assertEquals(res("v1.json"), d.json)
    }

    @Test
    fun `damaged code is refused with a clear message`() {
        val code = res("v1.rz1")
        val broken = code.substring(0, code.length - 9) + (if (code.last() == 'A') "B" else "A") + code.takeLast(8)
        val e = assertFailsWith<IllegalArgumentException> { Codes.decode(broken.dropLast(3)) }
        assertTrue(e.message == Codes.DAMAGED)
        assertFailsWith<IllegalArgumentException> { Codes.decode("привіт") }
    }

    @Test
    fun `base36 round trip for every tail length`() {
        repeat(200) {
            val b = Random.nextBytes(Random.nextInt(0, 40))
            assertTrue(b.contentEquals(Codes.fromBase36(Codes.toBase36(b))))
        }
    }

    // ---------- підпис автора ----------

    @Test
    fun `signed code verifies and carries the author key`() {
        val kp = keyPair()
        val pub = Sign.rawPublic(kp.public as ECPublicKey)
        val json = shareJson(sample(), SCHEDULE_PARTS.toSet(), authorName = "Автор")
        val code = Codes.encodeSigned(json, signRaw(json, kp), pub)
        assertTrue(code.startsWith("RZ2"))
        val d = Codes.decode(code)
        assertTrue(d.verified)
        assertTrue(pub.contentEquals(d.authorKey))
        assertEquals(json, d.json)
    }

    @Test
    fun `forged signature or other author key is not verified`() {
        val author = keyPair()
        val thief = keyPair()
        val json = shareJson(sample(), SCHEDULE_PARTS.toSet())
        // чужий ключ підставлено замість автора — підпис не зійдеться
        val forged = Codes.encodeSigned(json, signRaw(json, author), Sign.rawPublic(thief.public as ECPublicKey))
        assertFalse(Codes.decode(forged).verified)
        // змінений розклад з підписом від оригіналу
        val changed = json.replace("Математика", "Фізкультура")
        val tampered = Codes.encodeSigned(changed, signRaw(json, author), Sign.rawPublic(author.public as ECPublicKey))
        assertFalse(Codes.decode(tampered).verified)
    }

    @Test
    fun `der and raw signatures convert both ways`() {
        val kp = keyPair()
        repeat(50) {
            val json = "x$it"
            val raw = signRaw(json, kp)
            assertEquals(64, raw.size)
            assertTrue(Sign.verify(json.toByteArray(), raw, Sign.rawPublic(kp.public as ECPublicKey)))
        }
    }

    @Test
    fun `fingerprint is short and stable`() {
        val pub = Sign.rawPublic(keyPair().public as ECPublicKey)
        val f = Sign.fingerprint(pub)
        assertTrue(Regex("^[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}$").matches(f))
        assertEquals(f, Sign.fingerprint(pub.copyOf()))
    }

    // ---------- гнучкі дні ----------

    private fun sample() = Schedule(
        id = "s1", title = "Тест", days = setOf(1, 2, 3, 4, 5),
        bells = listOf(Bell("08:30", "09:15"), Bell("09:20", "10:05"), Bell("10:20", "11:05")),
        bellsByDay = mapOf(5 to listOf(Bell("08:30", "09:05"), Bell("09:10", "09:45")), 6 to listOf(Bell("09:00", "09:40"))),
        classes = listOf(
            ScheduleGroup("7-А", null, mapOf(1 to listOf("Математика", "Історія"), 5 to listOf("Фізика", "Хімія", "Біологія"))),
            ScheduleGroup("11-Б", setOf(1, 2, 3, 4, 5, 6), mapOf(6 to listOf("Олімпіадна математика"))),
        ),
        terms = listOf(Period("2026-09-01", "2026-12-25", "I семестр")),
        holidays = listOf(Period("2026-10-26", "2026-11-01", "Осінні канікули")),
    )

    @Test
    fun `saturday is a school day only for the class that has it`() {
        val s = sample()
        val sat = LocalDate.of(2026, 9, 5)   // субота
        assertFalse(s.dayInfo(sat, "7-А").active)
        assertEquals("Сьогодні вихідний", s.dayInfo(sat, "7-А").text)
        assertTrue(s.dayInfo(sat, "11-Б").active)
        assertEquals(listOf("Олімпіадна математика"), s.lessonsOf("11-Б", 6))
        assertEquals(emptyList(), s.lessonsOf("7-А", 6))
        assertEquals(6, s.autoDay(sat, "11-Б"))
        assertEquals(1, s.autoDay(sat, "7-А"))
    }

    @Test
    fun `day with its own bells`() {
        val s = sample()
        assertEquals(2, s.bellsFor(5).size)
        assertEquals(3, s.bellsFor(1).size)
        // у п'ятницю третя подія 7-А не має рядка часу: показуються два
        val st = stateAt(9 * 3600 + 20 * 60, s.bellsFor(5), s.lessonsOf("7-А", 5))
        assertEquals(Now.Lesson(1, -1, true, 25 * 60, 0), st)
    }

    @Test
    fun `holidays and summer`() {
        val s = sample()
        assertEquals("Осінні канікули до 01.11", s.dayInfo(LocalDate.of(2026, 10, 28), "7-А").text)
        assertEquals("Літні канікули", s.dayInfo(LocalDate.of(2027, 1, 10), "7-А").text)
        assertEquals(LocalDate.of(2026, 11, 2), s.nextActiveDay(LocalDate.of(2026, 10, 28), "7-А"))
    }

    @Test
    fun `what is happening now`() {
        val b = listOf(Bell("08:30", "09:15"), Bell("09:20", "10:05"))
        val l = listOf("А", "Б")
        assertEquals(Now.Before(0, 30 * 60), stateAt(8 * 3600, b, l))
        assertEquals(Now.Lesson(0, 1, false, 5 * 60, 5), stateAt(9 * 3600 + 10 * 60, b, l))
        assertEquals(Now.Break(0, 1, 3 * 60, 5), stateAt(9 * 3600 + 17 * 60, b, l))
        assertEquals(Now.After, stateAt(11 * 3600, b, l))
        assertEquals(Now.None, stateAt(9 * 3600, b, emptyList()))
        assertEquals("05:00", fmtLeft(300))
        assertEquals("через 1 год 5 хв", fmtIn(3900))
    }

    // ---------- межі доби, вихідні, канікули, новий рік ----------

    private fun year() = Schedule(
        id = "y", days = setOf(1, 2, 3, 4, 5),
        bells = listOf(Bell("08:30", "09:15"), Bell("09:20", "10:05")),
        terms = listOf(Period("2026-09-01", "2026-12-25", "I"), Period("2027-01-13", "2027-05-31", "II")),
        holidays = listOf(Period("2027-03-22", "2027-03-28", "Весняні")),
    )

    @Test
    fun `exact minute boundaries`() {
        val b = listOf(Bell("08:30", "09:15"), Bell("09:20", "10:05"))
        val l = listOf("А", "Б")
        assertEquals(Now.Before(0, 8 * 3600 + 30 * 60), stateAt(0, b, l))                       // опівночі
        assertEquals(Now.Before(0, 1), stateAt(8 * 3600 + 30 * 60 - 1, b, l))                    // за секунду
        assertEquals(Now.Lesson(0, 1, false, 45 * 60, 5), stateAt(8 * 3600 + 30 * 60, b, l))     // рівно початок
        assertEquals(Now.Break(0, 1, 5 * 60, 5), stateAt(9 * 3600 + 15 * 60, b, l))              // рівно кінець
        assertEquals(Now.Lesson(1, -1, true, 1, 0), stateAt(10 * 3600 + 5 * 60 - 1, b, l))       // остання секунда
        assertEquals(Now.After, stateAt(10 * 3600 + 5 * 60, b, l))                               // рівно кінець дня
        assertEquals(Now.After, stateAt(24 * 3600 - 1, b, l))                                    // 23:59:59
    }

    @Test
    fun `empty first event and gap in the middle`() {
        val b = listOf(Bell("08:00", "08:45"), Bell("08:50", "09:35"), Bell("09:40", "10:25"))
        val l = listOf("", "Б", "В")
        assertEquals(Now.Before(1, 5 * 60), stateAt(8 * 3600 + 45 * 60, b, l))  // перша порожня — день починається з другої
        assertEquals(1 to 2, span(l, b.size))
        assertEquals(1 to 1, span(listOf("", "Б", ""), b.size))
    }

    @Test
    fun `weekend and friday evening point to monday`() {
        val s = year()
        val fri = LocalDate.of(2026, 9, 11); val sat = fri.plusDays(1); val sun = fri.plusDays(2)
        assertTrue(s.dayInfo(fri, null).active)
        assertFalse(s.dayInfo(sat, null).active)
        assertEquals(LocalDate.of(2026, 9, 14), s.nextActiveDay(fri, null))
        assertEquals(LocalDate.of(2026, 9, 14), s.nextActiveDay(sun, null))
        assertEquals(1, s.autoDay(sat, null))
        assertEquals(5, s.autoDay(fri, null))
    }

    @Test
    fun `new year gap between periods`() {
        val s = year()
        assertTrue(s.dayInfo(LocalDate.of(2026, 12, 25), null).active)           // останній день першого періоду (п'ятниця)
        val dec31 = s.dayInfo(LocalDate.of(2026, 12, 31), null)
        assertFalse(dec31.active); assertEquals("Канікули", dec31.text)
        assertFalse(s.dayInfo(LocalDate.of(2027, 1, 1), null).active)
        assertEquals(LocalDate.of(2027, 1, 13), s.nextActiveDay(LocalDate.of(2026, 12, 25), null))
        assertEquals(LocalDate.of(2027, 1, 13), s.nextActiveDay(LocalDate.of(2026, 12, 31), null))
        assertEquals(3, s.autoDay(LocalDate.of(2027, 1, 1), null))                // середа 13.01
    }

    @Test
    fun `holiday inside a period and summer after the last day`() {
        val s = year()
        assertEquals("Весняні до 28.03", s.dayInfo(LocalDate.of(2027, 3, 24), null).text)
        assertEquals(LocalDate.of(2027, 3, 29), s.nextActiveDay(LocalDate.of(2027, 3, 24), null))
        assertTrue(s.dayInfo(LocalDate.of(2027, 5, 31), null).active)            // останній день — ще навчальний
        assertEquals("Літні канікули", s.dayInfo(LocalDate.of(2027, 6, 1), null).text)
        assertEquals(null, s.nextActiveDay(LocalDate.of(2027, 6, 1), null))       // далі нічого — без зависання
        assertEquals(1, s.autoDay(LocalDate.of(2027, 6, 1), null))
    }

    @Test
    fun `no periods means every chosen weekday, leap day included`() {
        val s = Schedule(id = "n", days = setOf(1, 2, 3, 4, 5), bells = listOf(Bell("08:00", "08:45")))
        assertTrue(s.dayInfo(LocalDate.of(2028, 2, 29), null).active)             // вівторок, високосний рік
        assertFalse(s.dayInfo(LocalDate.of(2028, 3, 4), null).active)             // субота
        assertEquals(LocalDate.of(2028, 3, 6), s.nextActiveDay(LocalDate.of(2028, 3, 3), null))
        val neutral = s.copy(labels = Labels.NEUTRAL, terms = listOf(Period("2028-01-01", "2028-01-31", "Сезон")))
        assertEquals("Поза періодами", neutral.dayInfo(LocalDate.of(2028, 2, 1), null).text)  // без шкільних слів
    }

    @Test
    fun `without classes every bell is a lesson`() {
        val s = Schedule(id = "x", bells = listOf(Bell("08:00", "08:45")))
        assertEquals(1, s.lessonsOf(null, 1).size)
    }

    // ---------- перевірка ----------

    @Test
    fun `mistakes are explained`() {
        val s = readShared(
            """{"bells":[["09:00","08:00"],["07:00","07:30"]],"classes":["7-A","7-А"],"terms":[["2026-09-01","2026-12-25","I"],["2026-12-01","2027-05-30","II"]]}""",
        )
        assertTrue("Рядок 1: початок (09:00) має бути раніше кінця (08:00)." in s.errors)
        assertTrue(s.errors.any { it.startsWith("Рядок 2 починається (07:00) раніше") })
        assertTrue("«7-А» записано двічі." in s.errors)
        assertTrue("Періоди «I» і «II» перетинаються." in s.errors)
    }

    @Test
    fun `nothing harmful survives reading`() {
        val s = readShared(
            """{"title":"<script>alert(1)</script>${"x".repeat(200)}","bells":[["8:30","9:15"]],"classes":[{"name":"7-А","days":[0,6,9,"6"],"lessons":{"1":["${"z".repeat(100)}"]}}],"wallpaper":"javascript:alert(1)"}""",
        )
        assertEquals(60, s.title.length)                 // обрізано
        assertEquals("08:30", s.bells!!.bells[0].start)  // нормалізовано
        assertEquals(setOf(6), s.lessons!![0].days)      // лише 1..7
        assertEquals(40, s.lessons!![0].lessons[1]!![0].length)
        assertNull(s.wallpaper)                          // не фото — відкинуто
    }

    @Test
    fun `v2 share round trip keeps flexible days`() {
        val s = sample()
        val back = readShared(shareJson(s, SCHEDULE_PARTS.toSet()))
        assertEquals(emptyList(), back.errors)
        val (r, _) = toSchedule(back)
        assertNotNull(r)
        assertEquals(s.bellsByDay, r.bellsByDay)
        assertEquals(setOf(1, 2, 3, 4, 5, 6), r.cls("11-Б")!!.days)
        assertEquals(s.classes, r.classes)
        assertEquals(s.terms, r.terms)
    }

    @Test
    fun `one class can be shared alone`() {
        val r = readShared(shareJson(sample(), setOf(Part.LESSONS, Part.BELLS), onlyClass = "11-Б"))
        assertEquals(listOf("11-Б"), r.lessons!!.map { it.name })
        assertNull(r.calendar)
    }

    @Test
    fun `look is kept within limits`() {
        val l = normLook(kotlinx.serialization.json.Json.parseToJsonElement(
            """{"theme":"dark","accent":"#00C853","radius":250,"colors":{"dark":{"bg":"#000000","text":"red"}},"widget":{"scale":10}}""",
        ))!!
        assertEquals(100, l.radius)
        assertEquals("#00c853", l.accent)
        assertEquals(mapOf("dark" to mapOf("bg" to "#000000")), l.colors)
        assertEquals(70, l.widget!!.scale)
    }
}
