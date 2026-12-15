package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.data.local.entity.Player
import com.example.data.local.entity.Team
import com.example.data.repository.TheBiGRepository
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

enum class ConflictResolution {
    OVERWRITE,
    CREATE_COPY
}

data class ConflictCheckResult(
    val hasConflict: Boolean,
    val duplicateTeamNames: List<String> = emptyList(),
    val duplicateTournamentNames: List<String> = emptyList()
)

object TheBiGBackupHelper {

    private const val QR_GZ_PREFIX = "TBGZ:"
    private const val QR_CHUNK_PREFIX = "TBCHUNK:"

    /**
     * Checks if the device has an active internet or local network connection.
     */
    fun isNetworkAvailable(context: Context): Boolean {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val activeNetwork = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_WIFI_P2P) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    /**
     * Generates an Android Bitmap QR Code using ZXing.
     */
    fun generateQrBitmap(content: String, sizePx: Int = 560): Bitmap {
        val writer = QRCodeWriter()
        val bitMatrix = writer.encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
        val width = bitMatrix.width
        val height = bitMatrix.height
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

        for (x in 0 until width) {
            for (y in 0 until height) {
                bitmap.setPixel(x, y, if (bitMatrix.get(x, y)) Color.BLACK else Color.WHITE)
            }
        }
        return bitmap
    }

    /**
     * Decodes QR code content from an Android Bitmap safely.
     */
    fun decodeQrFromBitmap(bitmap: Bitmap): String? {
        return try {
            val width = bitmap.width
            val height = bitmap.height
            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            val source = RGBLuminanceSource(width, height, pixels)
            val binaryBitmap = BinaryBitmap(HybridBinarizer(source))
            val reader = MultiFormatReader()
            reader.decode(binaryBitmap).text
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Compresses raw JSON payload with GZIP + Base64 for compact QR transfer.
     * Uses java.util.Base64 (API 26+) so it also runs cleanly in JVM unit tests.
     */
    fun compressForQr(rawJson: String): String {
        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { gzip ->
            gzip.write(rawJson.toByteArray(Charsets.UTF_8))
        }
        val b64 = java.util.Base64.getEncoder().encodeToString(baos.toByteArray())
        return "$QR_GZ_PREFIX$b64"
    }

    /**
     * Generates 1 compact QR string or multiple TBCHUNK:index/total:payload parts
     * when payload exceeds a single readable QR code.
     */
    fun generateQrChunks(rawJson: String, maxChunkLen: Int = 1100): List<String> {
        val compressed = compressForQr(rawJson)
        if (compressed.length <= maxChunkLen) {
            return listOf(compressed)
        }
        val parts = compressed.chunked(maxChunkLen.coerceAtLeast(256))
        val total = parts.size
        return parts.mapIndexed { idx, part ->
            "$QR_CHUNK_PREFIX${idx + 1}/$total:$part"
        }
    }

    /**
     * Parses a multi-part QR chunk (`TBCHUNK:idx/total:payload`) into (1-based index, total, payload).
     */
    fun parseQrChunk(raw: String): Triple<Int, Int, String>? {
        val trimmed = raw.trim()
        if (!trimmed.startsWith(QR_CHUNK_PREFIX)) return null
        val rest = trimmed.removePrefix(QR_CHUNK_PREFIX)
        val colonIdx = rest.indexOf(':')
        if (colonIdx <= 0) return null
        val header = rest.substring(0, colonIdx)
        val payload = rest.substring(colonIdx + 1)
        val slashParts = header.split("/")
        if (slashParts.size != 2) return null
        val index = slashParts[0].toIntOrNull() ?: return null
        val total = slashParts[1].toIntOrNull() ?: return null
        if (index !in 1..total || total <= 0) return null
        return Triple(index, total, payload)
    }

    /**
     * Decompresses a scanned QR payload (`TBGZ:...` or plain `{...}` JSON or Base64 `.tb`).
     */
    fun decompressQrPayload(scanned: String): String? {
        val trimmed = scanned.trim()
        if (trimmed.isBlank()) return null
        if (trimmed.startsWith("{")) return trimmed
        if (trimmed.startsWith(QR_GZ_PREFIX)) {
            return try {
                val b64 = trimmed.removePrefix(QR_GZ_PREFIX)
                val compressedBytes = java.util.Base64.getDecoder().decode(b64)
                GZIPInputStream(ByteArrayInputStream(compressedBytes)).use { gzip ->
                    gzip.bufferedReader(Charsets.UTF_8).readText()
                }
            } catch (_: Exception) {
                null
            }
        }
        val extracted = extractJsonFromTbContent(trimmed)
        return extracted.takeIf { it.trim().startsWith("{") }
    }

    /**
     * Converts an image file or content Uri to a Base64 string.
     */
    fun fileOrUriToBase64(context: Context, uriString: String?): String? {
        if (uriString.isNullOrBlank()) return null
        return try {
            val uri = Uri.parse(uriString)
            val bytes = if (uri.scheme == "content") {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            } else {
                val file = if (uri.scheme == "file") File(uri.path ?: "") else File(uriString)
                if (file.exists()) file.readBytes() else null
            }
            if (bytes != null && bytes.isNotEmpty()) {
                Base64.encodeToString(bytes, Base64.NO_WRAP)
            } else null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Decodes a Base64 string and writes it to a UUID-unique file in app storage, returning its file Uri string.
     */
    fun base64ToFileUri(context: Context, base64Str: String?, subDirName: String, prefix: String): String? {
        if (base64Str.isNullOrBlank()) return null
        return try {
            val bytes = Base64.decode(base64Str, Base64.DEFAULT)
            if (bytes == null || bytes.isEmpty()) return null
            val dir = File(context.filesDir, subDirName).apply { if (!exists()) mkdirs() }
            val uniqueId = UUID.randomUUID().toString().replace("-", "").take(12)
            val file = File(dir, "${prefix}_$uniqueId.png")
            FileOutputStream(file).use { it.write(bytes) }
            Uri.fromFile(file).toString()
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Saves any generated file (PNG image or .tb archive) to the user-visible public folder:
     * `Download/TheBiG/<fileName>` via MediaStore on Android 10+ (API 29+) or public Downloads on API 26-28.
     * Returns a display path string (e.g., "Download/TheBiG/archivo.png") on success, or null on failure.
     */
    fun saveFileToPublicDownloadsTheBiG(
        context: Context,
        fileName: String,
        mimeType: String,
        writeBytes: (OutputStream) -> Unit
    ): String? {
        val safeName = fileName.replace("[\\\\/:*?\"<>|]".toRegex(), "_")
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val resolver = context.contentResolver
                val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/TheBiG"
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return saveFallbackToAppStorage(context, safeName, writeBytes)
                resolver.openOutputStream(itemUri)?.use { out ->
                    writeBytes(out)
                } ?: return saveFallbackToAppStorage(context, safeName, writeBytes)
                val clearPending = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(itemUri, clearPending, null, null)
                "Download/TheBiG/$safeName"
            } catch (_: Exception) {
                saveFallbackToAppStorage(context, safeName, writeBytes)
            }
        } else {
            try {
                val downloadsRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val theBiGDir = File(downloadsRoot, "TheBiG").apply { if (!exists()) mkdirs() }
                if (theBiGDir.exists() && theBiGDir.canWrite()) {
                    val destFile = File(theBiGDir, safeName)
                    FileOutputStream(destFile).use { out -> writeBytes(out) }
                    "Download/TheBiG/$safeName"
                } else {
                    saveFallbackToAppStorage(context, safeName, writeBytes)
                }
            } catch (_: Exception) {
                saveFallbackToAppStorage(context, safeName, writeBytes)
            }
        }
    }

    private fun saveFallbackToAppStorage(
        context: Context,
        safeName: String,
        writeBytes: (OutputStream) -> Unit
    ): String? {
        return try {
            val dir = getTheBiGStorageDirectory(context)
            val destFile = File(dir, safeName)
            FileOutputStream(destFile).use { out -> writeBytes(out) }
            "TheBiG/$safeName"
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Exports a tournament to a proprietary .tb ZIP container:
     * Contains data.json + crests/ folder with PNG crest images.
     */
    suspend fun exportTournamentTbFile(
        context: Context,
        repository: TheBiGRepository,
        tournamentId: Long
    ): Uri? = withContext(Dispatchers.IO) {
        try {
            val tournament = repository.getTournamentOnce(tournamentId) ?: return@withContext null
            val jsonContent = repository.exportTournamentToJson(tournamentId, context)
            val root = JSONObject(jsonContent)
            root.put("format", "THEBIG_TB_ZIP")
            root.put("version", 10)
            root.put("type", "TOURNAMENT")

            val teams = repository.getTeamsForTournamentOnce(tournamentId)
            val crestsToZip = mutableListOf<Pair<String, File>>()
            for (team in teams) {
                if (team.customShieldUri != null) {
                    try {
                        val uri = Uri.parse(team.customShieldUri)
                        val path = uri.path
                        if (path != null) {
                            val file = File(path)
                            if (file.exists()) {
                                crestsToZip.add("crests/shield_team_${team.id}.png" to file)
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }

            val sanitizedName = tournament.name.replace("[^a-zA-Z0-9_-]".toRegex(), "_")
            val fileName = "Torneo_${sanitizedName}_TheBiG.tb"

            val exportDir = File(context.cacheDir, "backups").apply { if (!exists()) mkdirs() }
            val zipFile = File(exportDir, fileName)

            writeTbZipFile(zipFile, root.toString(2), crestsToZip)

            saveFileToPublicDownloadsTheBiG(context, fileName, "application/octet-stream") { out ->
                FileInputStream(zipFile).use { it.copyTo(out) }
            }

            FileProvider.getUriForFile(
                context,
                "com.aistudio.thebig.ftbol.fileprovider",
                zipFile
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Dedicated 'TheBiG' fallback folder in app storage for internal backups and assets.
     */
    fun getTheBiGStorageDirectory(context: Context): File {
        val extFiles = context.getExternalFilesDir("TheBiG")
        if (extFiles != null) {
            if (!extFiles.exists()) {
                extFiles.mkdirs()
            }
            if (extFiles.exists() && extFiles.canWrite()) {
                return extFiles
            }
        }
        val fallback = File(context.filesDir, "TheBiG").apply { if (!exists()) mkdirs() }
        return fallback
    }

    /**
     * Exports full database to dedicated .tb ZIP container.
     */
    suspend fun exportFullDatabaseTbFile(
        context: Context,
        repository: TheBiGRepository
    ): Uri? = withContext(Dispatchers.IO) {
        try {
            val jsonContent = repository.exportDatabaseToJson(context)
            val root = JSONObject(jsonContent)
            root.put("format", "THEBIG_TB_ZIP")
            root.put("version", 10)
            root.put("type", "FULL")

            val allTeams = repository.getAllTeamsOnce()
            val crestsToZip = mutableListOf<Pair<String, File>>()

            for (team in allTeams) {
                if (team.customShieldUri != null) {
                    try {
                        val uri = Uri.parse(team.customShieldUri)
                        val path = uri.path
                        if (path != null) {
                            val file = File(path)
                            if (file.exists()) {
                                val entryName = "crests/shield_team_${team.id}.png"
                                crestsToZip.add(entryName to file)
                            }
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }

            val fileName = "TheBiG_Full_Backup.tb"
            val exportDir = File(context.cacheDir, "backups").apply { if (!exists()) mkdirs() }
            val zipFile = File(exportDir, fileName)

            writeTbZipFile(zipFile, root.toString(2), crestsToZip)

            saveFileToPublicDownloadsTheBiG(context, fileName, "application/octet-stream") { out ->
                FileInputStream(zipFile).use { it.copyTo(out) }
            }

            FileProvider.getUriForFile(
                context,
                "com.aistudio.thebig.ftbol.fileprovider",
                zipFile
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Exports a single team roster and crest to .tb file.
     */
    suspend fun exportSingleTeamTbFile(
        context: Context,
        repository: TheBiGRepository,
        teamId: Long
    ): Uri? = withContext(Dispatchers.IO) {
        try {
            val allTeams = repository.getAllTeamsOnce()
            val team = allTeams.find { tm -> tm.id == teamId } ?: return@withContext null
            val players = repository.getPlayersForTeamOnce(teamId)

            val root = JSONObject()
            root.put("format", "THEBIG_TB_ZIP")
            root.put("version", 10)
            root.put("type", "SINGLE_TEAM")
            root.put("timestamp", System.currentTimeMillis())

            val teamObj = JSONObject().apply {
                put("id", team.id)
                put("name", team.name)
                put("shortName", team.shortName)
                put("shieldVectorIndex", team.shieldVectorIndex)
                put("shieldPrimaryColorHex", team.shieldPrimaryColorHex)
                put("primaryColorHex", team.primaryColorHex)
                put("secondaryColorHex", team.secondaryColorHex)
                put("borderColorHex", team.borderColorHex)
                put("jerseyPattern", team.jerseyPattern)
                put("goalkeeperColorHex", team.goalkeeperColorHex)
                val shieldB64 = fileOrUriToBase64(context, team.customShieldUri)
                if (shieldB64 != null) {
                    put("customShieldBase64", shieldB64)
                }
            }
            root.put("team", teamObj)

            val playersArr = JSONArray()
            for (p in players) {
                val pObj = JSONObject().apply {
                    put("name", p.name)
                    put("dorsal", p.dorsal)
                    put("isGoalkeeper", p.isGoalkeeper)
                    put("isCaptain", p.isCaptain)
                    val photoB64 = fileOrUriToBase64(context, p.photoUri)
                    if (photoB64 != null) {
                        put("photoBase64", photoB64)
                    }
                }
                playersArr.put(pObj)
            }
            root.put("players", playersArr)

            val crestsToZip = mutableListOf<Pair<String, File>>()
            if (team.customShieldUri != null) {
                try {
                    val uri = Uri.parse(team.customShieldUri)
                    val path = uri.path
                    if (path != null) {
                        val file = File(path)
                        if (file.exists()) {
                            crestsToZip.add("crests/shield_team_${team.id}.png" to file)
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            val sanitizedName = team.name.replace("[^a-zA-Z0-9_-]".toRegex(), "_")
            val fileName = "Club_${sanitizedName}_TheBiG.tb"
            val exportDir = File(context.cacheDir, "backups").apply { if (!exists()) mkdirs() }
            val zipFile = File(exportDir, fileName)

            writeTbZipFile(zipFile, root.toString(2), crestsToZip)

            saveFileToPublicDownloadsTheBiG(context, fileName, "application/octet-stream") { out ->
                FileInputStream(zipFile).use { it.copyTo(out) }
            }

            FileProvider.getUriForFile(
                context,
                "com.aistudio.thebig.ftbol.fileprovider",
                zipFile
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun writeTbZipFile(
        destFile: File,
        jsonContent: String,
        crests: List<Pair<String, File>>
    ) {
        ZipOutputStream(FileOutputStream(destFile)).use { zos ->
            val jsonEntry = ZipEntry("data.json")
            zos.putNextEntry(jsonEntry)
            zos.write(jsonContent.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            for ((entryName, file) in crests) {
                if (file.exists()) {
                    val crestEntry = ZipEntry(entryName)
                    zos.putNextEntry(crestEntry)
                    FileInputStream(file).use { fis ->
                        fis.copyTo(zos)
                    }
                    zos.closeEntry()
                }
            }
        }
    }

    /**
     * Checks if a .tb raw content string contains conflicting team or tournament names.
     */
    suspend fun checkConflicts(
        repository: TheBiGRepository,
        tbContent: String
    ): ConflictCheckResult = withContext(Dispatchers.IO) {
        try {
            val jsonStr = extractJsonFromTbContent(tbContent)
            val root = JSONObject(jsonStr)

            val existingTeams = repository.getAllTeamsOnce().map { tm -> tm.name.trim().lowercase() }.toSet()
            val existingTourneys = repository.getAllTournamentsOnce().map { tr -> tr.name.trim().lowercase() }.toSet()

            val dupTeams = mutableListOf<String>()
            val dupTourneys = mutableListOf<String>()

            if (root.has("tournament")) {
                val tName = root.getJSONObject("tournament").getString("name")
                if (existingTourneys.contains(tName.trim().lowercase())) {
                    dupTourneys.add(tName)
                }
            }
            if (root.has("tournaments")) {
                val tArr = root.getJSONArray("tournaments")
                for (i in 0 until tArr.length()) {
                    val tName = tArr.getJSONObject(i).getString("name")
                    if (existingTourneys.contains(tName.trim().lowercase())) {
                        dupTourneys.add(tName)
                    }
                }
            }

            if (root.has("team")) {
                val tName = root.getJSONObject("team").getString("name")
                if (existingTeams.contains(tName.trim().lowercase())) {
                    dupTeams.add(tName)
                }
            }
            if (root.has("teams")) {
                val tArr = root.getJSONArray("teams")
                for (i in 0 until tArr.length()) {
                    val tName = tArr.getJSONObject(i).getString("name")
                    if (existingTeams.contains(tName.trim().lowercase())) {
                        dupTeams.add(tName)
                    }
                }
            }

            ConflictCheckResult(
                hasConflict = dupTeams.isNotEmpty() || dupTourneys.isNotEmpty(),
                duplicateTeamNames = dupTeams,
                duplicateTournamentNames = dupTourneys
            )
        } catch (_: Exception) {
            ConflictCheckResult(hasConflict = false)
        }
    }

    /**
     * Extracts json content either from a plain string or raw bytes (ZIP container).
     */
    fun extractJsonFromTbContent(tbContent: String): String {
        val trimmed = tbContent.trim()
        if (trimmed.startsWith("{")) return trimmed
        if (trimmed.startsWith(QR_GZ_PREFIX)) {
            return decompressQrPayload(trimmed) ?: trimmed
        }

        try {
            val bytes = Base64.decode(trimmed, Base64.DEFAULT)
            if (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) {
                ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (entry.name == "data.json") {
                            return zis.bufferedReader(Charsets.UTF_8).readText()
                        }
                        entry = zis.nextEntry
                    }
                }
            }
        } catch (_: Exception) {
        }
        return trimmed
    }

    /**
     * Imports from dedicated .tb file content with conflict resolution (OVERWRITE or CREATE_COPY).
     */
    suspend fun importTbFileContent(
        context: Context,
        repository: TheBiGRepository,
        tbContent: String,
        conflictResolution: ConflictResolution = ConflictResolution.OVERWRITE
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val jsonStr = extractJsonFromTbContent(tbContent)
            val root = JSONObject(jsonStr)

            if (conflictResolution == ConflictResolution.CREATE_COPY) {
                val existingTeams = repository.getAllTeamsOnce().map { tm -> tm.name.trim().lowercase() }.toSet()
                val existingTourneys = repository.getAllTournamentsOnce().map { tr -> tr.name.trim().lowercase() }.toSet()

                if (root.has("tournament")) {
                    val tObj = root.getJSONObject("tournament")
                    val orig = tObj.getString("name")
                    if (existingTourneys.contains(orig.trim().lowercase())) {
                        tObj.put("name", "$orig (Copia)")
                    }
                }
                if (root.has("tournaments")) {
                    val tArr = root.getJSONArray("tournaments")
                    for (i in 0 until tArr.length()) {
                        val tObj = tArr.getJSONObject(i)
                        val orig = tObj.getString("name")
                        if (existingTourneys.contains(orig.trim().lowercase())) {
                            tObj.put("name", "$orig (Copia)")
                        }
                    }
                }
                if (root.has("team")) {
                    val tObj = root.getJSONObject("team")
                    val orig = tObj.getString("name")
                    if (existingTeams.contains(orig.trim().lowercase())) {
                        tObj.put("name", "$orig (Copia)")
                    }
                }
                if (root.has("teams")) {
                    val tArr = root.getJSONArray("teams")
                    for (i in 0 until tArr.length()) {
                        val tObj = tArr.getJSONObject(i)
                        val orig = tObj.getString("name")
                        if (existingTeams.contains(orig.trim().lowercase())) {
                            tObj.put("name", "$orig (Copia)")
                        }
                    }
                }
            }

            // Extract any custom shield images if present
            val teamArr = root.optJSONArray("teams")
            if (teamArr != null) {
                for (i in 0 until teamArr.length()) {
                    val tmObj = teamArr.getJSONObject(i)
                    if (tmObj.has("customShieldBase64")) {
                        val base64Str = tmObj.getString("customShieldBase64")
                        val fileUri = base64ToFileUri(context, base64Str, "team_shields", "imported_shield")
                        if (fileUri != null) {
                            tmObj.put("customShieldUri", fileUri)
                        }
                    }
                }
            }

            // Extract any player photos Base64 if present
            val playerArr = root.optJSONArray("players")
            if (playerArr != null) {
                for (i in 0 until playerArr.length()) {
                    val pObj = playerArr.getJSONObject(i)
                    if (pObj.has("photoBase64")) {
                        val base64Str = pObj.getString("photoBase64")
                        val fileUri = base64ToFileUri(context, base64Str, "player_photos", "imported_player")
                        if (fileUri != null) {
                            pObj.put("photoUri", fileUri)
                        }
                    }
                }
            }

            // Handle SINGLE_TEAM import directly
            if (root.optString("type") == "SINGLE_TEAM" && root.has("team")) {
                val teamObj = root.getJSONObject("team")
                val customShield = if (teamObj.has("customShieldBase64")) {
                    base64ToFileUri(context, teamObj.getString("customShieldBase64"), "team_shields", "imported_shield")
                } else if (teamObj.has("customShieldUri")) teamObj.getString("customShieldUri") else null

                val teamId = repository.saveTeam(
                    Team(
                        name = teamObj.getString("name"),
                        shortName = teamObj.getString("shortName"),
                        shieldVectorIndex = teamObj.optInt("shieldVectorIndex", 0),
                        shieldPrimaryColorHex = teamObj.optString("shieldPrimaryColorHex", "#F59E0B"),
                        primaryColorHex = teamObj.optString("primaryColorHex", "#0284C7"),
                        secondaryColorHex = teamObj.optString("secondaryColorHex", "#0F172A"),
                        borderColorHex = teamObj.optString("borderColorHex", "#FFFFFF"),
                        jerseyPattern = teamObj.optString("jerseyPattern", "STRIPES_VERTICAL"),
                        goalkeeperColorHex = teamObj.optString("goalkeeperColorHex", "#10B981"),
                        customShieldUri = customShield
                    )
                )
                val playersArr = root.optJSONArray("players")
                if (playersArr != null) {
                    for (j in 0 until playersArr.length()) {
                        val pObj = playersArr.getJSONObject(j)
                        val pPhoto = if (pObj.has("photoBase64")) {
                            base64ToFileUri(context, pObj.getString("photoBase64"), "player_photos", "imported_player")
                        } else if (pObj.has("photoUri")) pObj.getString("photoUri") else null

                        repository.savePlayer(
                            Player(
                                teamId = teamId,
                                name = pObj.getString("name"),
                                dorsal = pObj.getInt("dorsal"),
                                isGoalkeeper = pObj.optBoolean("isGoalkeeper", false),
                                isCaptain = pObj.optBoolean("isCaptain", false),
                                photoUri = pPhoto
                            )
                        )
                    }
                }
                return@withContext true
            }

            repository.importDatabaseFromJson(root.toString())
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * Reads text/JSON content directly from a file Uri (supporting raw JSON, Base64, and .tb ZIP archives).
     */
    fun readTbContentFromUri(context: Context, uri: Uri): String {
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return ""
            if (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) {
                ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        if (entry.name == "data.json") {
                            return zis.bufferedReader(Charsets.UTF_8).readText()
                        }
                        entry = zis.nextEntry
                    }
                }
            }
            val rawStr = String(bytes, Charsets.UTF_8).trim()
            if (rawStr.startsWith("{")) return rawStr
            try {
                val decoded = Base64.decode(rawStr, Base64.DEFAULT)
                if (decoded.size >= 4 && decoded[0] == 0x50.toByte() && decoded[1] == 0x4B.toByte()) {
                    ZipInputStream(ByteArrayInputStream(decoded)).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            if (entry.name == "data.json") {
                                return zis.bufferedReader(Charsets.UTF_8).readText()
                            }
                            entry = zis.nextEntry
                        }
                    }
                }
                val decStr = String(decoded, Charsets.UTF_8).trim()
                if (decStr.startsWith("{")) return decStr
            } catch (_: Exception) {
            }
            return rawStr
        } catch (e: Exception) {
            e.printStackTrace()
            return ""
        }
    }

    /**
     * Shares the exported .tb file via standard Android share sheet.
     */
    fun shareTbFile(context: Context, fileUri: Uri, tournamentName: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, fileUri)
            putExtra(Intent.EXTRA_SUBJECT, "Copia de Seguridad TheBiG (.tb) - $tournamentName")
            putExtra(Intent.EXTRA_TEXT, "Archivo exclusivo de respaldo .tb de TheBiG para $tournamentName.")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Compartir Archivo .tb en TheBiG"))
    }
}
