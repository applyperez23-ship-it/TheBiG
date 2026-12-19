package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.example.data.local.entity.Match
import com.example.data.local.entity.Player
import com.example.data.local.entity.Team
import com.example.data.local.entity.Tournament
import com.example.domain.rules.CardDebtorStat
import com.example.domain.rules.ScorerStat
import com.example.domain.rules.TeamStanding
import com.example.domain.rules.TournamentScheduler
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

object GraphicCardGenerator {

    private const val CARD_SIZE = 1080

    /**
     * Generates a 1080x1080 px Instagram feed card for the Standings Table.
     */
    fun generateStandingsBitmap(tournament: Tournament, standings: List<TeamStanding>, context: Context? = null): Bitmap {
        val headerY = 250f
        val rowHeight = 66f
        val requiredHeight = max(CARD_SIZE, (headerY + 120f + standings.size * rowHeight + 90f).toInt())
        val bitmap = Bitmap.createBitmap(CARD_SIZE, requiredHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        drawInstagramBackground(canvas)
        drawWatermarkAndBranding(canvas, tournament.name, "TABLA DE POSICIONES • EDICIÓN ${tournament.edition.uppercase()}")

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Table Header Bar
        paint.color = Color.parseColor("#1E293B")
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(RectF(60f, headerY, 1020f, headerY + 54f), 12f, 12f, paint)

        paint.color = Color.parseColor("#94A3B8")
        paint.textSize = 24f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)

        canvas.drawText("POS", 80f, headerY + 36f, paint)
        canvas.drawText("EQUIPO", 170f, headerY + 36f, paint)
        canvas.drawText("PJ", 600f, headerY + 36f, paint)
        canvas.drawText("PG", 670f, headerY + 36f, paint)
        canvas.drawText("PE", 740f, headerY + 36f, paint)
        canvas.drawText("PP", 810f, headerY + 36f, paint)
        canvas.drawText("DG", 880f, headerY + 36f, paint)
        paint.color = Color.parseColor("#F59E0B")
        canvas.drawText("PTS", 950f, headerY + 36f, paint)

        // Draw ALL rows (no truncation)
        var rowY = headerY + 70f
        standings.forEachIndexed { index, item ->
            paint.color = if (index % 2 == 0) Color.parseColor("#151D2A") else Color.parseColor("#0F172A")
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(RectF(60f, rowY, 1020f, rowY + 56f), 8f, 8f, paint)

            paint.color = if (index == 0) Color.parseColor("#F59E0B") else Color.WHITE
            paint.textSize = 26f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("${index + 1}", 90f, rowY + 38f, paint)

            TeamCrestHelper.drawTeamShieldOnAndroidCanvas(
                canvas = canvas,
                cx = 190f,
                cy = rowY + 28f,
                radius = 18f,
                team = item.team,
                context = context
            )

            paint.color = Color.WHITE
            paint.textSize = 25f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            val truncatedName = if (item.team.name.length > 20) item.team.name.substring(0, 18) + "…" else item.team.name
            canvas.drawText(truncatedName, 220f, rowY + 37f, paint)

            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            paint.color = Color.parseColor("#CBD5E1")
            paint.textSize = 23f
            canvas.drawText("${item.pj}", 605f, rowY + 37f, paint)
            canvas.drawText("${item.pg}", 675f, rowY + 37f, paint)
            canvas.drawText("${item.pe}", 745f, rowY + 37f, paint)
            canvas.drawText("${item.pp}", 815f, rowY + 37f, paint)
            canvas.drawText("${item.dg}", 885f, rowY + 37f, paint)

            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.color = Color.parseColor("#F59E0B")
            paint.textSize = 26f
            canvas.drawText("${item.pts}", 955f, rowY + 38f, paint)

            rowY += rowHeight
        }

        drawFooterBrand(canvas)
        return bitmap
    }

    /**
     * Generates a 1080x1080 px Instagram feed card for the Matches (Partidos).
     */
    fun generateFixtureBitmap(
        tournament: Tournament,
        matches: List<Match>,
        teams: List<Team>,
        context: Context? = null
    ): Bitmap {
        val rowHeight = 104f
        val requiredHeight = max(CARD_SIZE, (235f + matches.size * rowHeight + 90f).toInt())
        val bitmap = Bitmap.createBitmap(CARD_SIZE, requiredHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val teamMap = teams.associateBy { it.id }

        drawInstagramBackground(canvas)
        drawWatermarkAndBranding(canvas, tournament.name, "PARTIDOS OFICIALES • AGENDA COMPLETA")

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        var rowY = 235f
        val displayMatches = matches

        displayMatches.forEach { match ->
            val home = teamMap[match.homeTeamId]
            val away = teamMap[match.awayTeamId]

            // Match Box
            paint.color = Color.parseColor("#151D2A")
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(RectF(60f, rowY, 1020f, rowY + 90f), 14f, 14f, paint)

            // Round badge above or left
            paint.color = Color.parseColor("#38BDF8")
            paint.textSize = 15f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(match.roundName.take(24).uppercase(), 540f, rowY + 20f, paint)

            // Home Team Crest + Name
            if (home != null) {
                TeamCrestHelper.drawTeamShieldOnAndroidCanvas(
                    canvas = canvas,
                    cx = 110f,
                    cy = rowY + 54f,
                    radius = 22f,
                    team = home,
                    context = context
                )
            }
            paint.color = Color.WHITE
            paint.textSize = 24f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textAlign = Paint.Align.RIGHT
            val hName = home?.name?.take(16) ?: "Local"
            canvas.drawText(hName, 455f, rowY + 62f, paint)

            // Score or VS in Center
            paint.textAlign = Paint.Align.CENTER
            paint.color = Color.parseColor("#1E293B")
            canvas.drawRoundRect(RectF(476f, rowY + 30f, 604f, rowY + 78f), 10f, 10f, paint)

            if (match.status == "SCHEDULED") {
                paint.color = Color.parseColor("#38BDF8")
                paint.textSize = 22f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                canvas.drawText("VS", 540f, rowY + 62f, paint)
            } else {
                paint.color = Color.parseColor("#F59E0B")
                paint.textSize = 26f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                canvas.drawText("${match.homeScore} - ${match.awayScore}", 540f, rowY + 63f, paint)
            }

            // Away Team Crest + Name
            if (away != null) {
                TeamCrestHelper.drawTeamShieldOnAndroidCanvas(
                    canvas = canvas,
                    cx = 970f,
                    cy = rowY + 54f,
                    radius = 22f,
                    team = away,
                    context = context
                )
            }
            paint.color = Color.WHITE
            paint.textSize = 24f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textAlign = Paint.Align.LEFT
            val aName = away?.name?.take(16) ?: "Visitante"
            canvas.drawText(aName, 625f, rowY + 62f, paint)

            rowY += 104f
        }

        paint.textAlign = Paint.Align.LEFT
        drawFooterBrand(canvas)
        return bitmap
    }

    /**
     * Generates a 1080x1080 px Instagram feed card for the Top Scorers.
     */
    fun generateScorersBitmap(tournament: Tournament, scorers: List<ScorerStat>, context: Context? = null): Bitmap {
        val rowHeight = 90f
        val requiredHeight = max(CARD_SIZE, (250f + scorers.size * rowHeight + 90f).toInt())
        val bitmap = Bitmap.createBitmap(CARD_SIZE, requiredHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        drawInstagramBackground(canvas)
        drawWatermarkAndBranding(canvas, tournament.name, "TABLA COMPLETA DE GOLEADORES")

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        var rowY = 250f

        scorers.forEachIndexed { index, stat ->
            paint.color = if (index == 0) Color.parseColor("#1E2A3A") else Color.parseColor("#151D2A")
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(RectF(80f, rowY, 1000f, rowY + 76f), 14f, 14f, paint)

            paint.color = if (index == 0) Color.parseColor("#F59E0B") else Color.WHITE
            paint.textSize = 30f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("${index + 1}", 105f, rowY + 48f, paint)

            TeamCrestHelper.drawTeamShieldOnAndroidCanvas(
                canvas = canvas,
                cx = 175f,
                cy = rowY + 38f,
                radius = 20f,
                team = stat.team,
                context = context
            )

            paint.color = Color.WHITE
            paint.textSize = 27f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText(stat.player.name, 212f, rowY + 42f, paint)

            paint.color = Color.parseColor("#94A3B8")
            paint.textSize = 20f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            canvas.drawText(stat.team.name, 212f, rowY + 66f, paint)

            paint.color = Color.parseColor("#F59E0B")
            paint.textSize = 34f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textAlign = Paint.Align.RIGHT
            canvas.drawText("${stat.goals} G", 975f, rowY + 48f, paint)
            paint.textAlign = Paint.Align.LEFT

            rowY += rowHeight
        }

        drawFooterBrand(canvas)
        return bitmap
    }

enum class ChampionDesignMode {
    CENTERED_CONTAINED,
    SPLIT_HALF,
    FULL_BACKGROUND
}

    /**
     * Generates the Official 1080x1080 px Champion Frame (Cuadro del Campeón):
     * 3 customizable design modes (Centered-Contained, Split-Half, Full-Background)
     * using fast hardware-style ColorMatrix filter and clean minimalist team styling.
     */
    fun generateChampionFrameBitmap(
        tournament: Tournament,
        championTeam: Team,
        players: List<Player>,
        customPhoto: Bitmap? = null,
        designMode: ChampionDesignMode = ChampionDesignMode.CENTERED_CONTAINED,
        context: Context? = null,
        applyVibrantFilter: Boolean = false,
        photoOpacity: Float = 1f
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(CARD_SIZE, CARD_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val teamPrimary = try { Color.parseColor(championTeam.primaryColorHex) } catch (_: Exception) { Color.parseColor("#F59E0B") }
        val teamSecondary = try { Color.parseColor(championTeam.secondaryColorHex) } catch (_: Exception) { Color.parseColor("#0F172A") }

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val gradient = LinearGradient(
            0f, 0f, CARD_SIZE.toFloat(), CARD_SIZE.toFloat(),
            intArrayOf(Color.parseColor("#090D16"), teamSecondary, Color.parseColor("#0F172A")),
            null,
            Shader.TileMode.CLAMP
        )
        bgPaint.shader = gradient
        canvas.drawRect(0f, 0f, CARD_SIZE.toFloat(), CARD_SIZE.toFloat(), bgPaint)

        val photoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (photoOpacity.coerceIn(0.15f, 1f) * 255f).toInt()
        }
        if (applyVibrantFilter) {
            val cm = android.graphics.ColorMatrix().apply {
                setSaturation(1.18f)
            }
            photoPaint.colorFilter = android.graphics.ColorMatrixColorFilter(cm)
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        fun drawCenterCropBitmap(bmp: Bitmap, dst: RectF) {
            val srcRatio = bmp.width.toFloat() / bmp.height.coerceAtLeast(1)
            val dstRatio = dst.width() / dst.height().coerceAtLeast(1f)
            val srcRect = if (srcRatio > dstRatio) {
                val cropW = (bmp.height * dstRatio).toInt()
                val left = ((bmp.width - cropW) / 2).coerceAtLeast(0)
                Rect(left, 0, left + cropW, bmp.height)
            } else {
                val cropH = (bmp.width / dstRatio).toInt()
                val top = ((bmp.height - cropH) / 2).coerceAtLeast(0)
                Rect(0, top, bmp.width, top + cropH)
            }
            canvas.drawBitmap(bmp, srcRect, dst, photoPaint)
        }

        when (designMode) {
            ChampionDesignMode.FULL_BACKGROUND -> {
                if (customPhoto != null) {
                    drawCenterCropBitmap(customPhoto, RectF(0f, 0f, CARD_SIZE.toFloat(), CARD_SIZE.toFloat()))
                    // Subtle top & bottom gradient scrims so the photo stays bright and crisp
                    val scrimPaint = Paint().apply {
                        shader = LinearGradient(
                            0f, 0f, 0f, CARD_SIZE.toFloat(),
                            intArrayOf(Color.argb(170, 9, 13, 22), Color.argb(35, 9, 13, 22), Color.argb(205, 9, 13, 22)),
                            floatArrayOf(0f, 0.45f, 1f),
                            Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawRect(0f, 0f, CARD_SIZE.toFloat(), CARD_SIZE.toFloat(), scrimPaint)
                }
            }
            ChampionDesignMode.SPLIT_HALF -> {
                if (customPhoto != null) {
                    val photoRect = RectF(56f, 225f, 520f, 890f)
                    val clipSave = canvas.save()
                    val clipPath = Path().apply { addRoundRect(photoRect, 24f, 24f, Path.Direction.CW) }
                    canvas.clipPath(clipPath)
                    drawCenterCropBitmap(customPhoto, photoRect)
                    canvas.restoreToCount(clipSave)
                } else {
                    TeamCrestHelper.drawTeamShieldOnAndroidCanvas(canvas, 290f, 540f, 155f, championTeam, context)
                }
            }
            ChampionDesignMode.CENTERED_CONTAINED -> {
                // Handled below
            }
        }

        // Minimalist Team Accent Border Frame
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 10f
            color = teamPrimary
        }
        canvas.drawRoundRect(RectF(28f, 28f, 1052f, 1052f), 28f, 28f, framePaint)

        // Header
        paint.color = Color.parseColor("#F59E0B")
        paint.textSize = 30f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("★ CAMPEÓN OFICIAL ★", 540f, 104f, paint)

        paint.color = Color.WHITE
        paint.textSize = 42f
        canvas.drawText(tournament.name.uppercase(), 540f, 156f, paint)

        paint.color = Color.parseColor("#CBD5E1")
        paint.textSize = 20f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        canvas.drawText("EDICIÓN ${tournament.edition.uppercase()} • THEBIG FÚTBOL", 540f, 192f, paint)

        if (designMode == ChampionDesignMode.SPLIT_HALF) {
            paint.color = teamPrimary
            paint.textSize = 36f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textAlign = Paint.Align.LEFT
            canvas.drawText(championTeam.name.uppercase().take(18), 556f, 275f, paint)

            paint.color = Color.WHITE
            paint.textSize = 20f
            canvas.drawText("PLANTILLA CAMPEONA", 556f, 315f, paint)

            val splitStep = if (players.size > 15) 26f else 34f
            paint.textSize = if (players.size > 15) 17f else 20f
            var curY = 355f
            players.forEach { p ->
                if (p.isCaptain) {
                    paint.color = Color.parseColor("#F59E0B")
                    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    canvas.drawText("#${p.number} ${p.name.take(20)} (C)", 556f, curY, paint)
                } else {
                    paint.color = Color.parseColor("#F8FAFC")
                    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                    canvas.drawText("#${p.number} ${p.name.take(22)}", 556f, curY, paint)
                }
                curY += splitStep
            }
        } else {
            val crestCenterY = 365f
            if (customPhoto != null && designMode == ChampionDesignMode.CENTERED_CONTAINED) {
                val destRect = RectF(365f, crestCenterY - 135f, 715f, crestCenterY + 135f)
                val save = canvas.save()
                val clip = Path().apply { addRoundRect(destRect, 24f, 24f, Path.Direction.CW) }
                canvas.clipPath(clip)
                drawCenterCropBitmap(customPhoto, destRect)
                canvas.restoreToCount(save)
                // Small crest badge in bottom-right corner of photo
                TeamCrestHelper.drawTeamShieldOnAndroidCanvas(canvas, 695f, crestCenterY + 115f, 38f, championTeam, context)
            } else {
                TeamCrestHelper.drawTeamShieldOnAndroidCanvas(canvas, 540f, crestCenterY, 102f, championTeam, context)
            }

            paint.color = Color.parseColor("#F59E0B")
            paint.textSize = 44f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(championTeam.name.uppercase(), 540f, 548f, paint)

            paint.color = Color.WHITE
            paint.textSize = 22f
            canvas.drawText("PLANTILLA CAMPEONA", 540f, 592f, paint)

            val col1X = 120f
            val col2X = 570f
            val pY = 634f
            val half = (players.size + 1) / 2
            val rowStep = if (half > 9) 30f else 36f
            paint.textAlign = Paint.Align.LEFT
            paint.textSize = if (half > 9) 18f else 21f

            players.forEachIndexed { i, p ->
                val curX = if (i < half) col1X else col2X
                val curPlayerY = if (i < half) pY + (i * rowStep) else pY + ((i - half) * rowStep)
                if (p.isCaptain) {
                    paint.color = Color.parseColor("#F59E0B")
                    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    canvas.drawText("#${p.number} ${p.name.take(18)} (C)", curX, curPlayerY, paint)
                } else {
                    paint.color = Color.parseColor("#F8FAFC")
                    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                    canvas.drawText("#${p.number} ${p.name.take(20)}", curX, curPlayerY, paint)
                }
            }
        }

        paint.textAlign = Paint.Align.RIGHT
        paint.color = Color.argb(150, 248, 250, 252)
        paint.textSize = 18f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("TheBiG • ${ChampionAwardInfo.getCurrentMonthYearSpanish()}", 1020f, 1020f, paint)

        return bitmap
    }

    private fun drawInstagramBackground(canvas: Canvas) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val shader = LinearGradient(
            0f, 0f, 0f, CARD_SIZE.toFloat(),
            intArrayOf(Color.parseColor("#0B1120"), Color.parseColor("#0284C7").let { Color.argb(40, 2, 132, 199) }, Color.parseColor("#0B1120")),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        bgPaint.shader = shader
        canvas.drawRect(0f, 0f, CARD_SIZE.toFloat(), CARD_SIZE.toFloat(), bgPaint)

        // Subtle tech grid lines
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        linePaint.color = Color.parseColor("#1E293B")
        linePaint.strokeWidth = 2f
        canvas.drawRoundRect(RectF(40f, 40f, 1040f, 1040f), 24f, 24f, linePaint)
    }

    private fun drawWatermarkAndBranding(canvas: Canvas, title: String, subtitle: String) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // "TheBiG" Top Logo
        paint.color = Color.parseColor("#38BDF8")
        paint.textSize = 34f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText("TheBiG", 70f, 100f, paint)

        paint.color = Color.WHITE
        paint.textSize = 42f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText(title.uppercase(), 70f, 160f, paint)

        paint.color = Color.parseColor("#94A3B8")
        paint.textSize = 22f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        canvas.drawText(subtitle, 70f, 200f, paint)
    }

    private fun drawFooterBrand(canvas: Canvas) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = Color.parseColor("#64748B")
        paint.textSize = 20f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("TheBiG • Plataforma Oficial", 540f, 1010f, paint)
    }

    private fun drawVectorShield(canvas: Canvas, cx: Float, cy: Float, radius: Float, team: Team) {
        TeamCrestHelper.drawTeamShieldOnAndroidCanvas(canvas, cx, cy, radius, team)
    }

    /**
     * Saves bitmap to app cache and opens native Android Share sheet.
     */
    fun shareBitmap(
        context: Context,
        bitmap: Bitmap,
        title: String,
        exportType: String = "card",
        entityId: String = "0"
    ) {
        var defensiveCopy: Bitmap? = null
        try {
            defensiveCopy = bitmap.copy(bitmap.config ?: Bitmap.Config.ARGB_8888, false)
            val cachePath = File(context.cacheDir, "images").apply { mkdirs() }
            // Prune stale temp exports older than 24h
            val cutoff = System.currentTimeMillis() - 86_400_000L
            cachePath.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }

            val safeType = exportType.replace("[^a-zA-Z0-9_-]".toRegex(), "_")
            val safeId = entityId.replace("[^a-zA-Z0-9_-]".toRegex(), "_")
            val file = File(cachePath, "thebig_${safeType}_${safeId}_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { stream ->
                defensiveCopy.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }

            val contentUri = FileProvider.getUriForFile(
                context,
                "com.aistudio.thebig.ftbol.fileprovider",
                file
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, "$title\nTorneo oficial gestionado con TheBiG")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Compartir Imagen"))
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            if (defensiveCopy != null && !defensiveCopy.isRecycled) {
                defensiveCopy.recycle()
            }
        }
    }

    fun generateStandingsInstagramBitmap(tournament: Tournament, standings: List<TeamStanding>, context: Context? = null): Bitmap =
        generateStandingsBitmap(tournament, standings, context)

    fun generateFixtureInstagramBitmap(
        tournament: Tournament,
        matches: List<Match>,
        teamMap: Map<Long, Team>,
        context: Context? = null
    ): Bitmap = generateFixtureBitmap(tournament, matches, teamMap.values.toList(), context)

    fun generateScorersInstagramBitmap(tournament: Tournament, scorers: List<ScorerStat>): Bitmap =
        generateScorersBitmap(tournament, scorers)

    /**
     * Generates a single unified leaders and tournament statistics card:
     * - Top Scorers (Pichichi)
     * - Top Assisters
     * - Best Goalkeepers (Valla menos vencida)
     * - Team Goals
     * - Auto-calculated MVP badge in corner based on actual tournament statistics
     */
    fun generateUnifiedLeadersBitmap(
        tournament: Tournament,
        scorers: List<ScorerStat>,
        assisters: List<com.example.domain.rules.AssisterStat>,
        goalkeepers: List<com.example.domain.rules.GoalkeeperStat>,
        standings: List<TeamStanding>,
        context: Context? = null,
        cardDebtors: List<CardDebtorStat> = emptyList()
    ): Bitmap {
        val teamGoalsList = standings.sortedByDescending { it.gf }
        val rowH = 56f
        val row1MaxItems = max(max(scorers.size, assisters.size), 1)
        val row2MaxItems = max(max(goalkeepers.size, teamGoalsList.size), 1)
        val section1H = 74f + row1MaxItems * rowH + 22f
        val section2H = 74f + row2MaxItems * rowH + 22f
        val debtorsH = if (cardDebtors.isNotEmpty()) 74f + cardDebtors.size * rowH + 24f else 0f
        val totalHeight = max(CARD_SIZE, (230f + section1H + 30f + section2H + (if (debtorsH > 0f) 30f + debtorsH else 0f) + 90f).toInt())

        val bitmap = Bitmap.createBitmap(CARD_SIZE, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        drawInstagramBackground(canvas)
        drawWatermarkAndBranding(canvas, tournament.name, "LÍDERES COMPLETOS • ${tournament.edition.uppercase()}")

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Key strictly by player.id (Long) to avoid data-class hash collisions across state updates
        data class MvpCandidate(val player: Player, val team: Team, val score: Double)
        val candidateScores = mutableMapOf<Long, MvpCandidate>()
        scorers.forEach { s ->
            val prev = candidateScores[s.player.id]?.score ?: 0.0
            candidateScores[s.player.id] = MvpCandidate(s.player, s.team, prev + s.goals * 2.0)
        }
        assisters.forEach { a ->
            val prev = candidateScores[a.player.id]?.score ?: 0.0
            candidateScores[a.player.id] = MvpCandidate(a.player, a.team, prev + a.assists * 1.5)
        }
        goalkeepers.forEach { g ->
            val prev = candidateScores[g.player.id]?.score ?: 0.0
            val gkBonus = if (g.coefficient <= 1.0 && g.matchesPlayed >= 2) 3.0 else 1.0
            candidateScores[g.player.id] = MvpCandidate(g.player, g.team, prev + gkBonus)
        }
        val topMvpEntry = candidateScores.values.maxByOrNull { it.score }

        val mvpBoxRect = RectF(660f, 60f, 1020f, 190f)
        paint.color = Color.parseColor("#1E1B4B")
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(mvpBoxRect, 16f, 16f, paint)
        paint.color = Color.parseColor("#F59E0B")
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        canvas.drawRoundRect(mvpBoxRect, 16f, 16f, paint)

        paint.style = Paint.Style.FILL
        paint.textSize = 20f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        canvas.drawText("★ MVP DEL TORNEO ★", 680f, 96f, paint)
        paint.color = Color.WHITE
        paint.textSize = 24f
        canvas.drawText((topMvpEntry?.player?.name ?: "En disputa").take(18), 680f, 134f, paint)
        paint.color = Color.parseColor("#94A3B8")
        paint.textSize = 18f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        canvas.drawText(topMvpEntry?.team?.name ?: "", 680f, 166f, paint)

        data class LeaderRow(val title: String, val team: Team?, val sub: String, val metric: String, val dimmed: Boolean = false)

        fun drawSection(title: String, left: Float, top: Float, right: Float, bottom: Float, items: List<LeaderRow>) {
            paint.color = Color.parseColor("#151D2A")
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(RectF(left, top, right, bottom), 16f, 16f, paint)

            paint.color = Color.parseColor("#F59E0B")
            paint.textSize = 22f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText(title, left + 20f, top + 40f, paint)

            if (items.isEmpty()) {
                paint.color = Color.parseColor("#64748B")
                paint.textSize = 18f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                canvas.drawText("Sin registros aún", left + 20f, top + 84f, paint)
                return
            }

            var y = top + 82f
            // Full list — ZERO truncation
            items.forEachIndexed { idx, row ->
                val textAlpha = if (row.dimmed) 130 else 255
                paint.color = if (idx == 0 && !row.dimmed) Color.parseColor("#F59E0B") else Color.argb(textAlpha, 148, 163, 184)
                paint.textSize = 19f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                canvas.drawText("${idx + 1}.", left + 18f, y, paint)

                if (row.team != null) {
                    TeamCrestHelper.drawTeamShieldOnAndroidCanvas(
                        canvas = canvas,
                        cx = left + 62f,
                        cy = y - 6f,
                        radius = 14f,
                        team = row.team,
                        context = context
                    )
                }

                val nameStartX = if (row.team != null) left + 86f else left + 50f
                paint.color = Color.argb(textAlpha, 255, 255, 255)
                paint.textSize = 20f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                canvas.drawText(row.title.take(18), nameStartX, y, paint)

                if (row.sub.isNotBlank()) {
                    paint.color = Color.argb(textAlpha, 148, 163, 184)
                    paint.textSize = 13f
                    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                    canvas.drawText(row.sub.take(22), nameStartX, y + 18f, paint)
                }

                paint.color = Color.argb(textAlpha, 245, 158, 11)
                paint.textSize = 19f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                paint.textAlign = Paint.Align.RIGHT
                canvas.drawText(row.metric, right - 18f, y + 2f, paint)
                paint.textAlign = Paint.Align.LEFT

                y += rowH
            }
        }

        val col1Left = 60f
        val col1Right = 520f
        val col2Left = 560f
        val col2Right = 1020f

        val row1Top = 230f
        val row1Bottom = row1Top + section1H
        drawSection(
            "⚽ GOLEADORES (${scorers.size})",
            col1Left, row1Top, col1Right, row1Bottom,
            scorers.map { LeaderRow(it.player.name, it.team, it.team.name, "${it.goals} G") }
        )
        drawSection(
            "🎯 ASISTIDORES (${assisters.size})",
            col2Left, row1Top, col2Right, row1Bottom,
            assisters.map { LeaderRow(it.player.name, it.team, it.team.name, "${it.assists} A") }
        )

        val row2Top = row1Bottom + 30f
        val row2Bottom = row2Top + section2H
        drawSection(
            "🧤 PORTEROS (${goalkeepers.size})",
            col1Left, row2Top, col1Right, row2Bottom,
            goalkeepers.map {
                val tag = when {
                    it.isReinforced -> "${it.team.name} • Refuerzo"
                    it.isEliminated -> "${it.team.name} • Eliminado"
                    else -> it.team.name
                }
                LeaderRow(it.player.name, it.team, tag, "${it.goalsConceded} GC", dimmed = it.isEliminated)
            }
        )
        drawSection(
            "🔥 GOLES POR EQUIPO (${teamGoalsList.size})",
            col2Left, row2Top, col2Right, row2Bottom,
            teamGoalsList.map { LeaderRow(it.team.name, it.team, "${it.pj} PJ", "${it.gf} GF") }
        )

        if (cardDebtors.isNotEmpty()) {
            val row3Top = row2Bottom + 30f
            val row3Bottom = row3Top + debtorsH
            drawSection(
                "🟨🟥 DEUDORES POR TARJETAS (${cardDebtors.size})",
                col1Left, row3Top, col2Right, row3Bottom,
                cardDebtors.map {
                    val sub = "${it.team.name} • ${it.yellowCards}A / ${it.redCards}R"
                    val metric = if (it.pendingFine > 0.0) "Debe $${it.pendingFine.toInt()}" else "Saldado"
                    LeaderRow(it.player.name, it.team, sub, metric, dimmed = it.pendingFine <= 0.0)
                }
            )
        }

        drawFooterBrand(canvas)
        return bitmap
    }

    /**
     * Generates a 1080x1080 px Instagram feed card for the Team Roster / Squad.
     */
    fun generateSquadInstagramBitmap(team: Team, players: List<Player>, context: Context? = null): Bitmap {
        val bitmap = Bitmap.createBitmap(CARD_SIZE, CARD_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        drawInstagramBackground(canvas)
        drawWatermarkAndBranding(canvas, team.name, "PLANTILLA OFICIAL • SQUAD ROSTER")

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Draw Team Crest centered
        TeamCrestHelper.drawTeamShieldOnAndroidCanvas(
            canvas = canvas,
            cx = 120f,
            cy = 130f,
            radius = 42f,
            team = team,
            context = context
        )

        // Player roster grid in 2 columns
        var col1Y = 240f
        var col2Y = 240f
        val displayPlayers = players.take(22)

        displayPlayers.forEachIndexed { idx, player ->
            val isCol1 = idx % 2 == 0
            val left = if (isCol1) 60f else 560f
            val top = if (isCol1) col1Y else col2Y
            val right = if (isCol1) 520f else 1020f
            val bottom = top + 58f

            // Player Card background
            paint.color = if (player.isCaptain) Color.parseColor("#1E2A3A") else Color.parseColor("#151D2A")
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(RectF(left, top, right, bottom), 10f, 10f, paint)

            if (player.isCaptain) {
                paint.color = Color.parseColor("#F59E0B")
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2f
                canvas.drawRoundRect(RectF(left, top, right, bottom), 10f, 10f, paint)
                paint.style = Paint.Style.FILL
            }

            // Dorsal
            paint.color = if (player.isCaptain) Color.parseColor("#F59E0B") else Color.WHITE
            paint.textSize = 24f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("#${player.dorsal}", left + 16f, top + 38f, paint)

            // Name
            paint.color = Color.WHITE
            paint.textSize = 22f
            val pLabel = player.name + if (player.isCaptain) " (C)" else ""
            canvas.drawText(pLabel.take(16), left + 80f, top + 38f, paint)

            // Position Tag
            paint.color = if (player.isGoalkeeper) Color.parseColor("#10B981") else Color.parseColor("#94A3B8")
            paint.textSize = 16f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            canvas.drawText(if (player.isGoalkeeper) "POR" else "CAMPO", right - 75f, top + 36f, paint)

            if (isCol1) col1Y += 66f else col2Y += 66f
        }

        drawFooterBrand(canvas)
        return bitmap
    }

    /**
     * Generates a 1080x1080 HD card depicting the vertical playoff bracket tree (Semifinals -> Finalists -> Grand Final).
     */
    fun generateKnockoutTreeBitmap(
        tournamentName: String,
        matches: List<Match>,
        teams: List<Team>,
        context: Context? = null
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(CARD_SIZE, CARD_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val teamMap = teams.associateBy { it.id }

        drawInstagramBackground(canvas)
        drawWatermarkAndBranding(canvas, tournamentName, "LLAVES DE ELIMINACIÓN DIRECTA")

        val semis = matches.filter { it.roundName.contains("Semi", ignoreCase = true) }
        val grandFinal = matches.filter {
            it.roundName.contains("Final", ignoreCase = true) &&
                !it.roundName.contains("Semi", ignoreCase = true) &&
                !it.roundName.contains("Cuartos", ignoreCase = true) &&
                !it.roundName.contains("Octavos", ignoreCase = true) &&
                !it.roundName.contains("Repechaje", ignoreCase = true)
        }

        val semiGroups = semis.groupBy {
            it.roundName.replace(" - Ida", "", true).replace(" - Vuelta", "", true).trim()
        }.values.toList()
        val semi1Group = semiGroups.getOrNull(0).orEmpty()
        val semi2Group = semiGroups.getOrNull(1).orEmpty()
        val semi1 = semi1Group.firstOrNull()
        val semi2 = semi2Group.firstOrNull()
        val finalMatch = grandFinal.firstOrNull()

        fun winnerOf(m: Match?): Long? {
            if (m == null) return null
            val matchingGroup = when {
                semi1Group.any { it.id == m.id } -> semi1Group
                semi2Group.any { it.id == m.id } -> semi2Group
                grandFinal.any { it.id == m.id } -> grandFinal
                else -> listOf(m)
            }
            return TournamentScheduler.calculateSeriesWinnerId(m.homeTeamId, m.awayTeamId, matchingGroup)
        }

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F59E0B")
            style = Paint.Style.STROKE
            strokeWidth = 6f
            strokeCap = Paint.Cap.ROUND
        }
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#151D2A")
            style = Paint.Style.FILL
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        fun drawSemiBox(match: Match?, cx: Float, topY: Float, fallbackTitle: String) {
            val boxRect = RectF(cx - 210f, topY, cx + 210f, topY + 185f)
            canvas.drawRoundRect(boxRect, 20f, 20f, cardPaint)
            val borderP = Paint(linePaint).apply { strokeWidth = 3f; color = Color.parseColor("#334155") }
            canvas.drawRoundRect(boxRect, 20f, 20f, borderP)

            textPaint.color = Color.parseColor("#38BDF8")
            textPaint.textSize = 20f
            canvas.drawText(match?.roundName?.uppercase() ?: fallbackTitle, cx, topY + 34f, textPaint)

            val home = match?.let { teamMap[it.homeTeamId] }
            val away = match?.let { teamMap[it.awayTeamId] }

            if (home != null) {
                TeamCrestHelper.drawTeamShieldOnAndroidCanvas(canvas, cx - 120f, topY + 95f, 34f, home, context)
            }
            if (away != null) {
                TeamCrestHelper.drawTeamShieldOnAndroidCanvas(canvas, cx + 120f, topY + 95f, 34f, away, context)
            }

            textPaint.color = Color.parseColor("#F59E0B")
            textPaint.textSize = 26f
            val scoreStr = if (match != null && (match.status == "FINISHED" || match.status == "LIVE")) {
                "${match.homeScore} - ${match.awayScore}"
            } else "VS"
            canvas.drawText(scoreStr, cx, topY + 104f, textPaint)

            textPaint.color = Color.WHITE
            textPaint.textSize = 18f
            canvas.drawText(home?.name?.take(12) ?: "TBD", cx - 120f, topY + 158f, textPaint)
            canvas.drawText(away?.name?.take(12) ?: "TBD", cx + 120f, topY + 158f, textPaint)
        }

        // Semifinals row
        drawSemiBox(semi1, 290f, 250f, "SEMIFINAL 1")
        drawSemiBox(semi2, 790f, 250f, "SEMIFINAL 2")

        // Connectors Semis -> Finalists
        canvas.drawLine(290f, 435f, 290f, 515f, linePaint)
        canvas.drawLine(790f, 435f, 790f, 515f, linePaint)

        // Finalist Nodes
        val f1 = winnerOf(semi1)?.let { teamMap[it] } ?: finalMatch?.let { teamMap[it.homeTeamId] }
        val f2 = winnerOf(semi2)?.let { teamMap[it] } ?: finalMatch?.let { teamMap[it.awayTeamId] }

        fun drawCircleNode(team: Team?, cx: Float, cy: Float, label: String) {
            canvas.drawCircle(cx, cy, 56f, cardPaint)
            canvas.drawCircle(cx, cy, 56f, linePaint)
            if (team != null) {
                TeamCrestHelper.drawTeamShieldOnAndroidCanvas(canvas, cx, cy, 38f, team, context)
            } else {
                textPaint.color = Color.parseColor("#F59E0B")
                textPaint.textSize = 40f
                canvas.drawText("?", cx, cy + 14f, textPaint)
            }
            textPaint.color = Color.WHITE
            textPaint.textSize = 20f
            canvas.drawText(team?.name?.take(16) ?: label, cx, cy + 84f, textPaint)
        }

        drawCircleNode(f1, 290f, 570f, "Finalista 1")
        drawCircleNode(f2, 790f, 570f, "Finalista 2")

        // T-Bracket to Grand Final
        canvas.drawLine(290f, 670f, 290f, 705f, linePaint)
        canvas.drawLine(790f, 670f, 790f, 705f, linePaint)
        canvas.drawLine(290f, 705f, 790f, 705f, linePaint)
        canvas.drawLine(540f, 705f, 540f, 745f, linePaint)

        // Champion / Final Box
        val champ = winnerOf(finalMatch)?.let { teamMap[it] }
        val finalRect = RectF(270f, 745f, 810f, 945f)
        canvas.drawRoundRect(finalRect, 24f, 24f, cardPaint)
        canvas.drawRoundRect(finalRect, 24f, 24f, linePaint)

        if (champ != null) {
            TeamCrestHelper.drawTeamShieldOnAndroidCanvas(canvas, 540f, 815f, 46f, champ, context)
            textPaint.color = Color.parseColor("#F59E0B")
            textPaint.textSize = 22f
            canvas.drawText("CAMPEÓN OFICIAL", 540f, 892f, textPaint)
            textPaint.color = Color.WHITE
            textPaint.textSize = 28f
            canvas.drawText(champ.name.uppercase(), 540f, 926f, textPaint)
        } else {
            textPaint.color = Color.parseColor("#F59E0B")
            textPaint.textSize = 30f
            canvas.drawText("GRAN FINAL", 540f, 835f, textPaint)
            textPaint.color = Color.parseColor("#94A3B8")
            textPaint.textSize = 22f
            canvas.drawText(
                if (finalMatch != null) "Partido por disputar" else "Por definir finalistas",
                540f,
                880f,
                textPaint
            )
        }

        drawFooterBrand(canvas)
        return bitmap
    }
}


