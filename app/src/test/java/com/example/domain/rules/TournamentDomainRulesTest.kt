package com.example.domain.rules

import com.example.data.local.entity.Match
import com.example.data.local.entity.MatchEvent
import com.example.data.local.entity.Player
import com.example.data.local.entity.Team
import com.example.data.local.entity.Tournament
import com.example.data.local.entity.TournamentModes
import com.example.data.local.entity.TournamentPlayerPayment
import com.example.data.local.entity.TournamentTeamCrossRef
import com.example.util.BallGoalTracker
import com.example.util.BitmapAssetCache
import com.example.util.GoalLineSegment
import com.example.util.GoalSide
import com.example.util.LocalWifiTransferManager
import com.example.util.Point2D
import com.example.util.TheBiGBackupHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TournamentDomainRulesTest {

    private fun team(id: Long, short: String) = Team(
        id = id,
        name = "Club $short",
        shortName = short
    )

    @Test
    fun `schedule rejects fewer than 3 teams`() {
        val teams = listOf(team(1, "A"), team(2, "B"))
        val schedule = TournamentScheduler.generateSchedule(
            tournamentId = 1L,
            tournamentType = TournamentModes.LEAGUE,
            teams = teams
        )
        assertTrue(schedule.isEmpty())
    }

    @Test
    fun `three team mixed tournament generates 3 rounds and advances 2nd vs 3rd then Gran Final`() {
        val teams = listOf(team(1, "A"), team(2, "B"), team(3, "C"))
        val regular = TournamentScheduler.generateSchedule(
            tournamentId = 10L,
            tournamentType = TournamentModes.MIXED,
            teams = teams,
            homeAndAway = false,
            regularRounds = 3
        )
        assertEquals(3, regular.size)
        regular.forEach { m -> assertNotEquals(m.homeTeamId, m.awayTeamId) }

        val byes = TournamentScheduler.computeByeTeamsByRound(regular, teams)
        assertEquals(3, byes.size)
        byes.values.forEach { resting -> assertEquals(1, resting.size) }

        val finishedRegular = listOf(
            regular[0].copy(homeTeamId = 1, awayTeamId = 2, homeScore = 2, awayScore = 0, status = "FINISHED"),
            regular[1].copy(homeTeamId = 1, awayTeamId = 3, homeScore = 3, awayScore = 0, status = "FINISHED"),
            regular[2].copy(homeTeamId = 2, awayTeamId = 3, homeScore = 1, awayScore = 0, status = "FINISHED")
        )

        val semis = TournamentScheduler.advanceToNextPhase(
            tournamentId = 10L,
            tournamentType = TournamentModes.MIXED,
            allMatches = finishedRegular,
            enrolledTeams = teams
        )
        assertEquals(1, semis.size)
        assertTrue(semis[0].roundName.startsWith("Semifinal"))
        assertEquals(2L, semis[0].homeTeamId)
        assertEquals(3L, semis[0].awayTeamId)

        val finishedSemis = finishedRegular + semis[0].copy(homeScore = 1, awayScore = 2, status = "FINISHED")
        val granFinal = TournamentScheduler.advanceToNextPhase(
            tournamentId = 10L,
            tournamentType = TournamentModes.MIXED,
            allMatches = finishedSemis,
            enrolledTeams = teams
        )
        assertEquals(1, granFinal.size)
        assertEquals("Gran Final", granFinal[0].roundName)
        assertEquals(1L, granFinal[0].homeTeamId)
        assertEquals(3L, granFinal[0].awayTeamId)
    }

    @Test
    fun `groups and cup honors repechaje single leg and semiFinals two legged independently`() {
        val teams = (1L..6L).map { team(it, "T$it") }
        val regular = TournamentScheduler.generateSchedule(
            tournamentId = 15L,
            tournamentType = TournamentModes.GROUPS_CUP,
            teams = teams,
            regularRounds = 3
        )
        regular.forEach { m -> assertNotEquals(m.homeTeamId, m.awayTeamId) }

        val finishedRegular = regular.map { m ->
            val hWins = m.homeTeamId < m.awayTeamId
            m.copy(
                homeScore = if (hWins) 2 else 0,
                awayScore = if (hWins) 0 else 2,
                status = "FINISHED"
            )
        }

        val repechajeMatches = TournamentScheduler.advanceToNextPhase(
            tournamentId = 15L,
            tournamentType = TournamentModes.GROUPS_CUP,
            allMatches = finishedRegular,
            enrolledTeams = teams,
            repechajeTwoLegged = false,
            semiFinalsTwoLegged = true
        )
        assertEquals(2, repechajeMatches.size)
        assertTrue(repechajeMatches.all { it.roundName.startsWith("Repechaje") })
        assertTrue(repechajeMatches.none { it.roundName.contains("(Ida)") })

        val finishedRep = finishedRegular + repechajeMatches.map { it.copy(homeScore = 2, awayScore = 0, status = "FINISHED") }
        val semiMatches = TournamentScheduler.advanceToNextPhase(
            tournamentId = 15L,
            tournamentType = TournamentModes.GROUPS_CUP,
            allMatches = finishedRep,
            enrolledTeams = teams,
            repechajeTwoLegged = false,
            semiFinalsTwoLegged = true
        )
        assertEquals(4, semiMatches.size)
        assertTrue(semiMatches.any { it.roundName.contains("(Ida)") })
        assertTrue(semiMatches.any { it.roundName.contains("(Vuelta)") })
    }

    @Test
    fun `five team cup creates previa with 3 BYE teams and advances cleanly`() {
        val teams = (1L..5L).map { team(it, "T$it") }
        val round1 = TournamentScheduler.generateSchedule(
            tournamentId = 20L,
            tournamentType = TournamentModes.CUP,
            teams = teams
        )
        assertEquals(1, round1.size)
        assertTrue(round1[0].roundName.contains("(Previa)"))
        assertNotEquals(round1[0].homeTeamId, round1[0].awayTeamId)

        val byeMap = TournamentScheduler.computeByeTeamsByRound(round1, teams)
        val previaByes = byeMap[round1[0].roundName].orEmpty()
        assertEquals(3, previaByes.size)

        val finishedPrevia = listOf(
            round1[0].copy(homeScore = 2, awayScore = 1, status = "FINISHED")
        )
        val semis = TournamentScheduler.advanceToNextPhase(
            tournamentId = 20L,
            tournamentType = TournamentModes.CUP,
            allMatches = finishedPrevia,
            enrolledTeams = teams
        )
        assertEquals(2, semis.size)
        assertEquals("Semifinal", semis[0].roundName)
    }

    @Test
    fun `two legged series calculates aggregate and penalties accurately`() {
        val leg1 = Match(
            tournamentId = 30L,
            homeTeamId = 1L,
            awayTeamId = 2L,
            homeScore = 2,
            awayScore = 0,
            roundName = "Semifinal 1 (Ida)",
            status = "FINISHED"
        )
        val leg2 = Match(
            tournamentId = 30L,
            homeTeamId = 2L,
            awayTeamId = 1L,
            homeScore = 3,
            awayScore = 1,
            homePenalties = 5,
            awayPenalties = 4,
            roundName = "Semifinal 1 (Vuelta)",
            status = "FINISHED"
        )
        val winnerId = TournamentScheduler.calculateSeriesWinnerId(1L, 2L, listOf(leg1, leg2))
        assertEquals(2L, winnerId)
    }

    @Test
    fun `withdrawn team moves to bottom while opponent retains 3-0 forfeit points`() {
        val teams = listOf(team(1, "A"), team(2, "B"), team(3, "C"))
        val initialMatches = listOf(
            Match(tournamentId = 40L, homeTeamId = 1, awayTeamId = 2, homeScore = 1, awayScore = 1, status = "FINISHED"),
            Match(tournamentId = 40L, homeTeamId = 1, awayTeamId = 3, homeScore = 0, awayScore = 0, status = "SCHEDULED"),
            Match(tournamentId = 40L, homeTeamId = 2, awayTeamId = 3, homeScore = 0, awayScore = 0, status = "SCHEDULED")
        )
        val afterForfeit = TournamentScheduler.applyForfeitForTeam(initialMatches, forfeitedTeamId = 1L)
        val standings = StandingsCalculator.calculate(teams, afterForfeit, withdrawnTeamIds = setOf(1L))

        assertEquals(3, standings.size)
        assertEquals(3L, standings[0].team.id)
        assertEquals(3, standings[0].pts)
        assertEquals(2L, standings[1].team.id)
        assertEquals(1, standings[1].pts)
        assertEquals(1L, standings[2].team.id)
        assertTrue(standings[2].isWithdrawn)
    }

    @Test
    fun `finances disabled zeros summary and zero player payments yields zero actual revenue`() {
        val disabledTourney = Tournament(
            id = 50L,
            name = "Torneo Amistoso",
            financesEnabled = false,
            entryFee = 100.0,
            playersPerTeam = 7
        )
        val crossRefs = listOf(
            TournamentTeamCrossRef(tournamentId = 50L, teamId = 1L, feePaid = true),
            TournamentTeamCrossRef(tournamentId = 50L, teamId = 2L, feePaid = false)
        )
        val disabledSummary = PrizeCalculator.calculate(disabledTourney, crossRefs)
        assertEquals(0.0, disabledSummary.estimatedRevenue, 0.001)
        assertEquals(0.0, disabledSummary.actualRevenue, 0.001)

        val enabledTourney = Tournament(
            id = 51L,
            name = "Copa Oficial",
            financesEnabled = true,
            financialModel = "BY_PLAYER",
            entryFee = 20.0,
            playersPerTeam = 5
        )
        val players = listOf(
            Player(id = 101L, teamId = 1L, name = "Jugador Uno", dorsal = 10),
            Player(id = 102L, teamId = 2L, name = "Jugador Dos", dorsal = 9)
        )
        // CrossRef feePaid = false and NO TournamentPlayerPayment records -> 0% collected!
        val zeroRefs = listOf(
            TournamentTeamCrossRef(tournamentId = 51L, teamId = 1L, feePaid = false),
            TournamentTeamCrossRef(tournamentId = 51L, teamId = 2L, feePaid = false)
        )
        val zeroSummary = PrizeCalculator.calculate(
            tournament = enabledTourney,
            crossRefs = zeroRefs,
            players = players,
            playerPayments = emptyList()
        )
        assertEquals(0.0, zeroSummary.actualRevenue, 0.001)

        // Adding an isolated payment for player 101 in tournament 51 increases actual revenue cleanly
        val onePaymentSummary = PrizeCalculator.calculate(
            tournament = enabledTourney,
            crossRefs = zeroRefs,
            players = players,
            playerPayments = listOf(TournamentPlayerPayment(tournamentId = 51L, teamId = 1L, playerId = 101L, feePaid = true))
        )
        assertEquals(20.0, onePaymentSummary.actualRevenue, 0.001)
    }

    @Test
    fun `player performance ratings reflect match activity goals assists cards and mvp`() {
        val players = listOf(
            Player(id = 1L, teamId = 10L, name = "Estrella", dorsal = 10, isCaptain = true),
            Player(id = 2L, teamId = 20L, name = "Amonestado", dorsal = 4, isCaptain = false),
            Player(id = 3L, teamId = 10L, name = "Arquero", dorsal = 1, isGoalkeeper = true)
        )
        val matches = listOf(
            Match(id = 100L, tournamentId = 1L, homeTeamId = 10L, awayTeamId = 20L, homeScore = 2, awayScore = 0, status = "FINISHED")
        )
        val events = listOf(
            MatchEvent(matchId = 100L, teamId = 10L, playerId = 1L, eventType = "GOAL", minute = 12),
            MatchEvent(matchId = 100L, teamId = 10L, playerId = 1L, eventType = "MVP", minute = 50),
            MatchEvent(matchId = 100L, teamId = 20L, playerId = 2L, eventType = "RED_CARD", minute = 40)
        )

        val ratings = StatsCalculator.calculatePlayerRatings(matches, events, players)
        assertTrue((ratings[1L] ?: 0) > (ratings[2L] ?: 0))
        // Damped asymptotic curve starting strictly at 50:
        // GK played 1 match (+1.5) + clean sheet (+5.0) = 6.5 raw -> ~59
        assertTrue((ratings[3L] ?: 0) in 55..65)
        // Red card player: 1.5 - 6.0 = -4.5 -> clamped strictly at 50
        assertEquals(50, ratings[2L])
    }

    @Test
    fun `qr compression chunking and wifi qr payload round-trip cleanly`() {
        val variedEntities = (1..240).joinToString(",") { i ->
            val hash = ((i * 7919) + (i * i * 31)) % 999983
            "{\"id\":$i,\"code\":\"C${hash.toString(36)}\",\"score\":${i % 17}}"
        }
        val sampleJson = "{\"app\":\"TheBiG\",\"records\":[$variedEntities]}"
        val compressed = TheBiGBackupHelper.compressForQr(sampleJson)
        assertTrue(compressed.startsWith("TBGZ:"))
        assertEquals(sampleJson, TheBiGBackupHelper.decompressQrPayload(compressed))

        val chunks = TheBiGBackupHelper.generateQrChunks(sampleJson, maxChunkLen = 280)
        assertTrue(chunks.size >= 2)
        val reassembled = chunks.mapNotNull { TheBiGBackupHelper.parseQrChunk(it) }
            .sortedBy { it.first }
            .joinToString("") { it.third }
        assertEquals(sampleJson, TheBiGBackupHelper.decompressQrPayload(reassembled))

        val wifiPayload = LocalWifiTransferManager.buildWifiQrPayload("192.168.1.44", 48621)
        assertEquals("192.168.1.44" to 48621, LocalWifiTransferManager.parseWifiQrPayload(wifiPayload))
        assertNull(LocalWifiTransferManager.parseWifiQrPayload("INVALID:123"))
    }

    @Test
    fun `hierarchical prize percentages stay balanced at 100 percent`() {
        val start = mapOf(
            PrizeCategory.CHAMPION to 50f,
            PrizeCategory.RUNNER_UP to 25f,
            PrizeCategory.TOP_SCORER to 15f,
            PrizeCategory.BEST_GK to 10f
        )
        val updated = PrizeCalculator.rebalanceHierarchicalPercentages(
            changedCategory = PrizeCategory.CHAMPION,
            newValue = 60f,
            currentMap = start
        )
        assertEquals(100f, updated.values.sum(), 0.05f)
        assertTrue((updated[PrizeCategory.CHAMPION] ?: 0f) >= (updated[PrizeCategory.RUNNER_UP] ?: 0f))
    }

    @Test
    fun `zero percent finances never marks team paid and caps manual prize pool`() {
        val tourney = Tournament(
            id = 60L,
            name = "Copa Local",
            financesEnabled = true,
            financialModel = "BY_PLAYER",
            entryFee = 100.0,
            playersPerTeam = 7,
            prizeChampionEnabled = true,
            prizeChampionAmount = 500.0,
            yellowCardFine = 50.0,
            redCardFine = 150.0
        )
        val crossRefs = listOf(
            TournamentTeamCrossRef(tournamentId = 60L, teamId = 1L, feePaid = false),
            TournamentTeamCrossRef(tournamentId = 60L, teamId = 2L, feePaid = false)
        )
        val players = listOf(
            Player(id = 1L, teamId = 1L, name = "Uno", dorsal = 1),
            Player(id = 2L, teamId = 2L, name = "Dos", dorsal = 2)
        )
        val events = listOf(
            MatchEvent(matchId = 1L, teamId = 1L, playerId = 1L, eventType = "YELLOW_CARD", minute = 10, finePaid = true),
            MatchEvent(matchId = 1L, teamId = 2L, playerId = 2L, eventType = "RED_CARD", minute = 25, finePaid = false)
        )

        val summary = PrizeCalculator.calculate(tourney, crossRefs, events, players, emptyList())
        // BY_PLAYER team fee = 100 * 7 = 700; 2 teams -> 1400 estimated
        assertEquals(1400.0, summary.estimatedRevenue, 0.01)
        assertEquals(0.0, summary.actualRevenue, 0.01)
        assertEquals(0, summary.collectionPercent)
        assertEquals(0, summary.paidTeamsCount)
        assertFalse(summary.isPoolReadyForPrizes)
        summary.teamQuotas.values.forEach { assertFalse(it.feePaid) }
        assertEquals(50.0, summary.cardFinesCollected, 0.01)
        assertEquals(150.0, summary.cardFinesPending, 0.01)

        val capped = PrizeCalculator.capManualPrizeDistribution(
            collectedPool = 400.0,
            requestedAmounts = mapOf("champion" to 500.0, "runner_up" to 300.0)
        )
        assertTrue(capped.values.sum() <= 400.01)
        assertEquals(250.0, capped["champion"] ?: 0.0, 0.01)
        assertEquals(150.0, capped["runner_up"] ?: 0.0, 0.01)
    }

    @Test
    fun `goalkeeper ranking distinguishes eliminated active and reinforced keepers`() {
        val teams = listOf(team(1L, "A"), team(2L, "B"), team(3L, "C"))
        val gks = listOf(
            Player(id = 11L, teamId = 1L, name = "Portero A", dorsal = 1, isGoalkeeper = true),
            Player(id = 22L, teamId = 2L, name = "Portero B", dorsal = 1, isGoalkeeper = true),
            Player(id = 33L, teamId = 3L, name = "Portero C", dorsal = 1, isGoalkeeper = true)
        )
        val matches = listOf(
            Match(id = 1L, tournamentId = 7L, homeTeamId = 1L, awayTeamId = 2L, homeScore = 2, awayScore = 0, roundName = "Cuartos 1", status = "FINISHED"),
            Match(id = 2L, tournamentId = 7L, homeTeamId = 1L, awayTeamId = 3L, homeScore = 0, awayScore = 1, roundName = "Jornada 1", status = "FINISHED"),
            Match(id = 3L, tournamentId = 7L, homeTeamId = 2L, awayTeamId = 3L, homeScore = 0, awayScore = 1, roundName = "Jornada 2", status = "FINISHED")
        )

        val activeOnly = StatsCalculator.getGoalkeeperRankings(
            matches = matches,
            players = gks,
            teams = teams,
            minMatchesRequired = 2,
            includeEliminated = false
        )
        // Team 3 GK (0.00 GA/PJ) ranks above Team 1 GK (0.50 GA/PJ); eliminated Team 2 GK is excluded
        assertEquals(listOf(33L, 11L), activeOnly.map { it.player.id })

        val withReinforced = StatsCalculator.getGoalkeeperRankings(
            matches = matches,
            players = gks,
            teams = teams,
            minMatchesRequired = 2,
            includeEliminated = false,
            reinforcedPlayerIds = setOf(22L)
        )
        assertTrue(withReinforced.any { it.player.id == 22L && it.isReinforced && !it.isEliminated })

        val includingEliminated = StatsCalculator.getGoalkeeperRankings(
            matches = matches,
            players = gks,
            teams = teams,
            minMatchesRequired = 2,
            includeEliminated = true
        )
        assertTrue(includingEliminated.last().player.id == 22L)
        assertTrue(includingEliminated.last().isEliminated)
    }

    @Test
    fun `card debtors aggregate pending and paid fines accurately`() {
        val teams = listOf(team(1L, "A"))
        val players = listOf(
            Player(id = 1L, teamId = 1L, name = "Deudor", dorsal = 8),
            Player(id = 2L, teamId = 1L, name = "AlDia", dorsal = 6)
        )
        val events = listOf(
            MatchEvent(matchId = 1L, teamId = 1L, playerId = 1L, eventType = "YELLOW_CARD", minute = 5, finePaid = false),
            MatchEvent(matchId = 1L, teamId = 1L, playerId = 1L, eventType = "RED_CARD", minute = 30, finePaid = true),
            MatchEvent(matchId = 1L, teamId = 1L, playerId = 2L, eventType = "YELLOW_CARD", minute = 18, finePaid = true)
        )

        val debtors = StatsCalculator.getCardDebtors(events, players, teams, yellowCardFine = 50.0, redCardFine = 150.0)
        assertEquals(2, debtors.size)
        assertEquals(1L, debtors[0].player.id)
        assertEquals(200.0, debtors[0].totalFine, 0.01)
        assertEquals(150.0, debtors[0].paidFine, 0.01)
        assertEquals(50.0, debtors[0].pendingFine, 0.01)
        assertEquals(0.0, debtors[1].pendingFine, 0.01)
    }

    @Test
    fun `ball goal tracker handles crossing short occlusion and cooldown`() {
        val tracker = BallGoalTracker(goalCooldownMs = 3_500L, maxPredictionFrames = 5)
        tracker.leftGoalLine = GoalLineSegment(Point2D(0.10f, 0.30f), Point2D(0.10f, 0.70f))
        tracker.rightGoalLine = GoalLineSegment(Point2D(0.90f, 0.30f), Point2D(0.90f, 0.70f))

        // Approach right goal from left to right and cross via 2-frame occlusion prediction
        assertNull(tracker.update(Point2D(0.70f, 0.50f), 1_000L))
        assertNull(tracker.update(Point2D(0.82f, 0.50f), 1_100L))
        // Frame 1 occluded predicts ~0.889 (just before 0.90 line)
        assertNull(tracker.update(null, 1_200L))
        // Frame 2 occluded predicts ~0.949 (crosses 0.90 line)
        val predictedCross = tracker.update(null, 1_250L)
        assertEquals(GoalSide.RIGHT, predictedCross)

        // Immediate bounce back across line inside cooldown must be ignored
        assertNull(tracker.update(Point2D(0.95f, 0.50f), 2_000L))
        assertNull(tracker.update(Point2D(0.80f, 0.50f), 2_100L))

        // After cooldown expires, left goal crossing is detected cleanly
        assertNull(tracker.update(Point2D(0.18f, 0.50f), 6_000L))
        assertEquals(GoalSide.LEFT, tracker.update(Point2D(0.04f, 0.50f), 6_100L))
    }

    @Test
    fun `sha256 asset hashing produces distinct deterministic keys for different crests`() {
        val crestA = byteArrayOf(1, 2, 3, 4, 5)
        val crestB = byteArrayOf(1, 2, 3, 4, 6)
        val hashA1 = BitmapAssetCache.sha256(crestA)
        val hashA2 = BitmapAssetCache.sha256(crestA)
        val hashB = BitmapAssetCache.sha256(crestB)

        assertEquals(hashA1, hashA2)
        assertNotEquals(hashA1, hashB)
        assertEquals(64, hashA1.length)
    }
}
