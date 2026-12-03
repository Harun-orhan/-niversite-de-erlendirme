package com.harun.universite_degerlendirme

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

class LocalCourseCatalogService(
    private val context: Context,
    private val catalog: UniversityCatalog,
    private val instructorNotVerified: String
) {
    data class Result(val courses: List<CourseInfo>, val sourceName: String)

    fun find(university: String, department: String, classYear: Int): Result? =
        findSeed(university, department, classYear)
            ?: findCached(university, department, classYear)

    fun availableClassYears(university: String, department: String): Set<Int> {
        val seedYears = runCatching {
            val global = readAssetJson("$SEED_ROOT/index.json")
            val universityEntry = global.getJSONObject("universities")
                .optJSONObject(catalog.normalize(university)) ?: return@runCatching emptySet()
            val folder = universityEntry.getString("folder")
            val universityIndex = readAssetJson("$SEED_ROOT/$folder/index.json")
            val departmentEntry = universityIndex.getJSONObject("departments")
                .optJSONObject(catalog.normalize(department)) ?: return@runCatching emptySet()
            classYears(
                readAssetJson("$SEED_ROOT/$folder/departments/${departmentEntry.getString("file")}")
            )
        }.getOrDefault(emptySet())

        val cachedYears = runCatching {
            val file = cacheFile(university, department)
            if (!file.exists()) emptySet()
            else classYears(JSONObject(file.readText(Charsets.UTF_8)))
        }.getOrDefault(emptySet())
        return seedYears + cachedYears
    }

    private fun classYears(payload: JSONObject): Set<Int> {
        val classes = payload.optJSONObject("classes") ?: return emptySet()
        return buildSet {
            val keys = classes.keys()
            while (keys.hasNext()) {
                val year = keys.next().toIntOrNull() ?: continue
                val terms = classes.optJSONObject(year.toString()) ?: continue
                val hasCourses = (terms.optJSONArray("fall")?.length() ?: 0) > 0 ||
                    (terms.optJSONArray("spring")?.length() ?: 0) > 0
                if (hasCourses) add(year)
            }
        }
    }

    private fun findSeed(university: String, department: String, classYear: Int): Result? = runCatching {
        val global = readAssetJson("$SEED_ROOT/index.json")
        val universityEntry = global.getJSONObject("universities")
            .optJSONObject(catalog.normalize(university)) ?: return@runCatching null
        val folder = universityEntry.getString("folder")
        val universityIndex = readAssetJson("$SEED_ROOT/$folder/index.json")
        val departmentEntry = universityIndex.getJSONObject("departments")
            .optJSONObject(catalog.normalize(department)) ?: return@runCatching null
        parseDepartment(
            readAssetJson("$SEED_ROOT/$folder/departments/${departmentEntry.getString("file")}"),
            classYear
        )
    }.getOrNull()

    private fun findCached(university: String, department: String, classYear: Int): Result? = runCatching {
        val file = cacheFile(university, department)
        if (!file.exists()) return@runCatching null
        parseDepartment(JSONObject(file.readText(Charsets.UTF_8)), classYear)
    }.getOrNull()

    private fun parseDepartment(payload: JSONObject, classYear: Int): Result? {
        val classObject = payload.optJSONObject("classes")
            ?.optJSONObject(classYear.toString()) ?: return null
        val courses = buildList {
            addAll(parseTerm(classObject.optJSONArray("fall"), CourseCatalog.TERM_FALL))
            addAll(parseTerm(classObject.optJSONArray("spring"), CourseCatalog.TERM_SPRING))
        }
        if (courses.isEmpty()) return null
        return Result(
            courses = courses,
            sourceName = payload.optString("sourceName").ifBlank { "Yerel ders kataloğu" }
        )
    }

    private fun parseTerm(array: JSONArray?, term: String): List<CourseInfo> = buildList {
        if (array == null) return@buildList
        for (index in 0 until array.length()) {
            val item = array.optJSONArray(index) ?: continue
            val title = item.optString(1).trim()
            if (title.isBlank()) continue
            add(
                CourseInfo(
                    code = item.optString(0).trim(),
                    title = title,
                    instructor = item.optString(2).ifBlank { instructorNotVerified },
                    term = term
                )
            )
        }
    }

    @Synchronized
    fun save(
        university: String,
        department: String,
        classYear: Int,
        result: OfficialCourseCatalogService.Result
    ) {
        val file = cacheFile(university, department)
        val payload = runCatching {
            if (file.exists()) JSONObject(file.readText(Charsets.UTF_8)) else null
        }.getOrNull() ?: JSONObject()
            .put("university", university)
            .put("department", department)
            .put("sourceName", result.sourceName)
            .put("classes", JSONObject())

        val fall = JSONArray()
        val spring = JSONArray()
        result.courses.distinctBy { it.code to it.title to it.term }.forEach { course ->
            val entry = JSONArray().put(course.code).put(course.title)
            if (course.instructor.isNotBlank() && course.instructor != instructorNotVerified) {
                entry.put(course.instructor)
            }
            if (course.term.contains("Güz", ignoreCase = true)) fall.put(entry) else spring.put(entry)
        }
        payload.getJSONObject("classes").put(
            classYear.toString(),
            JSONObject().put("fall", fall).put("spring", spring)
        )
        payload.put("sourceName", result.sourceName)
        writeAtomically(file, payload.toString())
    }

    private fun readAssetJson(path: String): JSONObject =
        context.assets.open(path).bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }

    private fun cacheFile(university: String, department: String): File {
        val universityKey = digest(catalog.normalize(university))
        val departmentKey = digest(catalog.normalize(department))
        return File(context.filesDir, "$CACHE_ROOT/$universityKey/$departmentKey.json")
    }

    private fun digest(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .take(8)
        .joinToString("") { "%02x".format(it) }

    private fun writeAtomically(file: File, text: String) {
        file.parentFile?.mkdirs()
        val temporary = File(file.parentFile, "${file.name}.tmp")
        temporary.writeText(text, Charsets.UTF_8)
        if (!temporary.renameTo(file)) {
            file.writeText(text, Charsets.UTF_8)
            temporary.delete()
        }
    }

    companion object {
        private const val SEED_ROOT = "course_catalog"
        private const val CACHE_ROOT = "course_catalog_cache"
    }
}
