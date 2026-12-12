package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.entity.AwardTimingModes
import com.example.data.local.entity.Team
import com.example.data.local.entity.Tournament
import com.example.data.local.entity.TournamentModes
import com.example.data.repository.TheBiGRepository
import com.example.domain.rules.StandingsCalculator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class TournamentStatusKind {
    PLANNING,
    IN_PROGRESS,
    LIVE_NOW,
    FINISHED
}

data class TournamentSummary(
    val tournamentId: Long,
    val enrolledCount: Int,
    val playedMatches: Int,
    val totalMatches: Int,
    val liveMatches: Int,
    val statusKind: TournamentStatusKind,
    val statusLabel: String,
    val highlightTeam: Team? = null,
    val highlightLabel: String = "",
    val isChampion: Boolean = false
)

class TournamentViewModel(private val repository: TheBiGRepository) : ViewModel() {

    val tournaments: StateFlow<List<Tournament>> = repository.allTournaments
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allTeams: StateFlow<List<Team>> = repository.allTeams
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val tournamentSummaries: StateFlow<Map<Long, TournamentSummary>> = combine(
        repository.allTournaments,
        repository.allTeams,
        repository.allMatches,
        repository.allCrossRefs
    ) { tourneys, teams, matches, crossRefs ->
        val teamMap = teams.associateBy { it.id }
        val matchesByTournament = matches.groupBy { it.tournamentId }
        val crossRefsByTournament = crossRefs.groupBy { it.tournamentId }

        tourneys.associate { tournament ->
            val tRefs = crossRefsByTournament[tournament.id].orEmpty()
            val enrolledTeams = tRefs.mapNotNull { teamMap[it.teamId] }
            val withdrawnIds = tRefs.filter { it.isWithdrawn }.map { it.teamId }.toSet()
            val tMatches = matchesByTournament[tournament.id].orEmpty()

            val totalMatches = tMatches.size
            val playedMatches = tMatches.count { it.status == "FINISHED" }
            val liveMatches = tMatches.count { it.status == "LIVE" }

            val champTeam = tournament.championTeamId?.let { teamMap[it] }
            val isFinished = tournament.status == "FINISHED" ||
                champTeam != null ||
                (totalMatches > 0 && playedMatches == totalMatches)

            val (statusKind, statusLabel) = when {
                isFinished -> TournamentStatusKind.FINISHED to "Finalizado"
                liveMatches > 0 -> TournamentStatusKind.LIVE_NOW to "En Vivo"
                playedMatches > 0 || totalMatches > 0 -> TournamentStatusKind.IN_PROGRESS to "En Curso"
                else -> TournamentStatusKind.PLANNING to "Por Iniciar"
            }

            val standings = if (enrolledTeams.isNotEmpty()) {
                StandingsCalculator.calculate(enrolledTeams, tMatches, withdrawnIds)
            } else {
                emptyList()
            }
            val activeStandings = standings.filter { !it.isWithdrawn }

            val highlightTeam: Team?
            val highlightLabel: String
            val isChamp: Boolean

            when {
                champTeam != null -> {
                    highlightTeam = champTeam
                    highlightLabel = "Campeón del torneo"
                    isChamp = true
                }
                playedMatches > 0 && activeStandings.isNotEmpty() -> {
                    val leader = activeStandings.first()
                    highlightTeam = leader.team
                    highlightLabel = "Líder • ${leader.pts} pts (${leader.pj} PJ)"
                    isChamp = false
                }
                enrolledTeams.isNotEmpty() -> {
                    highlightTeam = enrolledTeams.first()
                    highlightLabel = "${enrolledTeams.size} clubes inscritos"
                    isChamp = false
                }
                else -> {
                    highlightTeam = null
                    highlightLabel = "Sin clubes inscritos aún"
                    isChamp = false
                }
            }

            tournament.id to TournamentSummary(
                tournamentId = tournament.id,
                enrolledCount = enrolledTeams.size,
                playedMatches = playedMatches,
                totalMatches = totalMatches,
                liveMatches = liveMatches,
                statusKind = statusKind,
                statusLabel = statusLabel,
                highlightTeam = highlightTeam,
                highlightLabel = highlightLabel,
                isChampion = isChamp
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private val _selectedTournamentId = MutableStateFlow<Long?>(null)
    val selectedTournamentId: StateFlow<Long?> = _selectedTournamentId.asStateFlow()

    private val _selectedSubTab = MutableStateFlow(0)
    val selectedSubTab: StateFlow<Int> = _selectedSubTab.asStateFlow()

    fun selectTournament(id: Long?) {
        _selectedTournamentId.value = id
        _selectedSubTab.value = 0
    }

    fun selectSubTab(tabIndex: Int) {
        _selectedSubTab.value = tabIndex
    }

    suspend fun createTournament(
        name: String,
        edition: String,
        entryFee: Double,
        playersPerTeam: Int = 7,
        matchDurationMinutes: Int = 20,
        tournamentType: String = TournamentModes.LEAGUE,
        awardTiming: String = AwardTimingModes.END_OF_LEAGUE,
        prizeChampion: Double,
        prizeRunnerUp: Double,
        prizeScorer: Double,
        prizeAssister: Double,
        prizeBestGk: Double,
        prizeMvp: Double = 0.0,
        yellowCardFine: Double = 5.0,
        redCardFine: Double = 10.0,
        minMatchesGk: Int = 2,
        financialModel: String = "BY_TEAM",
        whatsappGroupUrl: String? = null,
        isHomeAwayEnabled: Boolean = false,
        regularRounds: Int = 3
    ): Long {
        val t = Tournament(
            name = name.trim(),
            edition = edition.trim(),
            entryFee = entryFee,
            playersPerTeam = playersPerTeam,
            matchDurationMinutes = matchDurationMinutes,
            tournamentType = tournamentType,
            awardTiming = awardTiming,
            prizeChampionEnabled = prizeChampion > 0,
            prizeChampionAmount = prizeChampion,
            prizeRunnerUpEnabled = prizeRunnerUp > 0,
            prizeRunnerUpAmount = prizeRunnerUp,
            prizeTopScorerEnabled = prizeScorer > 0,
            prizeTopScorerAmount = prizeScorer,
            prizeTopAssisterEnabled = prizeAssister > 0,
            prizeTopAssisterAmount = prizeAssister,
            prizeBestGkEnabled = prizeBestGk > 0,
            prizeBestGkAmount = prizeBestGk,
            prizeMvpEnabled = true,
            prizeMvpAmount = prizeMvp,
            yellowCardFine = yellowCardFine,
            redCardFine = redCardFine,
            minMatchesForBestGk = minMatchesGk,
            financialModel = financialModel,
            whatsappGroupUrl = whatsappGroupUrl,
            isHomeAwayEnabled = isHomeAwayEnabled,
            regularRounds = regularRounds.coerceAtLeast(3)
        )
        return repository.saveTournament(t)
    }

    fun updateTournament(tournament: Tournament) {
        viewModelScope.launch {
            repository.updateTournament(tournament)
        }
    }

    fun deleteTournament(id: Long) {
        viewModelScope.launch {
            repository.deleteTournament(id)
            if (_selectedTournamentId.value == id) {
                _selectedTournamentId.value = null
            }
        }
    }

    fun enrollTeam(tournamentId: Long, teamId: Long, feePaid: Boolean) {
        viewModelScope.launch {
            repository.enrollTeam(tournamentId, teamId, feePaid)
        }
    }

    fun removeTeamFromTournament(tournamentId: Long, teamId: Long) {
        viewModelScope.launch {
            repository.removeTeamFromTournament(tournamentId, teamId)
        }
    }

    fun updateTeamFeeStatus(tournamentId: Long, teamId: Long, feePaid: Boolean) {
        viewModelScope.launch {
            repository.updateTournamentTeamFee(tournamentId, teamId, feePaid)
        }
    }

    fun generateFixture(tournamentId: Long) {
        viewModelScope.launch {
            repository.generateRoundRobinFixture(tournamentId)
        }
    }

    fun setChampion(tournamentId: Long, champTeamId: Long, runnerUpId: Long?) {
        viewModelScope.launch {
            val t = repository.getTournamentOnce(tournamentId) ?: return@launch
            repository.updateTournament(
                t.copy(
                    championTeamId = champTeamId,
                    runnerUpTeamId = runnerUpId,
                    status = "FINISHED"
                )
            )
        }
    }
}

class TournamentViewModelFactory(private val repository: TheBiGRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(TournamentViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return TournamentViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
