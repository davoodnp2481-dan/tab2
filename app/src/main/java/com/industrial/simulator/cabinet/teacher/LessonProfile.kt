package com.industrial.simulator.cabinet.teacher

/** "The n-th part of this kind" (by id), so a profile works for any cabinet the student builds. */
data class PartRef(val kind: String, val index: Int = 0)

/** [bt] = "*" matches any terminal of that part (bus bars). */
data class ExpectedLink(val a: PartRef, val at: String, val b: PartRef, val bt: String, val topic: String)

/**
 * What the teacher knows about one lesson: goal, required parts, the order of the wiring steps and the usual
 * mistakes. Built from the existing Lesson enum by [TeacherBridge]; the free design has an empty profile.
 */
data class LessonProfile(
    val id: String,
    val title: String,
    val problem: String,
    val goal: String,
    val requiredKinds: Set<String>,
    val expected: List<ExpectedLink>,
    val topics: List<String>,
    /** Only strict profiles judge a wire against the expected steps (the others have many valid wirings). */
    val strict: Boolean = false,
) {
    private fun id(s: CircuitSnapshot, r: PartRef) = s.partsOf(r.kind).getOrNull(r.index)?.id

    private fun satisfied(s: CircuitSnapshot, n: Nets, l: ExpectedLink): Boolean {
        val a = id(s, l.a) ?: return false
        val b = id(s, l.b) ?: return false
        if (l.bt == "*") return s.part(b)!!.terminals.any { n.same(a, l.at, b, it) }
        return n.same(a, l.at, b, l.bt)
    }

    /** Indexes of expected steps that already hold electrically (via wires, bars or terminal blocks). */
    fun done(s: CircuitSnapshot): Set<Int> {
        val n = s.nets()
        return expected.indices.filter { satisfied(s, n, expected[it]) && n.wired(id(s, expected[it].a)!!, expected[it].at) }.toSet()
    }

    /** First step not done yet, in lesson order. */
    fun next(s: CircuitSnapshot): ExpectedLink? { val d = done(s); return expected.withIndex().firstOrNull { it.index !in d }?.value }

    /** A concise audit finding for a strict lesson: never declare completion while a required link is absent. */
    fun audit(s: CircuitSnapshot): Diagnosis? {
        if (!strict) return null
        val missing = next(s) ?: return null
        val a = id(s, missing.a)?.let(s::part) ?: return null
        val b = id(s, missing.b)?.let(s::part) ?: return null
        val aTerm = if (missing.at == "*") "ترمینال آزاد" else missing.at
        val bTerm = if (missing.bt == "*") "ترمینال آزاد" else missing.bt
        val sentence = "اتصال لازم برقرار نیست: ${a.title}، ترمینال $aTerm باید به ${b.title}، ترمینال $bTerm وصل باشد."
        return Diagnosis(
            id = "lesson_missing:${id}:${missing.a.kind}:${missing.at}:${missing.b.kind}:${missing.bt}",
            title = "مدار هنوز کامل نیست", location = sentence,
            partId = a.id, partTitle = a.title, terminal = missing.at,
            cause = sentence, evidence = listOf("نقشهٔ درس این اتصال را لازم می‌داند، اما دو ترمینال هنوز در یک شبکهٔ سیم‌کشی نیستند."),
            confidence = 0.99f, fix = sentence,
            lesson = "در این مرحله فقط همین دو نقطه را به هم وصل کن؛ سپس دوباره مدار را بررسی می‌کنیم.",
            hint = "از ترمینال ${aTerm} قطعهٔ ${a.title} مسیر را تا ${b.title} دنبال کن.",
            severity = Severity.NOTICE, cls = DiagClass.INCOMPLETE, topic = missing.topic,
            highlights = listOf(HighlightTarget.Terminal(a.id, missing.at))
        )
    }

    /** A deterministic, terminal-level instruction generated only from this lesson's approved wiring map. */
    fun describe(link: ExpectedLink, s: CircuitSnapshot): String {
        val a = id(s, link.a)?.let(s::part)
        val b = id(s, link.b)?.let(s::part)
        if (a == null || b == null) return "برای این مرحله، قطعات موردنیاز درس هنوز در تابلو قرار نگرفته‌اند."
        val base = "این مرحله: ترمینال ${link.at} از ${a.title} را به ترمینال ${link.bt} از ${b.title} وصل کن."
        val clarification = when {
            link.topic == "self_hold" && link.a.kind == "CONTACTOR" && link.at == "13" ->
                " این پایه، ورودی کنتاکت کمکی باز است؛ آن را به A1 بوبین وصل نکن. پایهٔ ۱۴ کنتاکت کمکی به نقطهٔ A1 می‌رود تا ۱۳-۱۴ موازی شستی استارت باشد."
            link.topic == "self_hold" && link.a.kind == "CONTACTOR" && link.at == "14" ->
                " این پایه، خروجی کنتاکت کمکی است و با ترمینال A1 هم‌نقطه می‌شود؛ پایهٔ ۱۳ به نقطهٔ بعد از استپ متصل است."
            else -> ""
        }
        val parallel = if (link.topic == "self_hold") {
            val start = s.partsOf("START").firstOrNull()
            val contactor = s.partsOf("CONTACTOR").getOrNull(link.a.index)
            if (start != null && contactor != null)
                " هدف این است که کنتاکت باز ۱۳-۱۴ کنتاکتور دقیقاً موازی شستی استارت باشد؛ یعنی ۱۳ کنتاکتور به نقطهٔ ورودی استارت و ۱۴ آن به نقطهٔ خروجی استارت وصل شود. این دو اتصال یک مسیر موازی می‌سازند."
            else ""
        } else ""
        return base + clarification + parallel
    }

    /** The expected steps a wire is about: both ends belong to the same step. */
    fun stepsOf(s: CircuitSnapshot, w: WireSnap): List<ExpectedLink> = expected.filter { l ->
        val a = id(s, l.a); val b = id(s, l.b)
        a != null && b != null && ((w.a == a && w.at == l.at && w.b == b && (l.bt == "*" || w.bt == l.bt)) || (w.b == a && w.bt == l.at && w.a == b && (l.bt == "*" || w.at == l.bt)))
    }

    /** Terminals that belong to some expected step, with the part each one is expected to reach. */
    fun partnersOf(s: CircuitSnapshot, partId: Int, terminal: String): List<Pair<Int, String>> = expected.mapNotNull { l ->
        val a = id(s, l.a); val b = id(s, l.b)
        when {
            a == null || b == null -> null
            a == partId && l.at == terminal -> b to l.bt
            b == partId && (l.bt == terminal || l.bt == "*") -> a to l.at
            else -> null
        }
    }

    companion object {
        val FREE = LessonProfile("free", "طراحی آزاد", "", "", emptySet(), emptyList(), emptyList())
        /** Parts that are never "the wrong choice": mounting hardware and the tester. */
        val NEUTRAL = setOf("RAIL", "DUCT", "TERMINAL", "NBAR", "EBAR", "GLAND", "PROBE")
    }
}
