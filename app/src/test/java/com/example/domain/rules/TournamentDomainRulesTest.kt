package com.example.domain.rules

import com.example.data.local.entity.Match
import com.example.data.local.entity.Team
import com.example.data.local.entity.TournamentModes
import org.junit.Assert.assertEquals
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
    fun `five team cup creates previa with 3 BYE teams and advances cleanly`() {
        val teams = (1L..5L).map { team(it, "T$it") }
        val round1 = TournamentScheduler.generateSchedule(
            tournamentId = 20L,
            tournamentType = TournamentModes.CUP,
            teams = teams
        )
        assertEquals(1, round1.size)
        assertTrue(round1[0].roundName.contains("(Previa)"))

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
}
