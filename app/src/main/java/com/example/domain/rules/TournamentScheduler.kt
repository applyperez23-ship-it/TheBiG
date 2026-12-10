package com.example.domain.rules

import com.example.data.local.entity.Match
import com.example.data.local.entity.Team
import com.example.data.local.entity.TournamentModes

object TournamentScheduler {

    /**
     * Generates a complete mathematical fixture based on the tournament type (requires >= 3 teams):
     * 1. LEAGUE (Todos contra Todos - Algoritmo Berger / Round-Robin)
     * 2. CUP (Eliminatoria Directa / Knockout con Pases Directos BYE si no es potencia de 2)
     * 3. GROUPS_CUP (Fase de Grupos + Repechajes / Playoffs)
     * 4. MIXED (Fase regular configurable + Eliminatoria)
     */
    fun generateSchedule(
        tournamentId: Long,
        tournamentType: String,
        teams: List<Team>,
        homeAndAway: Boolean = false,
        regularRounds: Int = 3,
        startHour: Int = 9,
        startMinute: Int = 0,
        matchesPerDay: Int = 4,
        matchDurationMinutes: Int = 20,
        breakMinutes: Int = 1
    ): List<Match> {
        if (teams.size < 3) return emptyList()

        val minRounds = regularRounds.coerceAtLeast(3)
        val rawMatches = when (tournamentType) {
            TournamentModes.LEAGUE -> generateLeagueSchedule(tournamentId, teams, homeAndAway, minRounds)
            TournamentModes.CUP -> generateCupSchedule(tournamentId, teams)
            TournamentModes.GROUPS_CUP -> generateGroupsAndCupSchedule(tournamentId, teams, homeAndAway, minRounds)
            TournamentModes.MIXED -> generateMixedSchedule(tournamentId, teams, homeAndAway, minRounds)
            else -> generateLeagueSchedule(tournamentId, teams, homeAndAway, minRounds)
        }

        return applyAutoScheduleTimestamps(
            matches = rawMatches,
            startHour = startHour,
            startMinute = startMinute,
            matchesPerDay = matchesPerDay,
            matchDurationMinutes = matchDurationMinutes,
            breakMinutes = breakMinutes
        )
    }

    fun applyAutoScheduleTimestamps(
        matches: List<Match>,
        startHour: Int = 9,
        startMinute: Int = 0,
        matchesPerDay: Int = 4,
        matchDurationMinutes: Int = 20,
        breakMinutes: Int = 1
    ): List<Match> {
        val totalSlotMinutes = (matchDurationMinutes + breakMinutes).coerceAtLeast(5)
        val calendar = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, startHour)
            set(java.util.Calendar.MINUTE, startMinute)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }

        var matchesScheduledToday = 0

        return matches.map { match ->
            if (matchesScheduledToday >= matchesPerDay) {
                calendar.add(java.util.Calendar.DAY_OF_YEAR, 1)
                calendar.set(java.util.Calendar.HOUR_OF_DAY, startHour)
                calendar.set(java.util.Calendar.MINUTE, startMinute)
                matchesScheduledToday = 0
            }

            val timestamp = calendar.timeInMillis
            calendar.add(java.util.Calendar.MINUTE, totalSlotMinutes)
            matchesScheduledToday++

            match.copy(scheduledTimestamp = timestamp)
        }
    }

    /**
     * Generates exact Round-Robin schedule using Berger Tables.
     * Supports odd counts (BYE), Ida y Vuelta, and minimum/custom round counts.
     */
    fun generateLeagueSchedule(
        tournamentId: Long,
        teams: List<Team>,
        homeAndAway: Boolean = false,
        minRounds: Int = 0,
        capToExactRounds: Boolean = false
    ): List<Match> {
        if (teams.size < 2) return emptyList()
        val n = teams.size
        val hasDummy = n % 2 != 0
        val totalTeams = if (hasDummy) n + 1 else n
        val roundsPerCycle = totalTeams - 1
        val matchesPerRound = totalTeams / 2

        val teamList = if (roundsPerCycle > 3) teams.shuffled(java.util.Random(tournamentId + 42)) else teams
        val teamIds = teamList.map { it.id }.toMutableList()
        if (hasDummy) {
            teamIds.add(-1L) // BYE Dummy
        }

        val singleCycleByRound = mutableListOf<List<Pair<Long, Long>>>()
        for (round in 0 until roundsPerCycle) {
            val pairings = mutableListOf<Pair<Long, Long>>()
            for (m in 0 until matchesPerRound) {
                val homeIdx = (round + m) % (totalTeams - 1)
                var awayIdx = (totalTeams - 1 - m + round) % (totalTeams - 1)
                if (m == 0) {
                    awayIdx = totalTeams - 1
                }
                val homeId = teamIds[homeIdx]
                val awayId = teamIds[awayIdx]
                if (homeId != -1L && awayId != -1L) {
                    val isEvenRound = round % 2 == 0
                    val pair = if (isEvenRound && m == 0) Pair(awayId, homeId) else Pair(homeId, awayId)
                    pairings.add(pair)
                }
            }
            singleCycleByRound.add(pairings)
        }

        val targetFirstLegRounds = when {
            capToExactRounds && minRounds > 0 -> minRounds
            minRounds > roundsPerCycle -> minRounds
            else -> roundsPerCycle
        }

        val firstLegMatches = mutableListOf<Match>()
        for (r in 0 until targetFirstLegRounds) {
            val cycleIdx = r / roundsPerCycle
            val inCycleRound = r % roundsPerCycle
            val swapHomeAway = cycleIdx % 2 == 1
            val roundLabel = "Jornada ${r + 1}"
            for ((h, a) in singleCycleByRound[inCycleRound]) {
                firstLegMatches.add(
                    Match(
                        tournamentId = tournamentId,
                        homeTeamId = if (swapHomeAway) a else h,
                        awayTeamId = if (swapHomeAway) h else a,
                        roundName = roundLabel,
                        status = "SCHEDULED"
                    )
                )
            }
        }

        if (!homeAndAway) {
            return firstLegMatches
        }

        val secondLegMatches = firstLegMatches.map { match ->
            val roundNum = match.roundName.filter { it.isDigit() }.toIntOrNull() ?: 1
            val secondLegRound = "Jornada ${roundNum + targetFirstLegRounds} (Vuelta)"
            match.copy(
                id = 0,
                homeTeamId = match.awayTeamId,
                awayTeamId = match.homeTeamId,
                roundName = secondLegRound,
                status = "SCHEDULED"
            )
        }

        return firstLegMatches + secondLegMatches
    }

    /**
     * Generates single-elimination Cup schedule.
     * For non-power-of-2 team counts (e.g., 3, 5, 6, 7), top seeds receive BYEs ("Pase Directo")
     * and the remaining teams compete in a preliminary round so NO team is ever dropped.
     */
    fun generateCupSchedule(
        tournamentId: Long,
        teams: List<Team>
    ): List<Match> {
        val count = teams.size
        if (count < 2) return emptyList()

        // Find largest power of 2 <= count
        var lowerPow2 = 1
        while (lowerPow2 * 2 <= count) {
            lowerPow2 *= 2
        }

        val matches = mutableListOf<Match>()
        if (count == lowerPow2) {
            val roundName = when (count) {
                2 -> "Gran Final"
                4 -> "Semifinal"
                8 -> "Cuartos de Final"
                else -> "Octavos de Final"
            }
            for (i in 0 until count step 2) {
                matches.add(
                    Match(
                        tournamentId = tournamentId,
                        homeTeamId = teams[i].id,
                        awayTeamId = teams[i + 1].id,
                        roundName = roundName,
                        status = "SCHEDULED"
                    )
                )
            }
        } else {
            // Excess teams above lowerPow2 play preliminary elimination matches
            val prelimMatchCount = count - lowerPow2
            val byeCount = count - (prelimMatchCount * 2)
            val roundName = when (lowerPow2) {
                2 -> "Semifinal (Previa)"
                4 -> "Cuartos de Final (Previa)"
                8 -> "Octavos de Final (Previa)"
                else -> "Ronda Previa"
            }
            val playingTeams = teams.drop(byeCount)
            for (i in 0 until playingTeams.size step 2) {
                if (i + 1 < playingTeams.size) {
                    matches.add(
                        Match(
                            tournamentId = tournamentId,
                            homeTeamId = playingTeams[i].id,
                            awayTeamId = playingTeams[i + 1].id,
                            roundName = roundName,
                            status = "SCHEDULED"
                        )
                    )
                }
            }
        }

        return matches
    }

    /**
     * Copa + PlayOffs (Grupos + Eliminatoria).
     */
    fun generateGroupsAndCupSchedule(
        tournamentId: Long,
        teams: List<Team>,
        homeAndAway: Boolean = false,
        regularRounds: Int = 3
    ): List<Match> {
        if (teams.size == 3) {
            // Single 3-team group phase so every team plays 2 opponents cleanly
            return generateLeagueSchedule(
                tournamentId = tournamentId,
                teams = teams,
                homeAndAway = homeAndAway,
                minRounds = regularRounds,
                capToExactRounds = true
            ).map {
                it.copy(roundName = "Grupo A - ${it.roundName}")
            }
        }

        val groupA = mutableListOf<Team>()
        val groupB = mutableListOf<Team>()

        teams.forEachIndexed { index, team ->
            if (index % 2 == 0) groupA.add(team) else groupB.add(team)
        }

        val matches = mutableListOf<Match>()
        val fixturesA = generateLeagueSchedule(tournamentId, groupA, homeAndAway).map {
            it.copy(roundName = "Grupo A - ${it.roundName}")
        }
        val fixturesB = generateLeagueSchedule(tournamentId, groupB, homeAndAway).map {
            it.copy(roundName = "Grupo B - ${it.roundName}")
        }

        matches.addAll(fixturesA)
        matches.addAll(fixturesB)
        return matches
    }

    /**
     * Liga + Copa (Fase Regular configurable + Eliminatoria).
     */
    fun generateMixedSchedule(
        tournamentId: Long,
        teams: List<Team>,
        homeAndAway: Boolean = false,
        regularRounds: Int = 3
    ): List<Match> {
        return generateLeagueSchedule(
            tournamentId = tournamentId,
            teams = teams,
            homeAndAway = homeAndAway,
            minRounds = regularRounds.coerceAtLeast(3),
            capToExactRounds = true
        ).map {
            it.copy(roundName = "Fase Regular - ${it.roundName}")
        }
    }

    /**
     * Computes which active teams have a BYE ("Fecha Libre" / "Pase Directo") per round.
     */
    fun computeByeTeamsByRound(
        matches: List<Match>,
        teams: List<Team>,
        withdrawnTeamIds: Set<Long> = emptySet()
    ): Map<String, List<Team>> {
        val activeTeams = teams.filter { !withdrawnTeamIds.contains(it.id) }
        if (activeTeams.isEmpty() || matches.isEmpty()) return emptyMap()

        val result = linkedMapOf<String, List<Team>>()
        val matchesByRound = matches.groupBy { it.roundName }

        for ((roundName, roundMatches) in matchesByRound) {
            val playingIds = roundMatches.flatMap { listOf(it.homeTeamId, it.awayTeamId) }.toSet()

            when {
                roundName.startsWith("Grupo A") -> {
                    val groupAMatches = matches.filter { it.roundName.startsWith("Grupo A") }
                    val groupATeamIds = groupAMatches.flatMap { listOf(it.homeTeamId, it.awayTeamId) }.toSet()
                    val resting = activeTeams.filter { groupATeamIds.contains(it.id) && !playingIds.contains(it.id) }
                    if (resting.isNotEmpty()) result[roundName] = resting
                }
                roundName.startsWith("Grupo B") -> {
                    val groupBMatches = matches.filter { it.roundName.startsWith("Grupo B") }
                    val groupBTeamIds = groupBMatches.flatMap { listOf(it.homeTeamId, it.awayTeamId) }.toSet()
                    val resting = activeTeams.filter { groupBTeamIds.contains(it.id) && !playingIds.contains(it.id) }
                    if (resting.isNotEmpty()) result[roundName] = resting
                }
                roundName.startsWith("Jornada") || roundName.startsWith("Fase Regular") -> {
                    val resting = activeTeams.filter { !playingIds.contains(it.id) }
                    if (resting.isNotEmpty()) result[roundName] = resting
                }
                roundName.contains("(Previa)") -> {
                    val byeTeams = activeTeams.filter { !playingIds.contains(it.id) }
                    if (byeTeams.isNotEmpty()) result[roundName] = byeTeams
                }
                roundName.startsWith("Semifinal (2º vs 3º)") -> {
                    val byeTeams = activeTeams.filter { !playingIds.contains(it.id) }
                    if (byeTeams.isNotEmpty()) result[roundName] = byeTeams
                }
            }
        }
        return result
    }

    fun canAdvanceToNextPhase(
        tournamentType: String,
        allMatches: List<Match>
    ): Boolean {
        if (allMatches.isEmpty()) return false
        val unfinished = allMatches.filter { it.status != "FINISHED" }
        if (unfinished.isNotEmpty()) return false

        return when (tournamentType) {
            TournamentModes.LEAGUE -> false
            TournamentModes.CUP,
            TournamentModes.GROUPS_CUP,
            TournamentModes.MIXED -> !allMatches.any { it.roundName == "Gran Final" }
            else -> false
        }
    }

    fun advanceToNextPhase(
        tournamentId: Long,
        tournamentType: String,
        allMatches: List<Match>,
        enrolledTeams: List<Team>,
        homeAndAway: Boolean = false,
        withdrawnTeamIds: Set<Long> = emptySet()
    ): List<Match> {
        val activeTeams = enrolledTeams.filter { !withdrawnTeamIds.contains(it.id) }
        if (activeTeams.size < 2) return emptyList()

        return when (tournamentType) {
            TournamentModes.CUP -> {
                val currentRound = allMatches.lastOrNull()?.roundName ?: return emptyList()
                val currentRoundMatches = allMatches.filter { it.roundName == currentRound }
                if (currentRound.contains("(Previa)")) {
                    // Combine BYE teams + Previa winners
                    val playingIds = currentRoundMatches.flatMap { listOf(it.homeTeamId, it.awayTeamId) }.toSet()
                    val byeTeamIds = activeTeams.filter { !playingIds.contains(it.id) }.map { it.id }
                    val winners = currentRoundMatches.map { getMatchWinnerId(it) }
                    val qualified = byeTeamIds + winners
                    val nextRoundName = when (qualified.size) {
                        2 -> "Gran Final"
                        4 -> "Semifinal"
                        8 -> "Cuartos de Final"
                        else -> "Octavos de Final"
                    }
                    val nextMatches = mutableListOf<Match>()
                    for (i in 0 until qualified.size step 2) {
                        if (i + 1 < qualified.size) {
                            nextMatches.add(
                                Match(
                                    tournamentId = tournamentId,
                                    homeTeamId = qualified[i],
                                    awayTeamId = qualified[i + 1],
                                    roundName = nextRoundName,
                                    status = "SCHEDULED"
                                )
                            )
                        }
                    }
                    nextMatches
                } else {
                    computeNextKnockoutRound(tournamentId, currentRoundMatches, currentRound)
                }
            }
            TournamentModes.GROUPS_CUP -> {
                val hasGranFinal = allMatches.any { it.roundName == "Gran Final" }
                if (hasGranFinal) return emptyList()

                val hasSemis = allMatches.any { it.roundName.startsWith("Semifinal") }
                val hasRepechaje = allMatches.any { it.roundName.startsWith("Repechaje") }

                val groupAMatches = allMatches.filter { it.roundName.contains("Grupo A") }
                val groupBMatches = allMatches.filter { it.roundName.contains("Grupo B") }

                if (groupBMatches.isEmpty()) {
                    // Single 3-team group flow
                    val standings = StandingsCalculator.calculate(activeTeams, groupAMatches, withdrawnTeamIds)
                    if (!hasSemis) {
                        val second = standings.getOrNull(1)?.team?.id ?: return emptyList()
                        val third = standings.getOrNull(2)?.team?.id ?: return emptyList()
                        return if (homeAndAway) {
                            listOf(
                                Match(tournamentId = tournamentId, homeTeamId = third, awayTeamId = second, roundName = "Semifinal (2º vs 3º) (Ida)", status = "SCHEDULED"),
                                Match(tournamentId = tournamentId, homeTeamId = second, awayTeamId = third, roundName = "Semifinal (2º vs 3º) (Vuelta)", status = "SCHEDULED")
                            )
                        } else {
                            listOf(
                                Match(tournamentId = tournamentId, homeTeamId = second, awayTeamId = third, roundName = "Semifinal (2º vs 3º)", status = "SCHEDULED")
                            )
                        }
                    } else {
                        val leaderId = standings.firstOrNull()?.team?.id ?: activeTeams.first().id
                        val semiMatches = allMatches.filter { it.roundName.startsWith("Semifinal") }
                        val semiWinner = if (semiMatches.size >= 2) {
                            calculateSeriesWinnerId(semiMatches[0].homeTeamId, semiMatches[0].awayTeamId, semiMatches)
                        } else {
                            getMatchWinnerId(semiMatches.first())
                        }
                        return listOf(
                            Match(tournamentId = tournamentId, homeTeamId = leaderId, awayTeamId = semiWinner, roundName = "Gran Final", status = "SCHEDULED")
                        )
                    }
                }

                if (!hasRepechaje && !hasSemis) {
                    val standingsA = StandingsCalculator.calculate(activeTeams, groupAMatches, withdrawnTeamIds)
                        .filter { s -> groupAMatches.any { it.homeTeamId == s.team.id || it.awayTeamId == s.team.id } }
                    val standingsB = StandingsCalculator.calculate(activeTeams, groupBMatches, withdrawnTeamIds)
                        .filter { s -> groupBMatches.any { it.homeTeamId == s.team.id || it.awayTeamId == s.team.id } }

                    val nextMatches = mutableListOf<Match>()
                    val a2 = standingsA.getOrNull(1)?.team?.id
                    val b3 = standingsB.getOrNull(2)?.team?.id
                    val b2 = standingsB.getOrNull(1)?.team?.id
                    val a3 = standingsA.getOrNull(2)?.team?.id

                    if (a2 != null && b3 != null) {
                        if (homeAndAway) {
                            nextMatches.add(Match(tournamentId = tournamentId, homeTeamId = b3, awayTeamId = a2, roundName = "Repechaje 1 (Ida)", status = "SCHEDULED"))
                            nextMatches.add(Match(tournamentId = tournamentId, homeTeamId = a2, awayTeamId = b3, roundName = "Repechaje 1 (Vuelta)", status = "SCHEDULED"))
                        } else {
                            nextMatches.add(Match(tournamentId = tournamentId, homeTeamId = a2, awayTeamId = b3, roundName = "Repechaje 1 (2ºA vs 3ºB)", status = "SCHEDULED"))
                        }
                    }
                    if (b2 != null && a3 != null) {
                        if (homeAndAway) {
                            nextMatches.add(Match(tournamentId = tournamentId, homeTeamId = a3, awayTeamId = b2, roundName = "Repechaje 2 (Ida)", status = "SCHEDULED"))
                            nextMatches.add(Match(tournamentId = tournamentId, homeTeamId = b2, awayTeamId = a3, roundName = "Repechaje 2 (Vuelta)", status = "SCHEDULED"))
                        } else {
                            nextMatches.add(Match(tournamentId = tournamentId, homeTeamId = b2, awayTeamId = a3, roundName = "Repechaje 2 (2ºB vs 3ºA)", status = "SCHEDULED"))
                        }
                    }

                    if (nextMatches.isEmpty() && standingsA.isNotEmpty() && standingsB.isNotEmpty()) {
                        val a1 = standingsA.getOrNull(0)?.team?.id ?: activeTeams[0].id
                        val b2Team = standingsB.getOrNull(1)?.team?.id ?: activeTeams.getOrNull(1)?.id ?: activeTeams[0].id
                        val b1 = standingsB.getOrNull(0)?.team?.id ?: activeTeams.getOrNull(2)?.id ?: activeTeams[0].id
                        val a2Team = standingsA.getOrNull(1)?.team?.id ?: activeTeams.getOrNull(3)?.id ?: activeTeams[0].id

                        if (homeAndAway) {
                            nextMatches.add(Match(tournamentId = tournamentId, homeTeamId = b2Team, awayTeamId = a1, roundName = "Semifinal 1 (Ida)", status = "SCHEDULED"))
                            nextMatches.add(Match(tournamentId = tournamentId, homeTeamId = a1, awayTeamId = b2Team, roundName = "Semifinal 1 (Vuelta)", status = "SCHEDULED"))
                            nextMatches.add(Match(tournamentId = tournamentId, homeTeamId = a2Team, awayTeamId = b1, roundName = "Semifinal 2 (Ida)", status = "SCHEDULED"))
                            nextMatches.add(Match(tournamentId = tournamentId, homeTeamId = b1, awayTeamId = a2Team, roundName = "Semifinal 2 (Vuelta)", status = "SCHEDULED"))
                        } else {
                            nextMatches.add(Match(tournamentId = tournamentId, homeTeamId = a1, awayTeamId = b2Team, roundName = "Semifinal 1 (1ºA vs 2ºB)", status = "SCHEDULED"))
                            nextMatches.add(Match(tournamentId = tournamentId, homeTeamId = b1, awayTeamId = a2Team, roundName = "Semifinal 2 (1ºB vs 2ºA)", status = "SCHEDULED"))
                        }
                    }
                    nextMatches
                } else if (hasRepechaje && !hasSemis) {
                    val rep1Matches = allMatches.filter { it.roundName.startsWith("Repechaje 1") }
                    val rep2Matches = allMatches.filter { it.roundName.startsWith("Repechaje 2") }
                    val a1 = StandingsCalculator.calculate(activeTeams, groupAMatches, withdrawnTeamIds)
                        .firstOrNull { s -> groupAMatches.any { it.homeTeamId == s.team.id || it.awayTeamId == s.team.id } }?.team?.id ?: activeTeams[0].id
                    val b1 = StandingsCalculator.calculate(activeTeams, groupBMatches, withdrawnTeamIds)
                        .firstOrNull { s -> groupBMatches.any { it.homeTeamId == s.team.id || it.awayTeamId == s.team.id } }?.team?.id ?: activeTeams.getOrNull(1)?.id ?: activeTeams[0].id

                    val w1 = if (rep1Matches.isNotEmpty()) calculateSeriesWinnerId(rep1Matches[0].homeTeamId, rep1Matches[0].awayTeamId, rep1Matches) else activeTeams[0].id
                    val w2 = if (rep2Matches.isNotEmpty()) calculateSeriesWinnerId(rep2Matches[0].homeTeamId, rep2Matches[0].awayTeamId, rep2Matches) else activeTeams.getOrNull(1)?.id ?: activeTeams[0].id

                    if (homeAndAway) {
                        listOf(
                            Match(tournamentId = tournamentId, homeTeamId = w1, awayTeamId = a1, roundName = "Semifinal 1 (Ida)", status = "SCHEDULED"),
                            Match(tournamentId = tournamentId, homeTeamId = a1, awayTeamId = w1, roundName = "Semifinal 1 (Vuelta)", status = "SCHEDULED"),
                            Match(tournamentId = tournamentId, homeTeamId = w2, awayTeamId = b1, roundName = "Semifinal 2 (Ida)", status = "SCHEDULED"),
                            Match(tournamentId = tournamentId, homeTeamId = b1, awayTeamId = w2, roundName = "Semifinal 2 (Vuelta)", status = "SCHEDULED")
                        )
                    } else {
                        listOf(
                            Match(tournamentId = tournamentId, homeTeamId = a1, awayTeamId = w1, roundName = "Semifinal 1", status = "SCHEDULED"),
                            Match(tournamentId = tournamentId, homeTeamId = b1, awayTeamId = w2, roundName = "Semifinal 2", status = "SCHEDULED")
                        )
                    }
                } else if (hasSemis && !hasGranFinal) {
                    val semiMatches = allMatches.filter { it.roundName.startsWith("Semifinal") }
                    val semi1Matches = semiMatches.filter { it.roundName.contains("Semifinal 1") }
                    val semi2Matches = semiMatches.filter { it.roundName.contains("Semifinal 2") }
                    val finalists = mutableListOf<Long>()
                    if (semi1Matches.isNotEmpty()) {
                        finalists.add(calculateSeriesWinnerId(semi1Matches[0].homeTeamId, semi1Matches[0].awayTeamId, semi1Matches))
                    }
                    if (semi2Matches.isNotEmpty()) {
                        finalists.add(calculateSeriesWinnerId(semi2Matches[0].homeTeamId, semi2Matches[0].awayTeamId, semi2Matches))
                    }
                    if (finalists.size >= 2) {
                        listOf(Match(tournamentId = tournamentId, homeTeamId = finalists[0], awayTeamId = finalists[1], roundName = "Gran Final", status = "SCHEDULED"))
                    } else emptyList()
                } else emptyList()
            }
            TournamentModes.MIXED -> {
                val hasGranFinal = allMatches.any { it.roundName == "Gran Final" }
                if (hasGranFinal) return emptyList()

                val hasSemis = allMatches.any { it.roundName.startsWith("Semifinal") }
                val regularMatches = allMatches.filter { it.roundName.startsWith("Fase Regular") }
                val standings = StandingsCalculator.calculate(activeTeams, regularMatches.ifEmpty { allMatches }, withdrawnTeamIds)

                if (!hasSemis) {
                    if (standings.size == 3) {
                        // 3-team Mixed tournament: 1st waits in Final, 2nd vs 3rd play Semifinal
                        val top2 = standings[1].team.id
                        val top3 = standings[2].team.id
                        if (homeAndAway) {
                            listOf(
                                Match(tournamentId = tournamentId, homeTeamId = top3, awayTeamId = top2, roundName = "Semifinal (2º vs 3º) (Ida)", status = "SCHEDULED"),
                                Match(tournamentId = tournamentId, homeTeamId = top2, awayTeamId = top3, roundName = "Semifinal (2º vs 3º) (Vuelta)", status = "SCHEDULED")
                            )
                        } else {
                            listOf(
                                Match(tournamentId = tournamentId, homeTeamId = top2, awayTeamId = top3, roundName = "Semifinal (2º vs 3º)", status = "SCHEDULED")
                            )
                        }
                    } else {
                        val top1 = standings.getOrNull(0)?.team?.id ?: return emptyList()
                        val top2 = standings.getOrNull(1)?.team?.id ?: return emptyList()
                        val top3 = standings.getOrNull(2)?.team?.id ?: return emptyList()
                        val top4 = standings.getOrNull(3)?.team?.id ?: return emptyList()

                        if (homeAndAway) {
                            listOf(
                                Match(tournamentId = tournamentId, homeTeamId = top4, awayTeamId = top1, roundName = "Semifinal 1 (Ida)", status = "SCHEDULED"),
                                Match(tournamentId = tournamentId, homeTeamId = top1, awayTeamId = top4, roundName = "Semifinal 1 (Vuelta)", status = "SCHEDULED"),
                                Match(tournamentId = tournamentId, homeTeamId = top3, awayTeamId = top2, roundName = "Semifinal 2 (Ida)", status = "SCHEDULED"),
                                Match(tournamentId = tournamentId, homeTeamId = top2, awayTeamId = top3, roundName = "Semifinal 2 (Vuelta)", status = "SCHEDULED")
                            )
                        } else {
                            listOf(
                                Match(tournamentId = tournamentId, homeTeamId = top1, awayTeamId = top4, roundName = "Semifinal 1 (1º vs 4º)", status = "SCHEDULED"),
                                Match(tournamentId = tournamentId, homeTeamId = top2, awayTeamId = top3, roundName = "Semifinal 2 (2º vs 3º)", status = "SCHEDULED")
                            )
                        }
                    }
                } else {
                    val semiMatches = allMatches.filter { it.roundName.startsWith("Semifinal") }
                    val semi1Matches = semiMatches.filter { it.roundName.contains("Semifinal 1") }
                    val semi2Matches = semiMatches.filter { it.roundName.contains("Semifinal 2") }

                    if (semi1Matches.isEmpty() && semi2Matches.isEmpty() && semiMatches.isNotEmpty()) {
                        // 3-team Mixed tournament advancing from Semifinal (2º vs 3º) to Gran Final vs 1º
                        val leaderId = standings.firstOrNull()?.team?.id ?: activeTeams.first().id
                        val semiWinner = calculateSeriesWinnerId(semiMatches[0].homeTeamId, semiMatches[0].awayTeamId, semiMatches)
                        listOf(
                            Match(tournamentId = tournamentId, homeTeamId = leaderId, awayTeamId = semiWinner, roundName = "Gran Final", status = "SCHEDULED")
                        )
                    } else {
                        val finalists = mutableListOf<Long>()
                        if (semi1Matches.isNotEmpty()) {
                            finalists.add(calculateSeriesWinnerId(semi1Matches.first().homeTeamId, semi1Matches.first().awayTeamId, semi1Matches))
                        }
                        if (semi2Matches.isNotEmpty()) {
                            finalists.add(calculateSeriesWinnerId(semi2Matches.first().homeTeamId, semi2Matches.first().awayTeamId, semi2Matches))
                        }

                        if (finalists.size >= 2) {
                            listOf(Match(tournamentId = tournamentId, homeTeamId = finalists[0], awayTeamId = finalists[1], roundName = "Gran Final", status = "SCHEDULED"))
                        } else emptyList()
                    }
                }
            }
            else -> emptyList()
        }
    }

    fun calculateSeriesWinnerId(teamAId: Long, teamBId: Long, seriesMatches: List<Match>): Long {
        val legs = seriesMatches.filter {
            (it.homeTeamId == teamAId && it.awayTeamId == teamBId) ||
            (it.homeTeamId == teamBId && it.awayTeamId == teamAId)
        }
        if (legs.isEmpty()) return teamAId
        if (legs.size == 1) return getMatchWinnerId(legs[0])

        var teamAScore = 0
        var teamBScore = 0
        for (m in legs) {
            if (m.homeTeamId == teamAId) {
                teamAScore += m.homeScore
                teamBScore += m.awayScore
            } else {
                teamAScore += m.awayScore
                teamBScore += m.homeScore
            }
        }

        return when {
            teamAScore > teamBScore -> teamAId
            teamBScore > teamAScore -> teamBId
            else -> {
                val secondLeg = legs.last()
                if (secondLeg.homePenalties != null && secondLeg.awayPenalties != null) {
                    if (secondLeg.homeTeamId == teamAId) {
                        if (secondLeg.homePenalties > secondLeg.awayPenalties) teamAId else teamBId
                    } else {
                        if (secondLeg.awayPenalties > secondLeg.homePenalties) teamAId else teamBId
                    }
                } else {
                    getMatchWinnerId(secondLeg)
                }
            }
        }
    }

    fun getMatchWinnerId(m: Match): Long {
        return when {
            m.homeScore > m.awayScore -> m.homeTeamId
            m.awayScore > m.homeScore -> m.awayTeamId
            (m.homePenalties ?: 0) > (m.awayPenalties ?: 0) -> m.homeTeamId
            (m.awayPenalties ?: 0) > (m.homePenalties ?: 0) -> m.awayTeamId
            else -> m.homeTeamId
        }
    }

    fun computeNextKnockoutRound(
        tournamentId: Long,
        finishedRoundMatches: List<Match>,
        currentRoundName: String
    ): List<Match> {
        val winners = finishedRoundMatches.map { getMatchWinnerId(it) }
        if (winners.size < 2) return emptyList()

        val nextRoundName = when {
            currentRoundName.contains("Octavos") -> "Cuartos de Final"
            currentRoundName.contains("Cuartos") -> "Semifinal"
            currentRoundName.contains("Semifinal") -> "Gran Final"
            else -> "Ronda Siguiente"
        }

        val nextMatches = mutableListOf<Match>()
        for (i in 0 until winners.size step 2) {
            if (i + 1 < winners.size) {
                nextMatches.add(
                    Match(
                        tournamentId = tournamentId,
                        homeTeamId = winners[i],
                        awayTeamId = winners[i + 1],
                        roundName = nextRoundName,
                        status = "SCHEDULED"
                    )
                )
            }
        }
        return nextMatches
    }

    fun applyForfeitForTeam(matches: List<Match>, forfeitedTeamId: Long): List<Match> {
        return matches.map { match ->
            if (match.status != "FINISHED" && (match.homeTeamId == forfeitedTeamId || match.awayTeamId == forfeitedTeamId)) {
                val isHomeForfeited = match.homeTeamId == forfeitedTeamId
                match.copy(
                    status = "FINISHED",
                    homeScore = if (isHomeForfeited) 0 else 3,
                    awayScore = if (isHomeForfeited) 3 else 0
                )
            } else {
                match
            }
        }
    }
}
