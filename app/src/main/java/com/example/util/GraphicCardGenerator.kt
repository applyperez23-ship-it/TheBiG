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
import com.example.domain.rules.ScorerStat
import com.example.domain.rules.TeamStanding
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

object GraphicCardGenerator {

    private const val CARD_SIZE = 1080

    /**
     * Generates a 1080x1080 px Instagram feed card for the Standings Table.
     */
    fun generateStandingsBitmap(tournament: Tournament, standings: List<TeamStanding>, context: Context? = null): Bitmap {
        val bitmap = Bitmap.createBitmap(CARD_SIZE, CARD_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        drawInstagramBackground(canvas)
        drawWatermarkAndBranding(canvas, tournament.name, "TABLA DE POSICIONES • EDICION ${tournament.edition.uppercase()}")

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Table Header Bar
        val headerY = 250f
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

        // Draw Rows (up to 12 teams max for 1080 height)
        var rowY = headerY + 70f
        val displayStandings = standings.take(10)

        displayStandings.forEachIndexed { index, item ->
            // Row card background
            paint.color = if (index % 2 == 0) Color.parseColor("#151D2A") else Color.parseColor("#0F172A")
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(RectF(60f, rowY, 1020f, rowY + 56f), 8f, 8f, paint)

            // Pos
            paint.color = if (index == 0) Color.parseColor("#F59E0B") else Color.WHITE
            paint.textSize = 26f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("${index + 1}", 90f, rowY + 38f, paint)

            // Team Crest (vector or custom) rendered crisp and centered
            TeamCrestHelper.drawTeamShieldOnAndroidCanvas(
                canvas = canvas,
                cx = 190f,
                cy = rowY + 28f,
                radius = 18f,
                team = item.team,
                context = context
            )

            // Team Name
            paint.color = Color.WHITE
            paint.textSize = 25f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            val truncatedName = if (item.team.name.length > 18) item.team.name.substring(0, 16) + ".." else item.team.name
            canvas.drawText(truncatedName, 220f, rowY + 37f, paint)

            // Stats
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            paint.color = Color.parseColor("#CBD5E1")
            paint.textSize = 23f
            canvas.drawText("${item.pj}", 605f, rowY + 37f, paint)
            canvas.drawText("${item.pg}", 675f, rowY + 37f, paint)
            canvas.drawText("${item.pe}", 745f, rowY + 37f, paint)
            canvas.drawText("${item.pp}", 815f, rowY + 37f, paint)
            canvas.drawText("${item.dg}", 885f, rowY + 37f, paint)

            // PTS
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.color = Color.parseColor("#F59E0B")
            paint.textSize = 26f
            canvas.drawText("${item.pts}", 955f, rowY + 38f, paint)

            rowY += 66f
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
        val bitmap = Bitmap.createBitmap(CARD_SIZE, CARD_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val teamMap = teams.associateBy { it.id }

        drawInstagramBackground(canvas)
        drawWatermarkAndBranding(canvas, tournament.name, "PARTIDOS OFICIALES • AGENDA")

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        var rowY = 235f
        val displayMatches = matches.take(7)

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
    fun generateScorersBitmap(tournament: Tournament, scorers: List<ScorerStat>): Bitmap {
        val bitmap = Bitmap.createBitmap(CARD_SIZE, CARD_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        drawInstagramBackground(canvas)
        drawWatermarkAndBranding(canvas, tournament.name, "TABLA DE GOLEADORES")

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        var rowY = 250f
        val displayScorers = scorers.take(8)

        displayScorers.forEachIndexed { index, stat ->
            paint.color = if (index == 0) Color.parseColor("#1E2A3A") else Color.parseColor("#151D2A")
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(RectF(80f, rowY, 1000f, rowY + 76f), 14f, 14f, paint)

            // Rank
            paint.color = if (index == 0) Color.parseColor("#F59E0B") else Color.WHITE
            paint.textSize = 32f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("${index + 1}", 110f, rowY + 48f, paint)

            // Player Name + Captain Badge
            val pName = stat.player.name + if (stat.player.isCaptain) " (C)" else ""
            paint.color = Color.WHITE
            paint.textSize = 28f
            canvas.drawText(pName, 170f, rowY + 42f, paint)

            // Team Name
            paint.color = Color.parseColor("#94A3B8")
            paint.textSize = 20f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            canvas.drawText(stat.team?.name ?: "", 170f, rowY + 66f, paint)

            // Goals Badge
            paint.color = Color.parseColor("#F59E0B")
            paint.textSize = 36f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("${stat.goals} G", 900f, rowY + 48f, paint)

            rowY += 90f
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
    fun shareBitmap(context: Context, bitmap: Bitmap, title: String) {
        try {
            val cachePath = File(context.cacheDir, "images")
            cachePath.mkdirs()
            val file = File(cachePath, "thebig_share_${System.currentTimeMillis()}.png")
            val stream = FileOutputStream(file)
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            stream.close()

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
        context: Context? = null
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(CARD_SIZE, CARD_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        drawInstagramBackground(canvas)
        drawWatermarkAndBranding(canvas, tournament.name, "LÍDERES Y ESTADÍSTICAS DEL TORNEO")

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Calculate MVP automatically: goals * 2.0 + assists * 1.5 + cleanSheets * 2.0
        val candidateScores = mutableMapOf<Player, Pair<Double, Team?>>()
        scorers.forEach { s ->
            val cur = candidateScores[s.player]?.first ?: 0.0
            candidateScores[s.player] = Pair(cur + s.goals * 2.0, s.team)
        }
        assisters.forEach { a ->
            val cur = candidateScores[a.player]?.first ?: 0.0
            candidateScores[a.player] = Pair(cur + a.assists * 1.5, a.team)
        }
        val topMvpEntry = candidateScores.maxByOrNull { it.value.first }
        val mvpPlayer = topMvpEntry?.key
        val mvpTeam = topMvpEntry?.value?.second

        // Corner highlighted MVP Badge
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
        val mvpName = mvpPlayer?.name ?: "En disputa"
        canvas.drawText(mvpName.take(18), 680f, 134f, paint)

        paint.color = Color.parseColor("#94A3B8")
        paint.textSize = 18f
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        canvas.drawText(mvpTeam?.name ?: "", 680f, 166f, paint)

        // 4 Section Cards helper with mini team crest instead of (SIGLAS)
        data class LeaderRow(val title: String, val team: Team?, val sub: String, val metric: String)

        fun drawSection(title: String, left: Float, top: Float, right: Float, bottom: Float, items: List<LeaderRow>) {
            paint.color = Color.parseColor("#151D2A")
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(RectF(left, top, right, bottom), 16f, 16f, paint)

            paint.color = Color.parseColor("#F59E0B")
            paint.textSize = 23f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText(title, left + 20f, top + 40f, paint)

            var y = top + 84f
            items.take(3).forEachIndexed { idx, row ->
                paint.color = if (idx == 0) Color.parseColor("#F59E0B") else Color.parseColor("#94A3B8")
                paint.textSize = 20f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                canvas.drawText("${idx + 1}.", left + 18f, y, paint)

                if (row.team != null) {
                    TeamCrestHelper.drawTeamShieldOnAndroidCanvas(
                        canvas = canvas,
                        cx = left + 60f,
                        cy = y - 6f,
                        radius = 15f,
                        team = row.team,
                        context = context
                    )
                }

                val nameStartX = if (row.team != null) left + 86f else left + 50f
                paint.color = Color.WHITE
                paint.textSize = 21f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                canvas.drawText(row.title.take(14), nameStartX, y, paint)

                if (row.sub.isNotBlank()) {
                    paint.color = Color.parseColor("#94A3B8")
                    paint.textSize = 14f
                    paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
                    canvas.drawText(row.sub.take(16), nameStartX, y + 20f, paint)
                }

                paint.color = Color.parseColor("#F59E0B")
                paint.textSize = 21f
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                paint.textAlign = Paint.Align.RIGHT
                canvas.drawText(row.metric, right - 18f, y + 4f, paint)
                paint.textAlign = Paint.Align.LEFT

                y += 66f
            }
        }

        val col1Left = 60f
        val col1Right = 520f
        val col2Left = 560f
        val col2Right = 1020f

        val row1Top = 230f
        val row1Bottom = 580f
        drawSection(
            "⚽ GOLEADORES",
            col1Left, row1Top, col1Right, row1Bottom,
            scorers.map { LeaderRow(it.player.name, it.team, it.team.name, "${it.goals} G") }
        )
        drawSection(
            "🎯 ASISTIDORES",
            col2Left, row1Top, col2Right, row1Bottom,
            assisters.map { LeaderRow(it.player.name, it.team, it.team.name, "${it.assists} A") }
        )

        val row2Top = 610f
        val row2Bottom = 960f
        drawSection(
            "🧤 VALLA MENOS VENCIDA",
            col1Left, row2Top, col1Right, row2Bottom,
            goalkeepers.map { LeaderRow(it.player.name, it.team, it.team.name, "${it.goalsConceded} GC") }
        )

        val teamGoals = standings.sortedByDescending { it.gf }.map {
            LeaderRow(it.team.name, it.team, "${it.pj} PJ", "${it.gf} GF")
        }
        drawSection(
            "🔥 GOLES POR EQUIPO",
            col2Left, row2Top, col2Right, row2Bottom,
            teamGoals
        )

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

        val semi1 = semis.getOrNull(0)
        val semi2 = semis.getOrNull(1)
        val finalMatch = grandFinal.firstOrNull()

        fun winnerOf(m: Match?): Long? {
            if (m == null || m.status != "FINISHED") return null
            return when {
                m.homeScore > m.awayScore -> m.homeTeamId
                m.awayScore > m.homeScore -> m.awayTeamId
                (m.homePenalties ?: 0) > (m.awayPenalties ?: 0) -> m.homeTeamId
                (m.awayPenalties ?: 0) > (m.homePenalties ?: 0) -> m.awayTeamId
                else -> null
            }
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


