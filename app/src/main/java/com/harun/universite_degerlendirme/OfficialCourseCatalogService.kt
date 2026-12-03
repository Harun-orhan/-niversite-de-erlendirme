package com.harun.universite_degerlendirme

import android.os.Handler
import android.os.Looper
import android.text.Html
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

class OfficialCourseCatalogService(
    private val catalog: UniversityCatalog,
    private val instructorNotVerified: String
) {
    data class Result(
        val courses: List<CourseInfo>,
        val sourceName: String,
        val sourceUrl: String
    )

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun supports(university: String): Boolean {
        return when (catalog.normalize(university)) {
            catalog.normalize(ISTANBUL_UNIVERSITY),
            catalog.normalize(ANKARA_UNIVERSITY),
            catalog.normalize(EGE_UNIVERSITY) -> true
            else -> prolizBase(university) != null
        }
    }

    fun load(
        university: String,
        department: String,
        classYear: Int,
        onSuccess: (Result) -> Unit,
        onError: (Throwable) -> Unit
    ) {
        executor.execute {
            runCatching {
                when (catalog.normalize(university)) {
                    catalog.normalize(ISTANBUL_UNIVERSITY) -> loadIstanbul(department, classYear)
                    catalog.normalize(ANKARA_UNIVERSITY) -> loadAnkara(department, classYear)
                    catalog.normalize(EGE_UNIVERSITY) -> loadEge(department, classYear)
                    else -> prolizBase(university)?.let { base ->
                        loadProliz(university, department, classYear, base)
                    } ?: throw UnsupportedOperationException("Desteklenmeyen üniversite")
                }
            }.onSuccess { result -> mainHandler.post { onSuccess(result) } }
                .onFailure { error ->
                    SafeLog.error(TAG, "Official catalog load failed", error)
                    mainHandler.post { onError(error) }
                }
        }
    }

    private fun loadIstanbul(department: String, classYear: Int): Result {
        val tree = JSONArray(get("$ISTANBUL_BASE/home/getdata/?id=3"))
        val programs = mutableListOf<IstanbulProgram>()
        fun collect(nodes: JSONArray) {
            for (index in 0 until nodes.length()) {
                val node = nodes.getJSONObject(index)
                val children = node.optJSONArray("nodes") ?: JSONArray()
                if (children.length() == 0 && node.optInt("id") > 1) {
                    programs += IstanbulProgram(
                        id = node.getInt("id"),
                        name = node.optString("text"),
                        slug = node.optString("text_url")
                    )
                } else {
                    collect(children)
                }
            }
        }
        collect(tree)
        val program = bestNameMatch(
            department,
            programs,
            name = { it.name }
        ) ?: throw IllegalStateException("İstanbul Üniversitesi programı eşleşmedi")
        val year = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
        val slug = URLEncoder.encode(program.slug, Charsets.UTF_8.name()).replace("+", "%20")
        val url = "$ISTANBUL_BASE/home/dersprogram/?id=${program.id}&birim=$slug&yil=$year"
        val tables = courseTables(get(url), "Ders Adı")
        return Result(
            courses = coursesForClass(tables, classYear, codeIndex = 0, titleIndex = 1),
            sourceName = "İstanbul Üniversitesi Eğitim Bilgi Sistemi",
            sourceUrl = url
        )
    }

    private fun loadEge(department: String, classYear: Int): Result {
        val tree = JSONArray(get("$EGE_BASE/DereceProgramlari/GetJson/1?lang=tr-TR"))
        val programs = mutableListOf<EgeProgram>()
        fun collect(nodes: JSONArray, path: List<String>) {
            for (index in 0 until nodes.length()) {
                val node = nodes.getJSONObject(index)
                val text = node.optString("text")
                val currentPath = path + text
                val href = node.optJSONObject("a_attr")?.optString("href").orEmpty()
                if (href.isNotBlank() && href != "#") {
                    programs += EgeProgram(currentPath, href)
                }
                node.optJSONArray("children")?.let { collect(it, currentPath) }
            }
        }
        collect(tree, emptyList())
        val normalizedDepartment = catalog.normalize(department)
        val program = programs
            .filter { item -> item.path.any { catalog.normalize(it) == normalizedDepartment } }
            .minByOrNull { item ->
                val degreeName = catalog.normalize(item.path.lastOrNull().orEmpty())
                val degreePenalty = when (degreeName) {
                    "lisans" -> 0
                    else -> if (degreeName.startsWith("lisans")) 20 + degreeName.length else 100
                }
                degreePenalty + item.path.size
            } ?: throw IllegalStateException("Ege Üniversitesi programı eşleşmedi")
        val url = if (program.href.startsWith("http")) program.href else EGE_BASE + program.href
        val html = get(url)
        val curriculum = html.substringAfter("id=\"Mufredat\"", html)
        val tables = courseTables(curriculum, "Ders Kodu")
        return Result(
            courses = coursesForClass(tables, classYear, codeIndex = 0, titleIndex = 2),
            sourceName = "Ege Üniversitesi Bilgi Paketi / Ders Kataloğu",
            sourceUrl = url
        )
    }

    private fun loadAnkara(department: String, classYear: Int): Result {
        val search = postJson(
            "$ANKARA_BASE/api/programBilgi/search",
            JSONObject().put("SearchText", department).put("PageSize", 50)
        )
        val rows = search.getJSONArray("data")
        val programs = buildList {
            for (index in 0 until rows.length()) add(rows.getJSONObject(index))
        }.filter { row ->
            val teachingType = catalog.normalize(row.optString("ogretimTurAd"))
            !teachingType.contains("yuksek lisans") &&
                !teachingType.contains("doktora") &&
                !catalog.normalize(row.optString("programAdi")).contains(" yl ")
        }
        val program = bestNameMatch(
            department,
            programs,
            name = { it.optString("programAdi") }
        ) ?: throw IllegalStateException("Ankara Üniversitesi programı eşleşmedi")
        val programId = program.optString("akademikProgramId")
        val curriculum = postJson(
            "$ANKARA_BASE/api/PublicMufredatDers/getByProgram",
            JSONObject().put("Id", programId).put("Yil", JSONObject.NULL).put("YilNo", JSONObject.NULL)
        ).getJSONArray("data")
        val firstSemester = (classYear - 1) * 2 + 1
        val courses = buildList {
            for (index in 0 until curriculum.length()) {
                val row = curriculum.getJSONObject(index)
                val semester = row.optInt("yariyilNo")
                if (semester != firstSemester && semester != firstSemester + 1) continue
                val title = row.optString("dersAdi").trim()
                if (title.isBlank()) continue
                add(
                    CourseInfo(
                        code = row.optString("dersKodu").trim(),
                        title = title,
                        instructor = instructorNotVerified,
                        term = if (semester % 2 == 1) CourseCatalog.TERM_FALL else CourseCatalog.TERM_SPRING
                    )
                )
            }
        }.distinctBy { it.code to it.title }
        return Result(
            courses = courses,
            sourceName = "Ankara Üniversitesi Bologna Bilgi Sistemi",
            sourceUrl = "$ANKARA_BASE/programlar?program=$programId"
        )
    }

    private fun loadProliz(
        university: String,
        department: String,
        classYear: Int,
        baseUrl: String
    ): Result {
        val base = baseUrl.trimEnd('/')
        val programsHtml = get("$base/unitSelection.aspx?type=lis&lang=tr")
        val programs = PROLIZ_PROGRAM_REGEX.findAll(programsHtml).map { match ->
            ProlizProgram(
                href = decodeHtml(match.groupValues[1]),
                name = decodeHtml(match.groupValues[2])
            )
        }.filter { it.name.isNotBlank() }.toList()
        val program = bestNameMatch(department, programs, name = { it.name })
            ?: throw IllegalStateException("$university programı resmî katalogda eşleşmedi")
        val programId = Regex("(?:[?&]|&amp;)curSunit=(\\d+)", RegexOption.IGNORE_CASE)
            .find(program.href)?.groupValues?.get(1)
            ?: throw IllegalStateException("Program kimliği bulunamadı")
        val coursesUrl = "$base/progCourses.aspx?lang=tr&curSunit=$programId"
        val courses = prolizCourses(get(coursesUrl), classYear)
        if (courses.isEmpty()) throw IllegalStateException("Seçilen sınıfın dersleri yayımlanmamış")
        return Result(
            courses = courses,
            sourceName = "$university Bilgi Paketi / Bologna Ders Kataloğu",
            sourceUrl = coursesUrl
        )
    }

    private fun prolizCourses(html: String, classYear: Int): List<CourseInfo> {
        val firstSemester = (classYear - 1) * 2 + 1
        var currentSemester = 0
        return ROW_REGEX.findAll(html).mapNotNull { rowMatch ->
            val cells = CELL_REGEX.findAll(rowMatch.groupValues[1])
                .map { decodeHtml(it.groupValues[1]) }
                .filter { it.isNotBlank() }
                .toList()
            if (cells.isEmpty()) return@mapNotNull null
            val rowText = cells.joinToString(" ")
            SEMESTER_HEADING_REGEX.find(rowText)?.groupValues?.get(1)?.toIntOrNull()?.let {
                currentSemester = it
                return@mapNotNull null
            }
            CLASS_YEAR_HEADING_REGEX.find(rowText)?.groupValues?.get(1)?.toIntOrNull()?.let {
                currentSemester = it * 2 - 1
                return@mapNotNull null
            }
            if (currentSemester != firstSemester && currentSemester != firstSemester + 1) {
                return@mapNotNull null
            }
            val code = cells.getOrNull(0).orEmpty().trim()
            val title = cells.getOrNull(1).orEmpty().trim()
            if (code.isBlank() || title.isBlank() || code.contains("Ders Kodu", true) ||
                code.contains("Toplam AKTS", true)
            ) return@mapNotNull null
            CourseInfo(
                code = code,
                title = title,
                instructor = instructorNotVerified,
                term = if (currentSemester % 2 == 1) CourseCatalog.TERM_FALL else CourseCatalog.TERM_SPRING
            )
        }.distinctBy { it.code to it.title to it.term }.toList()
    }

    private fun prolizBase(university: String): String? {
        val normalizedUniversity = catalog.normalize(university)
        return PROLIZ_CATALOGS.firstOrNull { (name, _) ->
            catalog.normalize(name) == normalizedUniversity
        }?.second
    }

    private fun courseTables(html: String, requiredHeader: String): List<List<List<String>>> =
        TABLE_REGEX.findAll(html)
            .map { it.groupValues[1] }
            .filter { decodeHtml(it).contains(requiredHeader, ignoreCase = true) }
            .map { table ->
                ROW_REGEX.findAll(table).mapNotNull { rowMatch ->
                    val cells = CELL_REGEX.findAll(rowMatch.groupValues[1])
                        .map { decodeHtml(it.groupValues[1]) }
                        .toList()
                    cells.takeIf { it.isNotEmpty() }
                }.toList()
            }
            .toList()

    private fun coursesForClass(
        tables: List<List<List<String>>>,
        classYear: Int,
        codeIndex: Int,
        titleIndex: Int
    ): List<CourseInfo> {
        val firstTable = (classYear - 1) * 2
        return listOf(firstTable, firstTable + 1).flatMap { tableIndex ->
            val term = if (tableIndex % 2 == 0) CourseCatalog.TERM_FALL else CourseCatalog.TERM_SPRING
            tables.getOrNull(tableIndex).orEmpty().mapNotNull { cells ->
                val code = cells.getOrNull(codeIndex)?.trim().orEmpty()
                val title = cells.getOrNull(titleIndex)?.trim().orEmpty()
                if (code.isBlank() || title.isBlank() || title.contains("Ders Ad", true)) null
                else CourseInfo(code, title, instructorNotVerified, term)
            }
        }.distinctBy { it.code to it.title to it.term }
    }

    private fun <T> bestNameMatch(query: String, items: List<T>, name: (T) -> String): T? {
        val wanted = catalog.normalize(query)
        return items.mapNotNull { item ->
            val candidate = catalog.normalize(name(item))
            val score = when {
                candidate == wanted -> 0
                candidate.startsWith(wanted) || wanted.startsWith(candidate) -> 10 + kotlin.math.abs(candidate.length - wanted.length)
                candidate.contains(wanted) || wanted.contains(candidate) -> 30 + kotlin.math.abs(candidate.length - wanted.length)
                else -> return@mapNotNull null
            } + variantPenalty(candidate)
            item to score
        }.minByOrNull { it.second }?.first
    }

    private fun variantPenalty(candidate: String): Int = when {
        candidate.contains("uolp") || candidate.contains("uluslararasi ortak") -> 80
        candidate.contains("acikogretim") || candidate.contains("uzaktan") -> 50
        else -> 0
    }

    private fun decodeHtml(value: String): String = Html.fromHtml(
        value.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), " "),
        Html.FROM_HTML_MODE_LEGACY
    ).toString().replace('\u00A0', ' ').replace(Regex("\\s+"), " ").trim()

    private fun get(url: String): String = request(url, "GET", null)

    private fun postJson(url: String, body: JSONObject): JSONObject =
        JSONObject(request(url, "POST", body.toString()))

    private fun request(url: String, method: String, body: String?): String {
        val parsedUrl = URL(url)
        require(parsedUrl.protocol.equals("https", ignoreCase = true)) {
            "Only HTTPS catalog endpoints are allowed"
        }
        val connection = parsedUrl.openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("Accept", "application/json,text/html")
        connection.setRequestProperty("User-Agent", "PusulAkademi/1.0 (official course catalog reader)")
        if (body != null) {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        }
        return try {
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("HTTP ${connection.responseCode}: $url")
            }
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private data class IstanbulProgram(val id: Int, val name: String, val slug: String)
    private data class EgeProgram(val path: List<String>, val href: String)
    private data class ProlizProgram(val href: String, val name: String)

    companion object {
        private const val TAG = "OfficialCourseCatalog"
        private const val ISTANBUL_UNIVERSITY = "İstanbul Üniversitesi"
        private const val ANKARA_UNIVERSITY = "Ankara Üniversitesi"
        private const val EGE_UNIVERSITY = "Ege Üniversitesi"
        private const val ISTANBUL_BASE = "https://ebs.istanbul.edu.tr"
        private const val ANKARA_BASE = "https://bologna.ankara.edu.tr"
        private const val EGE_BASE = "https://ebp.ege.edu.tr"
        private val PROLIZ_CATALOGS = listOf(
            "Abdullah Gül Üniversitesi" to "https://sis.agu.edu.tr/oibs/bologna",
            "Acıbadem Mehmet Ali Aydınlar Üniversitesi" to "https://obs.acibadem.edu.tr/oibs/bologna",
            "Adana Alparslan Türkeş Bilim Ve Teknoloji Üniversitesi" to "https://obs.atu.edu.tr/oibs/bologna",
            "Adıyaman Üniversitesi" to "https://obs.adiyaman.edu.tr/oibs/bologna",
            "Afyon Kocatepe Üniversitesi" to "https://obs.aku.edu.tr/oibs/bologna",
            "Ağrı İbrahim Çeçen Üniversitesi" to "https://obs.agri.edu.tr/oibs/bologna",
            "Akdeniz Üniversitesi" to "https://obs.akdeniz.edu.tr/oibs/bologna",
            "Aksaray Üniversitesi" to "https://obs.aksaray.edu.tr/oibs/bologna",
            "Alanya Alaaddin Keykubat Üniversitesi" to "https://obs.alanya.edu.tr/oibs/bologna",
            "Alanya Üniversitesi" to "https://obs.alanya.edu.tr/oibs/bologna",
            "Amasya Üniversitesi" to "https://obs.amasya.edu.tr/oibs/bologna",
            "Ankara Hacı Bayram Veli Üniversitesi" to "https://obs.hacibayram.edu.tr/oibs/bologna",
            "Ankara Sosyal Bilimler Üniversitesi" to "https://obs.asbu.edu.tr/oibs/bologna",
            "Ankara Yıldırım Beyazıt Üniversitesi" to "https://obs.aybu.edu.tr/oibs/bologna",
            "Antalya Belek Üniversitesi" to "https://obs.belek.edu.tr/oibs/bologna",
            "Artvin Çoruh Üniversitesi" to "https://obs.artvin.edu.tr/oibs/bologna",
            "Balıkesir Üniversitesi" to "https://obs.balikesir.edu.tr/oibs/bologna",
            "Batman Üniversitesi" to "https://obs.batman.edu.tr/oibs/bologna",
            "Bezmialem Vakıf Üniversitesi" to "https://obs.bezmialem.edu.tr/oibs/bologna",
            "Biruni Üniversitesi" to "https://sis.biruni.edu.tr/oibs/bologna",
            "Bitlis Eren Üniversitesi" to "https://obs.beu.edu.tr/oibs/bologna",
            "Burdur Mehmet Akif Ersoy Üniversitesi" to "https://obs.mehmetakif.edu.tr/oibs/bologna",
            "Bursa Teknik Üniversitesi" to "https://obs.btu.edu.tr/oibs/bologna",
            "Dicle Üniversitesi" to "https://obs.dicle.edu.tr/oibs/bologna",
            "Doğuş Üniversitesi" to "https://obs.dogus.edu.tr/oibs/bologna",
            "Erzincan Binali Yıldırım Üniversitesi" to "https://obs.ebyu.edu.tr/oibs/bologna",
            "Fatih Sultan Mehmet Vakıf Üniversitesi" to "https://obs.fsm.edu.tr/oibs/bologna",
            "Fırat Üniversitesi" to "https://obs.firat.edu.tr/oibs/bologna",
            "Gazi Üniversitesi" to "https://obs.gazi.edu.tr/oibs/bologna",
            "Gaziantep Üniversitesi" to "https://obs.gantep.edu.tr/oibs/bologna",
            "Gümüşhane Üniversitesi" to "https://obs.gumushane.edu.tr/oibs/bologna",
            "Hakkari Üniversitesi" to "https://obs.hakkari.edu.tr/oibs/bologna",
            "Haliç Üniversitesi" to "https://obs.halic.edu.tr/oibs/bologna",
            "Harran Üniversitesi" to "https://obs.harran.edu.tr/oibs/bologna",
            "Hatay Mustafa Kemal Üniversitesi" to "https://obs.mku.edu.tr/oibs/bologna",
            "İbn Haldun Üniversitesi" to "https://obs.ihu.edu.tr/oibs/bologna",
            "İnönü Üniversitesi" to "https://obs.inonu.edu.tr/oibs/bologna",
            "İstanbul Arel Üniversitesi" to "https://obs.arel.edu.tr/oibs/bologna",
            "İstanbul Beykent Üniversitesi" to "https://obs.beykent.edu.tr/oibs/bologna",
            "İstanbul Gedik Üniversitesi" to "https://obs.gedik.edu.tr/oibs/bologna",
            "İstanbul Rumeli Üniversitesi" to "https://obs.rumeli.edu.tr/oibs/bologna",
            "İstanbul Yeni Yüzyıl Üniversitesi" to "https://obs.yeniyuzyil.edu.tr/oibs/bologna",
            "İzmir Demokrasi Üniversitesi" to "https://obs.idu.edu.tr/oibs/bologna",
            "Kafkas Üniversitesi" to "https://obsyeni.kafkas.edu.tr/oibs/bologna",
            "Kahramanmaraş İstiklal Üniversitesi" to "https://obs.istiklal.edu.tr/oibs/bologna",
            "Kahramanmaraş Sütçü İmam Üniversitesi" to "https://obs.ksu.edu.tr/oibs/bologna",
            "Karabük Üniversitesi" to "https://obs.karabuk.edu.tr/oibs/bologna",
            "Karamanoğlu Mehmetbey Üniversitesi" to "https://obs.kmu.edu.tr/oibs/bologna",
            "Kayseri Üniversitesi" to "https://sis.kayseri.edu.tr/oibs/bologna",
            "Kırıkkale Üniversitesi" to "https://obs.kku.edu.tr/oibs/bologna",
            "Kırklareli Üniversitesi" to "https://obs.klu.edu.tr/oibs/bologna",
            "Kırşehir Ahi Evran Üniversitesi" to "https://obs.ahievran.edu.tr/oibs/bologna",
            "Kilis 7 Aralık Üniversitesi" to "https://obs.kilis.edu.tr/oibs/bologna",
            "Konya Gıda ve Tarım Üniversitesi" to "https://obs.gidatarim.edu.tr/oibs/bologna",
            "KTO-Karatay Üniversitesi" to "https://obs.karatay.edu.tr/oibs/bologna",
            "Kütahya Dumlupınar Üniversitesi" to "https://obs.dpu.edu.tr/oibs/bologna",
            "Kütahya Sağlık Bilimleri Üniversitesi" to "https://obs.ksbu.edu.tr/oibs/bologna",
            "Lokman Hekim Üniversitesi" to "https://obs.lokmanhekim.edu.tr/oibs/bologna",
            "Malatya Turgut Özal Üniversitesi" to "https://obs.ozal.edu.tr/oibs/bologna",
            "Mardin Artuklu Üniversitesi" to "https://obs.artuklu.edu.tr/oibs/bologna",
            "Mersin Üniversitesi" to "https://obs.mersin.edu.tr/oibs/bologna",
            "Muğla Sıtkı Koçman Üniversitesi" to "https://obs.mu.edu.tr/oibs/bologna",
            "Muş Alparslan Üniversitesi" to "https://obs.alparslan.edu.tr/oibs/bologna",
            "Nuh Naci Yazgan Üniversitesi" to "https://obs.nny.edu.tr/oibs/bologna",
            "Osmaniye Korkut Ata Üniversitesi" to "https://obs.osmaniye.edu.tr/oibs/bologna",
            "OSTİM Teknik Üniversitesi" to "https://obs.ostimteknik.edu.tr/oibs/bologna",
            "Sağlık Bilimleri Üniversitesi" to "https://obs.sbu.edu.tr/oibs/bologna",
            "Samsun Üniversitesi" to "https://obs.samsun.edu.tr/oibs/bologna",
            "Siirt Üniversitesi" to "https://obs.siirt.edu.tr/oibs/bologna",
            "Sinop Üniversitesi" to "https://obs.sinop.edu.tr/oibs/bologna",
            "Sivas Cumhuriyet Üniversitesi" to "https://obs.cumhuriyet.edu.tr/oibs/bologna",
            "Süleyman Demirel Üniversitesi" to "https://sis.sdu.edu.tr/oibs/bologna",
            "Şırnak Üniversitesi" to "https://obs.sirnak.edu.tr/oibs/bologna",
            "Tokat Gaziosmanpaşa Üniversitesi" to "https://obs.gop.edu.tr/oibs/bologna",
            "Trakya Üniversitesi" to "https://obs.trakya.edu.tr/oibs/bologna",
            "Türk Hava Kurumu Üniversitesi" to "https://sis.thk.edu.tr/oibs/bologna",
            "Uşak Üniversitesi" to "https://obs.usak.edu.tr/oibs/bologna",
            "Üsküdar Üniversitesi" to "https://sis.uskudar.edu.tr/oibs/bologna",
            "Yaşar Üniversitesi" to "https://obs.yasar.edu.tr/oibs/bologna",
            "Zonguldak Bülent Ecevit Üniversitesi" to "https://obs.beun.edu.tr/oibs/bologna"
        )
        private val PROLIZ_PROGRAM_REGEX = Regex(
            "<a\\b[^>]*href=[\\\"']([^\\\"']*curOp=showPac[^\\\"']*)[\\\"'][^>]*>(.*?)</a>",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        private val SEMESTER_HEADING_REGEX = Regex("(\\d+)\\s*\\.?\\s*Yarıyıl\\s+Ders\\s+Planı", RegexOption.IGNORE_CASE)
        private val CLASS_YEAR_HEADING_REGEX = Regex("(\\d+)\\s*\\.?\\s*(?:Sınıf|Yıl)\\s+Ders\\s+Planı", RegexOption.IGNORE_CASE)
        private val TABLE_REGEX = Regex("<table\\b[^>]*>(.*?)</table>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        private val ROW_REGEX = Regex("<tr\\b[^>]*>(.*?)</tr>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        private val CELL_REGEX = Regex("<td\\b[^>]*>(.*?)</td>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    }
}
