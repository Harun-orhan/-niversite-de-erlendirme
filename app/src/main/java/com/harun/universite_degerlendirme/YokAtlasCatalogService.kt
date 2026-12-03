package com.harun.universite_degerlendirme

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.google.firebase.firestore.FirebaseFirestore
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class YokAtlasCatalogService(private val context: Context) {
    data class Department(
        val yokProgramId: Long,
        val name: String,
        val faculty: String,
        val degreeType: String
    )

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadDepartments(
        universityId: Long,
        onSuccess: (List<Department>) -> Unit,
        onError: (Throwable) -> Unit
    ) {
        if (universityId <= 0) {
            onSuccess(emptyList())
            return
        }
        // PowerShell/Python katalog aracı bölümleri üniversite bazında ayrı
        // JSON dosyalarına böler. İndirilmiş katalog varsa ağ isteğine gerek
        // kalmadan doğrudan paket içindeki üniversite indeksini kullan.
        val localDepartments = readLocalDepartments(universityId)
        if (localDepartments.isNotEmpty()) {
            onSuccess(localDepartments)
            return
        }
        val cached = readCache(universityId)
        val cacheTime = preferences.getLong(cacheTimeKey(universityId), 0L)
        if (cached.isNotEmpty() && System.currentTimeMillis() - cacheTime < CACHE_VALIDITY_MS) {
            onSuccess(cached)
            return
        }

        FirebaseFirestore.getInstance().collection("departments")
            .whereEqualTo("universityId", universityId)
            .get()
            .addOnSuccessListener { snapshot ->
                val firestoreDepartments = snapshot.documents.mapNotNull { document ->
                    val name = document.getString("name") ?: return@mapNotNull null
                    Department(
                        yokProgramId = document.getLong("yokProgramId") ?: 0L,
                        name = name,
                        faculty = document.getString("faculty").orEmpty(),
                        degreeType = document.getString("degreeType").orEmpty()
                    )
                }.distinctBy { it.name to it.degreeType }.sortedBy { it.name }
                if (firestoreDepartments.isNotEmpty()) {
                    writeCache(universityId, firestoreDepartments)
                    onSuccess(firestoreDepartments)
                } else {
                    fetchFromYokAtlas(universityId, onSuccess, onError)
                }
            }
            .addOnFailureListener {
                if (cached.isNotEmpty()) onSuccess(cached)
                else fetchFromYokAtlas(universityId, onSuccess, onError)
            }
    }

    private fun readLocalDepartments(universityId: Long): List<Department> = runCatching {
        val path = "course_catalog/$universityId/index.json"
        val payload = context.assets.open(path).bufferedReader(Charsets.UTF_8).use {
            JSONObject(it.readText())
        }
        val departments = payload.getJSONObject("departments")
        buildList {
            val keys = departments.keys()
            while (keys.hasNext()) {
                val entry = departments.optJSONObject(keys.next()) ?: continue
                val name = entry.optString("name").trim()
                if (name.isBlank()) continue
                add(
                    Department(
                        yokProgramId = 0L,
                        name = name,
                        faculty = "",
                        degreeType = ""
                    )
                )
            }
        }.distinctBy { it.name }.sortedBy { it.name }
    }.getOrDefault(emptyList())

    private fun fetchFromYokAtlas(
        universityId: Long,
        onSuccess: (List<Department>) -> Unit,
        onError: (Throwable) -> Unit
    ) {
        executor.execute {
            runCatching {
                val parsedUrl = URL(SEARCH_URL)
                require(parsedUrl.protocol.equals("https", ignoreCase = true)) {
                    "Only HTTPS YÖK endpoints are allowed"
                }
                val connection = parsedUrl.openConnection() as HttpURLConnection
                connection.requestMethod = "POST"
                connection.connectTimeout = 15_000
                connection.readTimeout = 25_000
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.setRequestProperty("Accept", "application/json")
                val requestBody = JSONObject()
                    .put("filters", JSONObject().put("universiteId", universityId))
                    .put("page", 0)
                    .put("size", 500)
                    .toString()
                connection.outputStream.use { it.write(requestBody.toByteArray(Charsets.UTF_8)) }
                try {
                    if (connection.responseCode !in 200..299) {
                        throw IllegalStateException("YÖK Atlas HTTP ${connection.responseCode}")
                    }
                    val response = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    parseDepartments(JSONObject(response).getJSONArray("content"))
                } finally {
                    connection.disconnect()
                }
            }.onSuccess { departments ->
                writeCache(universityId, departments)
                mainHandler.post { onSuccess(departments) }
            }.onFailure { error ->
                mainHandler.post { onError(error) }
            }
        }
    }

    private fun parseDepartments(content: JSONArray): List<Department> = buildList {
        for (index in 0 until content.length()) {
            val item = content.getJSONObject(index)
            val name = item.optString("birimGrupAdi").trim()
            if (name.isBlank()) continue
            add(
                Department(
                    yokProgramId = item.optLong("birimGrupId"),
                    name = name,
                    faculty = item.optString("fymkAdi").trim(),
                    degreeType = item.optString("birimTuruAdi").trim()
                )
            )
        }
    }.distinctBy { it.name to it.degreeType }.sortedBy { it.name }

    private fun writeCache(universityId: Long, departments: List<Department>) {
        val array = JSONArray()
        departments.forEach { department ->
            array.put(
                JSONObject()
                    .put("yokProgramId", department.yokProgramId)
                    .put("name", department.name)
                    .put("faculty", department.faculty)
                    .put("degreeType", department.degreeType)
            )
        }
        preferences.edit()
            .putString(cacheKey(universityId), array.toString())
            .putLong(cacheTimeKey(universityId), System.currentTimeMillis())
            .apply()
    }

    private fun readCache(universityId: Long): List<Department> = runCatching {
        val raw = preferences.getString(cacheKey(universityId), null) ?: return@runCatching emptyList()
        val array = JSONArray(raw)
        buildList {
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)
                add(
                    Department(
                        yokProgramId = item.optLong("yokProgramId"),
                        name = item.getString("name"),
                        faculty = item.optString("faculty"),
                        degreeType = item.optString("degreeType")
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun cacheKey(universityId: Long) = "departments_$universityId"
    private fun cacheTimeKey(universityId: Long) = "departments_time_$universityId"

    companion object {
        private const val SEARCH_URL =
            "https://yokatlas.yok.gov.tr/api/tercih-kilavuz/search"
        private const val PREFS_NAME = "yok_atlas_catalog"
        private const val CACHE_VALIDITY_MS = 7L * 24L * 60L * 60L * 1000L
    }
}
