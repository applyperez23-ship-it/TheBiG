package com.example.domain.rules

import com.example.data.local.entity.Match
import com.example.data.local.entity.MatchEvent
import com.example.data.local.entity.Player
import com.example.data.local.entity.Team
import com.example.data.local.entity.Tournament

import kotlin.math.exp
import kotlin.math.roundToInt

data class ScorerStat(
    val player: Player,
    val team: Team,
    val goals: Int
)

data class AssisterStat(
    val player: Player,
    val team: Team,
    val assists: Int
)

data class GoalkeeperStat(
    val player: Player,
    val team: Team,
    val matchesPlayed: Int,
    val goalsConceded: Int,
    val coefficient: Double,
    val isEliminated: Boolean = false,
    val isReinforced: Boolean = false
)

data class CardStat(
    val player: Player,
    val team: Team,
    val yellowCards: Int,
    val redCards: Int
)

data class CardDebtorStat(
    val player: Player,
    val team: Team,
    val yellowCards: Int,
    val redCards: Int,
    val totalFine: Double,
    val paidFine: Double,
    val pendingFine: Double
)

data class TeamGoalStat(
    val team: Team,
    val goalsFor: Int,
    val goalsAgainst: Int,
    val matchesPlayed: Int
)

data class MvpStat(
    val player: Player,
    val team: Team,
    val mvpCount: Int
)

object StatsCalculator {

    fun getTopScorers(
        events: List<MatchEvent>,
        players: List<Player>,
        teams: List<Team>
    ): List<ScorerStat> {
        val playerMap = players.associateBy { it.id }
        val teamMap = teams.associateBy { it.id }

        val goalCounts = mutableMapOf<Long, Int>()
        for (e in events) {
            if ((e.eventType == "GOAL" || e.eventType == "PENALTY_GOAL") && e.playerId != null) {
                goalCounts[e.playerId] = (goalCounts[e.playerId] ?: 0) + 1
            }
        }

        return goalCounts.mapNotNull { (playerId, count) ->
            val player = playerMap[playerId] ?: return@mapNotNull null
            val team = teamMap[player.teamId] ?: return@mapNotNull null
            ScorerStat(player = player, team = team, goals = count)
        }.sortedByDescending { it.goals }
    }

    fun getTopAssisters(
        events: List<MatchEvent>,
        players: List<Player>,
        teams: List<Team>
    ): List<AssisterStat> {
        val playerMap = players.associateBy { it.id }
        val teamMap = teams.associateBy { it.id }

        val assistCounts = mutableMapOf<Long, Int>()
        for (e in events) {
            if (e.assistPlayerId != null) {
                assistCounts[e.assistPlayerId] = (assistCounts[e.assistPlayerId] ?: 0) + 1
            }
        }

        return assistCounts.mapNotNull { (playerId, count) ->
            val player = playerMap[playerId] ?: return@mapNotNull null
            val team = teamMap[player.teamId] ?: return@mapNotNull null
            AssisterStat(player = player, team = team, assists = count)
        }.sortedByDescending { it.assists }
    }

    fun getGoalkeeperRankings(
        matches: List<Match>,
        players: List<Player>,
        teams: List<Team>,
        minMatchesRequired: Int = 2,
        requireSemifinals: Boolean = false,
        includeEliminated: Boolean = false,
        reinforcedPlayerIds: Set<Long> = emptySet(),
        withdrawnTeamIds: Set<Long> = emptySet()
    ): List<GoalkeeperStat> {
        val teamMap = teams.associateBy { it.id }
        val goalkeepers = players.filter { it.isGoalkeeper }

        val semiOrFinalMatches = matches.filter { m ->
            m.roundName.contains("Semi", ignoreCase = true) ||
                m.roundName.contains("Final", ignoreCase = true)
        }
        val semiOrFinalTeamIds = semiOrFinalMatches
            .flatMap { listOf(it.homeTeamId, it.awayTeamId) }
            .toSet()

        // Determine teams eliminated in finished knockout matches
        val eliminatedTeamIds = mutableSetOf<Long>()
        eliminatedTeamIds.addAll(withdrawnTeamIds)
        val knockoutFinished = matches.filter {
            it.status == "FINISHED" && (
                it.roundName.contains("Repechaje", ignoreCase = true) ||
                    it.roundName.contains("Cuarto", ignoreCase = true) ||
                    it.roundName.contains("Octavo", ignoreCase = true) ||
                    it.roundName.contains("Semi", ignoreCase = true) ||
                    it.roundName.contains("Final", ignoreCase = true)
                )
        }
        knockoutFinished
            .groupBy { it.roundName.replace(" - Ida", "", true).replace(" - Vuelta", "", true).trim() }
            .values
            .forEach { series ->
                val sample = series.first()
                val winnerId = TournamentScheduler.calculateSeriesWinnerId(sample.homeTeamId, sample.awayTeamId, series)
                if (winnerId != null) {
                    val loserId = if (winnerId == sample.homeTeamId) sample.awayTeamId else sample.homeTeamId
                    eliminatedTeamIds.add(loserId)
                }
            }

        val stats = mutableListOf<GoalkeeperStat>()
        for (gk in goalkeepers) {
            val team = teamMap[gk.teamId] ?: continue
            val teamMatches = matches.filter {
                it.status == "FINISHED" && (it.homeTeamId == team.id || it.awayTeamId == team.id)
            }
            val pj = teamMatches.size
            if (pj < minMatchesRequired) continue

            val isReinforced = reinforcedPlayerIds.contains(gk.id)
            val isEliminated = eliminatedTeamIds.contains(team.id) && !isReinforced

            if (requireSemifinals && semiOrFinalTeamIds.isNotEmpty()) {
                if (!semiOrFinalTeamIds.contains(team.id) && !isReinforced) {
                    continue
                }
            }
            if (!includeEliminated && isEliminated) {
                continue
            }

            var goalsConceded = 0
            for (m in teamMatches) {
                goalsConceded += if (m.homeTeamId == team.id) m.awayScore else m.homeScore
            }

            val coef = if (pj > 0) goalsConceded.toDouble() / pj.toDouble() else 0.0
            stats.add(
                GoalkeeperStat(
                    player = gk,
                    team = team,
                    matchesPlayed = pj,
                    goalsConceded = goalsConceded,
                    coefficient = coef,
                    isEliminated = isEliminated,
                    isReinforced = isReinforced
                )
            )
        }

        return stats.sortedWith(
            compareBy<GoalkeeperStat> { it.isEliminated }
                .thenBy { it.coefficient }
                .thenBy { it.goalsConceded }
                .thenByDescending { it.matchesPlayed }
        )
    }

    fun getTopCards(
        events: List<MatchEvent>,
        players: List<Player>,
        teams: List<Team>
    ): List<CardStat> {
        val playerMap = players.associateBy { it.id }
        val teamMap = teams.associateBy { it.id }

        val yellowMap = mutableMapOf<Long, Int>()
        val redMap = mutableMapOf<Long, Int>()

        for (e in events) {
            val pId = e.playerId ?: continue
            when (e.eventType) {
                "YELLOW_CARD" -> yellowMap[pId] = (yellowMap[pId] ?: 0) + 1
                "RED_CARD" -> redMap[pId] = (redMap[pId] ?: 0) + 1
            }
        }

        val allPlayerIds = yellowMap.keys + redMap.keys
        return allPlayerIds.mapNotNull { pId ->
            val player = playerMap[pId] ?: return@mapNotNull null
            val team = teamMap[player.teamId] ?: return@mapNotNull null
            CardStat(
                player = player,
                team = team,
                yellowCards = yellowMap[pId] ?: 0,
                redCards = redMap[pId] ?: 0
            )
        }.sortedWith(compareByDescending<CardStat> { it.redCards }.thenByDescending { it.yellowCards })
    }

    fun getCardDebtors(
        events: List<MatchEvent>,
        players: List<Player>,
        teams: List<Team>,
        yellowCardFine: Double,
        redCardFine: Double
    ): List<CardDebtorStat> {
        val playerMap = players.associateBy { it.id }
        val teamMap = teams.associateBy { it.id }

        data class Acc(var y: Int = 0, var r: Int = 0, var total: Double = 0.0, var paid: Double = 0.0)
        val byPlayer = mutableMapOf<Long, Acc>()

        for (e in events) {
            val pId = e.playerId ?: continue
            val fine = when (e.eventType) {
                "YELLOW_CARD" -> yellowCardFine
                "RED_CARD" -> redCardFine
                else -> continue
            }
            val acc = byPlayer.getOrPut(pId) { Acc() }
            if (e.eventType == "YELLOW_CARD") acc.y++ else acc.r++
            acc.total += fine
            if (e.finePaid) acc.paid += fine
        }

        return byPlayer.mapNotNull { (pId, acc) ->
            val player = playerMap[pId] ?: return@mapNotNull null
            val team = teamMap[player.teamId] ?: return@mapNotNull null
            val pending = (acc.total - acc.paid).coerceAtLeast(0.0)
            CardDebtorStat(
                player = player,
                team = team,
                yellowCards = acc.y,
                redCards = acc.r,
                totalFine = acc.total,
                paidFine = acc.paid,
                pendingFine = pending
            )
        }.sortedWith(compareByDescending<CardDebtorStat> { it.pendingFine }.thenByDescending { it.totalFine })
    }

    fun getTeamGoalRankings(
        matches: List<Match>,
        teams: List<Team>
    ): List<TeamGoalStat> {
        val finished = matches.filter { it.status == "FINISHED" }
        val gf = mutableMapOf<Long, Int>()
        val ga = mutableMapOf<Long, Int>()
        val pj = mutableMapOf<Long, Int>()
        for (m in finished) {
            gf[m.homeTeamId] = (gf[m.homeTeamId] ?: 0) + m.homeScore
            ga[m.homeTeamId] = (ga[m.homeTeamId] ?: 0) + m.awayScore
            pj[m.homeTeamId] = (pj[m.homeTeamId] ?: 0) + 1

            gf[m.awayTeamId] = (gf[m.awayTeamId] ?: 0) + m.awayScore
            ga[m.awayTeamId] = (ga[m.awayTeamId] ?: 0) + m.homeScore
            pj[m.awayTeamId] = (pj[m.awayTeamId] ?: 0) + 1
        }
        return teams.map { t ->
            TeamGoalStat(
                team = t,
                goalsFor = gf[t.id] ?: 0,
                goalsAgainst = ga[t.id] ?: 0,
                matchesPlayed = pj[t.id] ?: 0
            )
        }.sortedWith(compareByDescending<TeamGoalStat> { it.goalsFor }.thenBy { it.goalsAgainst })
    }

    fun getTopMvps(
        events: List<MatchEvent>,
        players: List<Player>,
        teams: List<Team>
    ): List<MvpStat> {
        val playerMap = players.associateBy { it.id }
        val teamMap = teams.associateBy { it.id }

        val mvpMap = mutableMapOf<Long, Int>()
        for (e in events) {
            if (e.eventType == "MVP" && e.playerId != null) {
                mvpMap[e.playerId] = (mvpMap[e.playerId] ?: 0) + 1
            }
        }

        return mvpMap.mapNotNull { (pId, count) ->
            val player = playerMap[pId] ?: return@mapNotNull null
            val team = teamMap[player.teamId] ?: return@mapNotNull null
            MvpStat(player = player, team = team, mvpCount = count)
        }.sortedByDescending { it.mvpCount }
    }

    /**
     * Damped rating curve starting strictly at **50** (no player starts inflated at 70+).
     * Positive signals grow asymptotically toward 99 so exceptional seasons earn high ratings
     * without hitting 99 after 1-2 matches:
     *   - Goal / Penalty Goal: +5.0
     *   - Assist: +3.0
     *   - MVP award: +6.0
     *   - Match played: +1.5
     *   - GK Clean sheet: +5.0
     * Penalties subtract linearly before clamping to [50, 99]:
     *   - Own goal: -4.0
     *   - Yellow card: -2.0
     *   - Red card: -6.0
     *   - GK Goal conceded: -1.0
     */
    fun calculatePlayerRatings(
        matches: List<Match>,
        events: List<MatchEvent>,
        players: List<Player>
    ): Map<Long, Int> {
        val finishedMatches = matches.filter { it.status == "FINISHED" }
        val goalsByPlayer = mutableMapOf<Long, Int>()
        val ownGoalsByPlayer = mutableMapOf<Long, Int>()
        val assistsByPlayer = mutableMapOf<Long, Int>()
        val mvpsByPlayer = mutableMapOf<Long, Int>()
        val yellowsByPlayer = mutableMapOf<Long, Int>()
        val redsByPlayer = mutableMapOf<Long, Int>()

        for (e in events) {
            when (e.eventType) {
                "GOAL", "PENALTY_GOAL" -> e.playerId?.let {
                    goalsByPlayer[it] = (goalsByPlayer[it] ?: 0) + 1
                }
                "OWN_GOAL" -> e.playerId?.let {
                    ownGoalsByPlayer[it] = (ownGoalsByPlayer[it] ?: 0) + 1
                }
                "YELLOW_CARD" -> e.playerId?.let {
                    yellowsByPlayer[it] = (yellowsByPlayer[it] ?: 0) + 1
                }
                "RED_CARD" -> e.playerId?.let {
                    redsByPlayer[it] = (redsByPlayer[it] ?: 0) + 1
                }
                "MVP" -> e.playerId?.let {
                    mvpsByPlayer[it] = (mvpsByPlayer[it] ?: 0) + 1
                }
            }
            e.assistPlayerId?.let {
                assistsByPlayer[it] = (assistsByPlayer[it] ?: 0) + 1
            }
        }

        val matchesByTeam = mutableMapOf<Long, MutableList<Match>>()
        finishedMatches.forEach { m ->
            matchesByTeam.getOrPut(m.homeTeamId) { mutableListOf() }.add(m)
            matchesByTeam.getOrPut(m.awayTeamId) { mutableListOf() }.add(m)
        }

        return players.associate { p ->
            val teamMatches = matchesByTeam[p.teamId].orEmpty()
            val pj = teamMatches.size
            val goals = goalsByPlayer[p.id] ?: 0
            val ownGoals = ownGoalsByPlayer[p.id] ?: 0
            val assists = assistsByPlayer[p.id] ?: 0
            val mvps = mvpsByPlayer[p.id] ?: 0
            val yellows = yellowsByPlayer[p.id] ?: 0
            val reds = redsByPlayer[p.id] ?: 0

            var rawPoints = (pj * 1.5) + (goals * 5.0) + (assists * 3.0) + (mvps * 6.0) -
                (ownGoals * 4.0) - (yellows * 2.0) - (reds * 6.0)

            if (p.isGoalkeeper && pj > 0) {
                var cleanSheets = 0
                var conceded = 0
                for (m in teamMatches) {
                    val against = if (m.homeTeamId == p.teamId) m.awayScore else m.homeScore
                    conceded += against
                    if (against == 0) cleanSheets++
                }
                rawPoints += (cleanSheets * 5.0) - (conceded * 1.0)
            }

            val damped = if (rawPoints <= 0.0) {
                50.0
            } else {
                // Smooth asymptotic curve starting at 50 and approaching 99 with diminishing returns
                50.0 + 49.0 * (1.0 - exp(-rawPoints / 34.0))
            }

            p.id to damped.roundToInt().coerceIn(50, 99)
        }
    }

    fun determineTournamentChampionId(
        tournament: Tournament,
        matches: List<Match>,
        teams: List<Team>
    ): Long? {
        if (tournament.championTeamId != null) return tournament.championTeamId
        val finishedMatches = matches.filter { it.status == "FINISHED" }
        val finalMatches = finishedMatches.filter {
            it.roundName.equals("Gran Final", ignoreCase = true) ||
                it.roundName.equals("Final", ignoreCase = true) ||
                it.roundName.startsWith("Final ", ignoreCase = true)
        }
        if (finalMatches.isNotEmpty()) {
            val f = finalMatches.first()
            return TournamentScheduler.calculateSeriesWinnerId(f.homeTeamId, f.awayTeamId, finalMatches)
        }
        if (tournament.status == "FINISHED" && teams.isNotEmpty() && finishedMatches.isNotEmpty()) {
            return StandingsCalculator.calculate(teams, finishedMatches).firstOrNull()?.team?.id
        }
        return null
    }
}
