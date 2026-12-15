package com.example.domain.rules

import com.example.data.local.entity.Match
import com.example.data.local.entity.MatchEvent
import com.example.data.local.entity.Player
import com.example.data.local.entity.Team
import com.example.data.local.entity.Tournament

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
    val coefficient: Double
)

data class CardStat(
    val player: Player,
    val team: Team,
    val yellowCards: Int,
    val redCards: Int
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
        requireSemifinals: Boolean = false
    ): List<GoalkeeperStat> {
        val teamMap = teams.associateBy { it.id }
        val goalkeepers = players.filter { it.isGoalkeeper }

        val semiOrFinalTeamIds = matches.filter { m ->
            m.roundName.contains("Semi", ignoreCase = true) ||
                m.roundName.contains("Final", ignoreCase = true)
        }.flatMap { listOf(it.homeTeamId, it.awayTeamId) }.toSet()

        val stats = mutableListOf<GoalkeeperStat>()
        for (gk in goalkeepers) {
            val team = teamMap[gk.teamId] ?: continue
            val teamMatches = matches.filter { it.status == "FINISHED" && (it.homeTeamId == team.id || it.awayTeamId == team.id) }
            val pj = teamMatches.size
            if (pj < minMatchesRequired) continue

            if ((requireSemifinals || semiOrFinalTeamIds.isNotEmpty()) && semiOrFinalTeamIds.isNotEmpty()) {
                if (!semiOrFinalTeamIds.contains(team.id)) {
                    continue
                }
            }

            var goalsConceded = 0
            for (m in teamMatches) {
                goalsConceded += if (m.homeTeamId == team.id) m.awayScore else m.homeScore
            }

            val coef = if (pj > 0) goalsConceded.toDouble() / pj.toDouble() else 0.0
            stats.add(GoalkeeperStat(player = gk, team = team, matchesPlayed = pj, goalsConceded = goalsConceded, coefficient = coef))
        }

        return stats.sortedWith(
            compareBy<GoalkeeperStat> { it.coefficient }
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
     * Computes real player performance rating percentage (50..99) using match stats & events:
     * Goals (+5), Assists (+3), MVPs (+6), Yellow (-2), Red (-6), Team finished matches (+1 each),
     * plus Goalkeeper clean sheets (+5 each) & low goals conceded bonus.
     */
    fun calculatePlayerRatings(
        matches: List<Match>,
        events: List<MatchEvent>,
        players: List<Player>
    ): Map<Long, Int> {
        val finishedMatches = matches.filter { it.status == "FINISHED" }
        val goalsByPlayer = mutableMapOf<Long, Int>()
        val assistsByPlayer = mutableMapOf<Long, Int>()
        val mvpsByPlayer = mutableMapOf<Long, Int>()
        val yellowsByPlayer = mutableMapOf<Long, Int>()
        val redsByPlayer = mutableMapOf<Long, Int>()

        for (e in events) {
            when (e.eventType) {
                "GOAL", "PENALTY_GOAL" -> e.playerId?.let {
                    goalsByPlayer[it] = (goalsByPlayer[it] ?: 0) + 1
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

        val matchesByTeam = mutableMapOf<Long, List<Match>>()
        finishedMatches.forEach { m ->
            matchesByTeam.getOrPut(m.homeTeamId) { mutableListOf() }.let {
                (it as MutableList).add(m)
            }
            matchesByTeam.getOrPut(m.awayTeamId) { mutableListOf() }.let {
                (it as MutableList).add(m)
            }
        }

        return players.associate { p ->
            val teamMatches = matchesByTeam[p.teamId].orEmpty()
            val pj = teamMatches.size
            val goals = goalsByPlayer[p.id] ?: 0
            val assists = assistsByPlayer[p.id] ?: 0
            val mvps = mvpsByPlayer[p.id] ?: 0
            val yellows = yellowsByPlayer[p.id] ?: 0
            val reds = redsByPlayer[p.id] ?: 0

            val base = if (p.isCaptain) 74 else 70
            var score = base + (pj.coerceAtMost(8)) + (goals * 5) + (assists * 3) + (mvps * 6) - (yellows * 2) - (reds * 6)

            if (p.isGoalkeeper && pj > 0) {
                var cleanSheets = 0
                var conceded = 0
                for (m in teamMatches) {
                    val against = if (m.homeTeamId == p.teamId) m.awayScore else m.homeScore
                    conceded += against
                    if (against == 0) cleanSheets++
                }
                score += (cleanSheets * 5) - (conceded / 2)
            }

            p.id to score.coerceIn(50, 99)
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
