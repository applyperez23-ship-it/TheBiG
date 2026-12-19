package com.example.domain.rules

import com.example.data.local.entity.MatchEvent
import com.example.data.local.entity.Player
import com.example.data.local.entity.Tournament
import com.example.data.local.entity.TournamentPlayerPayment
import com.example.data.local.entity.TournamentTeamCrossRef

data class TeamQuotaInfo(
    val teamId: Long,
    val rosterCount: Int,
    val feePerPlayer: Double,
    val totalTeamFee: Double,
    val feePaid: Boolean
)

data class TournamentFinancialSummary(
    val entryFee: Double,
    val feePerPlayer: Double,
    val enrolledTeamsCount: Int,
    val paidTeamsCount: Int,
    val pendingTeamsCount: Int,
    val totalRosterPlayers: Int,
    val averageFeePerPlayer: Double,
    val teamQuotas: Map<Long, TeamQuotaInfo>,
    val estimatedRevenue: Double,
    val actualRevenue: Double,
    val pendingRevenue: Double,
    val yellowCardsCount: Int = 0,
    val redCardsCount: Int = 0,
    val yellowCardFineTotal: Double = 0.0,
    val redCardFineTotal: Double = 0.0,
    val totalSanctionsPool: Double = 0.0,
    val cardFinesCollected: Double = 0.0,
    val cardFinesPending: Double = 0.0,
    val mvpPrizeFundedBySanctions: Double = 0.0,
    val prizes: List<PrizeItem>,
    val totalPrizesAllocated: Double,
    val estimatedNetBalance: Double,
    val actualNetBalance: Double
) {
    val collectionPercent: Int
        get() = if (estimatedRevenue <= 0.0) 0 else ((actualRevenue / estimatedRevenue) * 100.0).toInt().coerceIn(0, 100)
    val isPoolReadyForPrizes: Boolean
        get() = actualRevenue > 0.0 && actualRevenue >= totalPrizesAllocated - 0.01
}

data class PrizeItem(
    val id: String,
    val name: String,
    val enabled: Boolean,
    val amount: Double,
    val winnerNote: String = ""
)

enum class PrizeCategory(val id: String, val label: String) {
    CHAMPION("champion", "Campeón"),
    RUNNER_UP("runner_up", "Subcampeón"),
    TOP_SCORER("top_scorer", "Goleador"),
    BEST_GK("best_gk", "Mejor Portero")
}

object PrizeCalculator {
    fun calculate(
        tournament: Tournament,
        crossRefs: List<TournamentTeamCrossRef>,
        events: List<MatchEvent> = emptyList(),
        players: List<Player> = emptyList(),
        playerPayments: List<TournamentPlayerPayment> = emptyList()
    ): TournamentFinancialSummary {
        val activeRefs = crossRefs.filter { !it.isWithdrawn }
        val enrolledCount = activeRefs.size
        val squadQuota = tournament.playersPerTeam.coerceAtLeast(1)
        val playersByTeam = players.groupBy { it.teamId }
        val paymentByPlayer = playerPayments.associate { it.playerId to it.feePaid }

        if (!tournament.financesEnabled) {
            return TournamentFinancialSummary(
                entryFee = 0.0,
                feePerPlayer = 0.0,
                enrolledTeamsCount = enrolledCount,
                paidTeamsCount = 0,
                pendingTeamsCount = enrolledCount,
                totalRosterPlayers = players.count { p -> activeRefs.any { it.teamId == p.teamId } },
                averageFeePerPlayer = 0.0,
                teamQuotas = emptyMap(),
                estimatedRevenue = 0.0,
                actualRevenue = 0.0,
                pendingRevenue = 0.0,
                prizes = emptyList(),
                totalPrizesAllocated = 0.0,
                estimatedNetBalance = 0.0,
                actualNetBalance = 0.0
            )
        }

        // Strict quota calculation: BY_PLAYER multiplies entryFee by tournament squad limit (`playersPerTeam`)
        val feePerTeam = if (tournament.financialModel == "BY_PLAYER") {
            tournament.entryFee * squadQuota
        } else {
            tournament.totalTeamFee
        }
        val estimatedRev = roundToTen(enrolledCount * feePerTeam)

        var paidTeamsCount = 0
        var actualRevRaw = 0.0
        val teamQuotasMap = activeRefs.associate { cr ->
            val teamPlayers = playersByTeam[cr.teamId].orEmpty()
            val rCount = teamPlayers.size
            val teamPaidPlayersCount = teamPlayers.count { paymentByPlayer[it.id] == true }
            val effectivePerPlayer = if (tournament.financialModel == "BY_PLAYER") {
                tournament.entryFee
            } else {
                feePerTeam / squadQuota
            }

            val teamCollected = if (tournament.financialModel == "BY_PLAYER") {
                val cappedPaidPlayers = teamPaidPlayersCount.coerceAtMost(squadQuota)
                if (teamPaidPlayersCount > 0) {
                    cappedPaidPlayers * tournament.entryFee
                } else if (cr.feePaid && rCount == 0) {
                    feePerTeam
                } else {
                    0.0
                }
            } else {
                when {
                    cr.feePaid -> feePerTeam
                    rCount > 0 && teamPaidPlayersCount > 0 ->
                        (teamPaidPlayersCount.toDouble() / squadQuota.toDouble()) * feePerTeam
                    else -> 0.0
                }
            }.coerceIn(0.0, feePerTeam)

            // Coherent 0% rule: never mark a team fully paid if collected is 0 and feePerTeam > 0
            val isFullyPaid = feePerTeam > 0.0 && teamCollected >= feePerTeam - 0.01
            if (isFullyPaid) paidTeamsCount++
            actualRevRaw += teamCollected

            cr.teamId to TeamQuotaInfo(
                teamId = cr.teamId,
                rosterCount = rCount,
                feePerPlayer = roundToTen(effectivePerPlayer),
                totalTeamFee = roundToTen(feePerTeam),
                feePaid = isFullyPaid
            )
        }

        val actualRev = actualRevRaw.coerceIn(0.0, estimatedRev)
        val pendingRev = (estimatedRev - actualRev).coerceAtLeast(0.0)
        val pendingCount = (enrolledCount - paidTeamsCount).coerceAtLeast(0)

        val totalRoster = players.count { p -> activeRefs.any { it.teamId == p.teamId } }
        val avgFeePerPlayer = if (tournament.financialModel == "BY_PLAYER") {
            roundToTen(tournament.entryFee)
        } else {
            roundToTen(feePerTeam / squadQuota)
        }

        val yellowEvents = events.filter { it.eventType == "YELLOW_CARD" }
        val redEvents = events.filter { it.eventType == "RED_CARD" }
        val yellowCount = yellowEvents.size
        val redCount = redEvents.size
        val yellowFineTotal = roundToTen(yellowCount * tournament.yellowCardFine)
        val redFineTotal = roundToTen(redCount * tournament.redCardFine)
        val sanctionsPoolTotal = roundToTen(yellowFineTotal + redFineTotal)
        val finesCollected = (yellowEvents.count { it.finePaid } * tournament.yellowCardFine) +
            (redEvents.count { it.finePaid } * tournament.redCardFine)
        val finesPending = (sanctionsPoolTotal - finesCollected).coerceAtLeast(0.0)

        val mvpPrize = if (tournament.prizeMvpEnabled) {
            if (tournament.prizeMvpAmount > 0) roundToTen(tournament.prizeMvpAmount) else sanctionsPoolTotal
        } else 0.0

        val prizeList = listOf(
            PrizeItem(
                id = "champion",
                name = "Campeón",
                enabled = tournament.prizeChampionEnabled,
                amount = if (tournament.prizeChampionEnabled) roundToTen(tournament.prizeChampionAmount) else 0.0,
                winnerNote = "Equipo campeón del torneo"
            ),
            PrizeItem(
                id = "runner_up",
                name = "Subcampeón",
                enabled = tournament.prizeRunnerUpEnabled,
                amount = if (tournament.prizeRunnerUpEnabled) roundToTen(tournament.prizeRunnerUpAmount) else 0.0,
                winnerNote = "Equipo subcampeón del torneo"
            ),
            PrizeItem(
                id = "top_scorer",
                name = "Máximo Goleador (Pichichi)",
                enabled = tournament.prizeTopScorerEnabled,
                amount = if (tournament.prizeTopScorerEnabled) roundToTen(tournament.prizeTopScorerAmount) else 0.0,
                winnerNote = "Aplica a cualquier jugador registrado aunque su equipo haya sido eliminado"
            ),
            PrizeItem(
                id = "top_assister",
                name = "Máximo Asistidor",
                enabled = tournament.prizeTopAssisterEnabled,
                amount = if (tournament.prizeTopAssisterEnabled) roundToTen(tournament.prizeTopAssisterAmount) else 0.0,
                winnerNote = "Aplica a cualquier jugador registrado aunque su equipo haya sido eliminado"
            ),
            PrizeItem(
                id = "best_gk",
                name = "Mejor Portero (Valla Menos Vencida)",
                enabled = tournament.prizeBestGkEnabled,
                amount = if (tournament.prizeBestGkEnabled) roundToTen(tournament.prizeBestGkAmount) else 0.0,
                winnerNote = "Mínimo ${tournament.minMatchesForBestGk} partidos en portería"
            ),
            PrizeItem(
                id = "mvp",
                name = "Premio Económico MVP",
                enabled = tournament.prizeMvpEnabled,
                amount = mvpPrize,
                winnerNote = "Financiado por multas de tarjetas ($${sanctionsPoolTotal.toInt()} total / $${finesPending.toInt()} pendiente)"
            )
        )

        val totalPrizes = roundToTen(prizeList.sumOf { it.amount })
        val estimatedNet = roundToTen(estimatedRev + sanctionsPoolTotal - totalPrizes)
        val actualNet = actualRev + finesCollected - totalPrizes

        return TournamentFinancialSummary(
            entryFee = roundToTen(tournament.entryFee),
            feePerPlayer = avgFeePerPlayer,
            enrolledTeamsCount = enrolledCount,
            paidTeamsCount = paidTeamsCount,
            pendingTeamsCount = pendingCount,
            totalRosterPlayers = totalRoster,
            averageFeePerPlayer = avgFeePerPlayer,
            teamQuotas = teamQuotasMap,
            estimatedRevenue = estimatedRev,
            actualRevenue = actualRev,
            pendingRevenue = pendingRev,
            yellowCardsCount = yellowCount,
            redCardsCount = redCount,
            yellowCardFineTotal = yellowFineTotal,
            redCardFineTotal = redFineTotal,
            totalSanctionsPool = sanctionsPoolTotal,
            cardFinesCollected = finesCollected,
            cardFinesPending = finesPending,
            mvpPrizeFundedBySanctions = mvpPrize,
            prizes = prizeList,
            totalPrizesAllocated = totalPrizes,
            estimatedNetBalance = estimatedNet,
            actualNetBalance = actualNet
        )
    }

    /**
     * Distributes prizes proportionally from the actually collected pool and caps manual overrides
     * so total allocated prizes never exceed [collectedPool].
     */
    fun capManualPrizeDistribution(
        collectedPool: Double,
        requestedAmounts: Map<String, Double>
    ): Map<String, Double> {
        val pool = collectedPool.coerceAtLeast(0.0)
        val sum = requestedAmounts.values.sum().coerceAtLeast(0.0)
        if (sum <= pool || sum == 0.0) return requestedAmounts
        val scale = pool / sum
        return requestedAmounts.mapValues { (_, amt) -> roundToTen(amt * scale) }
    }

    /**
     * Strictly rounds monetary amounts to nearest multiples of 10 (e.g. 2004.24 -> 2000.0)
     */
    fun roundToTen(amount: Double): Double {
        return (Math.round(amount / 10.0) * 10.0)
    }

    /**
     * Rebalances percentages dynamically enforcing hierarchy:
     * Campeón >= Subcampeón >= Resto.
     */
    fun rebalanceHierarchicalPercentages(
        changedCategory: PrizeCategory,
        newValue: Float,
        currentMap: Map<PrizeCategory, Float>
    ): Map<PrizeCategory, Float> {
        val result = currentMap.toMutableMap()
        val clampedVal = newValue.coerceIn(0f, 100f)

        when (changedCategory) {
            PrizeCategory.CHAMPION -> {
                result[PrizeCategory.CHAMPION] = clampedVal
                val currentRu = result[PrizeCategory.RUNNER_UP] ?: 25f
                if (currentRu > clampedVal) {
                    result[PrizeCategory.RUNNER_UP] = clampedVal
                }
                val locked = (result[PrizeCategory.CHAMPION] ?: 0f) + (result[PrizeCategory.RUNNER_UP] ?: 0f)
                val remaining = (100f - locked).coerceAtLeast(0f)
                val secondaries = listOf(PrizeCategory.TOP_SCORER, PrizeCategory.BEST_GK)
                val secSum = secondaries.sumOf { (result[it] ?: 0f).toDouble() }.toFloat()
                if (secSum > 0f) {
                    secondaries.forEach {
                        val ratio = (result[it] ?: 0f) / secSum
                        result[it] = (remaining * ratio)
                    }
                } else {
                    val half = remaining / 2f
                    secondaries.forEach { result[it] = half }
                }
            }
            PrizeCategory.RUNNER_UP -> {
                val champVal = result[PrizeCategory.CHAMPION] ?: 50f
                val ruVal = clampedVal.coerceAtMost(champVal)
                result[PrizeCategory.RUNNER_UP] = ruVal
                val locked = champVal + ruVal
                val remaining = (100f - locked).coerceAtLeast(0f)
                val secondaries = listOf(PrizeCategory.TOP_SCORER, PrizeCategory.BEST_GK)
                val secSum = secondaries.sumOf { (result[it] ?: 0f).toDouble() }.toFloat()
                if (secSum > 0f) {
                    secondaries.forEach {
                        val ratio = (result[it] ?: 0f) / secSum
                        result[it] = (remaining * ratio)
                    }
                } else {
                    val half = remaining / 2f
                    secondaries.forEach { result[it] = half }
                }
            }
            PrizeCategory.TOP_SCORER, PrizeCategory.BEST_GK -> {
                val champVal = result[PrizeCategory.CHAMPION] ?: 50f
                val ruVal = result[PrizeCategory.RUNNER_UP] ?: 25f
                val budgetForSecondaries = (100f - (champVal + ruVal)).coerceAtLeast(0f)
                val otherSecondary = if (changedCategory == PrizeCategory.TOP_SCORER) PrizeCategory.BEST_GK else PrizeCategory.TOP_SCORER

                val finalChanged = clampedVal.coerceIn(0f, budgetForSecondaries.coerceAtMost(ruVal))
                result[changedCategory] = finalChanged
                result[otherSecondary] = (budgetForSecondaries - finalChanged).coerceAtLeast(0f)
            }
        }

        val sum = result.values.sum()
        if (Math.abs(sum - 100f) > 0.01f) {
            val lastKey = PrizeCategory.BEST_GK
            val others = result.keys.filter { it != lastKey }.sumOf { (result[it] ?: 0f).toDouble() }.toFloat()
            result[lastKey] = (100f - others).coerceAtLeast(0f)
        }

        return result
    }

    fun rebalancePercentages(
        changedCategory: PrizeCategory,
        newValue: Float,
        currentMap: Map<PrizeCategory, Float>
    ): Map<PrizeCategory, Float> {
        return rebalanceHierarchicalPercentages(changedCategory, newValue, currentMap)
    }
}
