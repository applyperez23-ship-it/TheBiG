package com.example.data.repository

import android.content.Context
import com.example.TheBiGApp
import com.example.data.local.TheBiGDatabase
import com.example.data.local.entity.Match
import com.example.data.local.entity.MatchEvent
import com.example.data.local.entity.Player
import com.example.data.local.entity.Team
import com.example.data.local.entity.Tournament
import com.example.data.local.entity.TournamentPlayerPayment
import com.example.data.local.entity.TournamentTeamCrossRef
import com.example.util.TheBiGBackupHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class TheBiGRepository(private val db: TheBiGDatabase) {

    // --- Tournaments ---
    val allTournaments: Flow<List<Tournament>> = db.tournamentDao().getAllTournaments()

    fun getTournament(id: Long): Flow<Tournament?> = db.tournamentDao().getTournamentById(id)
    suspend fun getTournamentOnce(id: Long): Tournament? = db.tournamentDao().getTournamentByIdOnce(id)
    suspend fun getAllTournamentsOnce(): List<Tournament> = db.tournamentDao().getAllTournamentsOnce()
    suspend fun saveTournament(tournament: Tournament): Long = db.tournamentDao().insertTournament(tournament)
    suspend fun updateTournament(tournament: Tournament) = db.tournamentDao().updateTournament(tournament)
    suspend fun deleteTournament(id: Long) = db.tournamentDao().deleteTournamentById(id)

    // --- Teams ---
    val allTeams: Flow<List<Team>> = db.teamDao().getAllTeams()

    fun getTeam(id: Long): Flow<Team?> = db.teamDao().getTeamById(id)
    suspend fun getTeamOnce(id: Long): Team? = db.teamDao().getTeamByIdOnce(id)
    suspend fun getAllTeamsOnce(): List<Team> = db.teamDao().getAllTeamsOnce()
    fun getTeamsForTournament(tournamentId: Long): Flow<List<Team>> = db.teamDao().getTeamsForTournament(tournamentId)
    suspend fun getTeamsForTournamentOnce(tournamentId: Long): List<Team> = db.teamDao().getTeamsForTournamentOnce(tournamentId)
    suspend fun saveTeam(team: Team): Long = db.teamDao().insertTeam(team)
    suspend fun updateTeam(team: Team) = db.teamDao().updateTeam(team)
    suspend fun deleteTeam(id: Long) = db.teamDao().deleteTeamById(id)

    // --- Players ---
    fun getPlayersForTeam(teamId: Long): Flow<List<Player>> = db.playerDao().getPlayersForTeam(teamId)
    suspend fun getPlayersForTeamOnce(teamId: Long): List<Player> = db.playerDao().getPlayersForTeamOnce(teamId)
    suspend fun getPlayersForTeamsOnce(teamIds: List<Long>): List<Player> = db.playerDao().getPlayersForTeamsOnce(teamIds)
    suspend fun savePlayer(player: Player): Long = db.playerDao().insertPlayer(player)
    suspend fun updatePlayer(player: Player) = db.playerDao().updatePlayer(player)
    suspend fun deletePlayer(id: Long) = db.playerDao().deletePlayerById(id)
    suspend fun setTeamCaptain(teamId: Long, playerId: Long, isCaptain: Boolean) {
        db.playerDao().clearCaptainForTeam(teamId)
        if (isCaptain) {
            db.playerDao().setPlayerCaptainStatus(playerId, true)
        }
    }

    // --- Tournament-Isolated Player Payments ---
    fun getPlayerPaymentsForTournament(tournamentId: Long): Flow<List<TournamentPlayerPayment>> =
        db.tournamentPlayerPaymentDao().getPaymentsForTournament(tournamentId)

    suspend fun getPlayerPaymentsForTournamentOnce(tournamentId: Long): List<TournamentPlayerPayment> =
        db.tournamentPlayerPaymentDao().getPaymentsForTournamentOnce(tournamentId)

    suspend fun setPlayerTournamentPayment(
        tournamentId: Long,
        teamId: Long,
        playerId: Long,
        feePaid: Boolean
    ) {
        db.tournamentPlayerPaymentDao().upsertPayment(
            TournamentPlayerPayment(
                tournamentId = tournamentId,
                playerId = playerId,
                teamId = teamId,
                feePaid = feePaid
            )
        )
        // Synchronize club CrossRef status when all squad players are paid / any becomes unpaid
        val roster = db.playerDao().getPlayersForTeamOnce(teamId)
        if (roster.isNotEmpty()) {
            val allPayments = db.tournamentPlayerPaymentDao().getPaymentsForTournamentOnce(tournamentId)
                .filter { it.teamId == teamId }
                .associate { it.playerId to it.feePaid }
            val allPaid = roster.all { allPayments[it.id] == true }
            db.tournamentTeamDao().updateTournamentTeamFee(tournamentId, teamId, allPaid)
        }
    }

    // --- Tournament Teams (CrossRef) ---
    val allCrossRefs: Flow<List<TournamentTeamCrossRef>> = db.tournamentTeamDao().getAllCrossRefs()

    fun getCrossRefsForTournament(tournamentId: Long): Flow<List<TournamentTeamCrossRef>> =
        db.tournamentTeamDao().getCrossRefsForTournament(tournamentId)

    suspend fun getCrossRefsForTournamentOnce(tournamentId: Long): List<TournamentTeamCrossRef> =
        db.tournamentTeamDao().getCrossRefsForTournamentOnce(tournamentId)

    suspend fun enrollTeam(tournamentId: Long, teamId: Long, feePaid: Boolean = false) {
        db.tournamentTeamDao().insertCrossRef(
            TournamentTeamCrossRef(
                tournamentId = tournamentId,
                teamId = teamId,
                feePaid = feePaid,
                isWithdrawn = false
            )
        )
    }

    suspend fun removeTeamFromTournament(tournamentId: Long, teamId: Long) {
        val matches = db.matchDao().getMatchesForTournamentOnce(tournamentId)
        if (matches.isEmpty()) {
            db.tournamentPlayerPaymentDao().deletePaymentsForTeamInTournament(tournamentId, teamId)
            db.tournamentTeamDao().removeTeamFromTournament(tournamentId, teamId)
            return
        }
        for (m in matches) {
            if (m.status != "FINISHED") {
                if (m.homeTeamId == teamId) {
                    db.matchDao().updateMatch(m.copy(homeScore = 0, awayScore = 3, status = "FINISHED"))
                } else if (m.awayTeamId == teamId) {
                    db.matchDao().updateMatch(m.copy(homeScore = 3, awayScore = 0, status = "FINISHED"))
                }
            }
        }
        // Keep team in tournament_teams marked as withdrawn so opponents preserve their 3-0 forfeit wins and GD
        db.tournamentTeamDao().setTeamWithdrawn(tournamentId, teamId, true)
    }

    suspend fun updateTournamentTeamFee(tournamentId: Long, teamId: Long, feePaid: Boolean) {
        db.tournamentTeamDao().updateTournamentTeamFee(tournamentId, teamId, feePaid)
        val roster = db.playerDao().getPlayersForTeamOnce(teamId)
        if (roster.isNotEmpty()) {
            val entries = roster.map { player ->
                TournamentPlayerPayment(
                    tournamentId = tournamentId,
                    playerId = player.id,
                    teamId = teamId,
                    feePaid = feePaid
                )
            }
            db.tournamentPlayerPaymentDao().upsertAllPayments(entries)
        }
    }

    // --- Matches ---
    val allMatches: Flow<List<Match>> = db.matchDao().getAllMatches()
    val liveMatches: Flow<List<Match>> = db.matchDao().getLiveMatches()

    fun getMatchesForTournament(tournamentId: Long): Flow<List<Match>> = db.matchDao().getMatchesForTournament(tournamentId)
    suspend fun getMatchesForTournamentOnce(tournamentId: Long): List<Match> = db.matchDao().getMatchesForTournamentOnce(tournamentId)
    fun getMatch(id: Long): Flow<Match?> = db.matchDao().getMatchById(id)
    suspend fun getMatchOnce(id: Long): Match? = db.matchDao().getMatchByIdOnce(id)
    suspend fun saveMatch(match: Match): Long = db.matchDao().insertMatch(match)
    suspend fun updateMatch(match: Match) = db.matchDao().updateMatch(match)
    suspend fun deleteMatch(id: Long) = db.matchDao().deleteMatchById(id)

    // --- Match Events ---
    fun getEventsForMatch(matchId: Long): Flow<List<MatchEvent>> = db.matchEventDao().getEventsForMatch(matchId)
    suspend fun getEventsForMatchOnce(matchId: Long): List<MatchEvent> = db.matchEventDao().getEventsForMatchOnce(matchId)
    fun getAllEventsForTournament(tournamentId: Long): Flow<List<MatchEvent>> = db.matchEventDao().getAllEventsForTournament(tournamentId)
    suspend fun getAllEventsForTournamentOnce(tournamentId: Long): List<MatchEvent> = db.matchEventDao().getAllEventsForTournamentOnce(tournamentId)

    suspend fun addMatchEvent(event: MatchEvent) {
        db.matchEventDao().insertEvent(event)
        val match = db.matchDao().getMatchByIdOnce(event.matchId) ?: return
        when (event.eventType) {
            "GOAL", "PENALTY_GOAL" -> {
                if (event.teamId == match.homeTeamId) {
                    db.matchDao().updateMatch(match.copy(homeScore = match.homeScore + 1))
                } else if (event.teamId == match.awayTeamId) {
                    db.matchDao().updateMatch(match.copy(awayScore = match.awayScore + 1))
                }
            }
            "OWN_GOAL" -> {
                if (event.teamId == match.homeTeamId) {
                    db.matchDao().updateMatch(match.copy(awayScore = match.awayScore + 1))
                } else if (event.teamId == match.awayTeamId) {
                    db.matchDao().updateMatch(match.copy(homeScore = match.homeScore + 1))
                }
            }
        }
    }

    suspend fun deleteMatchEvent(event: MatchEvent) {
        db.matchEventDao().deleteEvent(event)
        val match = db.matchDao().getMatchByIdOnce(event.matchId) ?: return
        when (event.eventType) {
            "GOAL", "PENALTY_GOAL" -> {
                if (event.teamId == match.homeTeamId) {
                    db.matchDao().updateMatch(match.copy(homeScore = (match.homeScore - 1).coerceAtLeast(0)))
                } else if (event.teamId == match.awayTeamId) {
                    db.matchDao().updateMatch(match.copy(awayScore = (match.awayScore - 1).coerceAtLeast(0)))
                }
            }
            "OWN_GOAL" -> {
                if (event.teamId == match.homeTeamId) {
                    db.matchDao().updateMatch(match.copy(awayScore = (match.awayScore - 1).coerceAtLeast(0)))
                } else if (event.teamId == match.awayTeamId) {
                    db.matchDao().updateMatch(match.copy(homeScore = (match.homeScore - 1).coerceAtLeast(0)))
                }
            }
        }
    }

    suspend fun generateRoundRobinFixture(tournamentId: Long): List<Match> {
        val teams = db.teamDao().getTeamsForTournamentOnce(tournamentId)
        if (teams.size < 3) return emptyList()

        val createdMatches = mutableListOf<Match>()
        val n = teams.size
        var roundCount = 1

        for (i in 0 until n) {
            for (j in i + 1 until n) {
                val match = Match(
                    tournamentId = tournamentId,
                    homeTeamId = teams[i].id,
                    awayTeamId = teams[j].id,
                    roundName = "Jornada $roundCount",
                    status = "SCHEDULED"
                )
                val id = db.matchDao().insertMatch(match)
                createdMatches.add(match.copy(id = id))
                roundCount++
            }
        }
        return createdMatches
    }

    // --- Backup & Restore via JSON (Includes Base64 Shields, Player Photos & Isolated Payments) ---
    suspend fun exportTournamentToJson(
        tournamentId: Long,
        context: Context = TheBiGApp.instance,
        includeImages: Boolean = true
    ): String = withContext(Dispatchers.IO) {
        val root = JSONObject()
        root.put("app", "TheBiG")
        root.put("version", 10)
        root.put("timestamp", System.currentTimeMillis())

        val t = db.tournamentDao().getTournamentByIdOnce(tournamentId)
        if (t != null) {
            root.put("tournament", tournamentToJson(t))
        }

        val teams = db.teamDao().getTeamsForTournamentOnce(tournamentId)
        val teamArr = JSONArray()
        for (team in teams) {
            teamArr.put(teamToJson(team, context, includeImages))
        }
        root.put("teams", teamArr)

        val players = db.playerDao().getPlayersForTeamsOnce(teams.map { it.id })
        val playerArr = JSONArray()
        for (p in players) {
            playerArr.put(playerToJson(p, context, includeImages))
        }
        root.put("players", playerArr)

        val crossRefs = db.tournamentTeamDao().getCrossRefsForTournamentOnce(tournamentId)
        val crossArr = JSONArray()
        for (cr in crossRefs) {
            crossArr.put(JSONObject().apply {
                put("tournamentId", cr.tournamentId)
                put("teamId", cr.teamId)
                put("feePaid", cr.feePaid)
                put("isWithdrawn", cr.isWithdrawn)
            })
        }
        root.put("tournamentTeams", crossArr)

        val payments = db.tournamentPlayerPaymentDao().getPaymentsForTournamentOnce(tournamentId)
        val payArr = JSONArray()
        for (pay in payments) {
            payArr.put(JSONObject().apply {
                put("tournamentId", pay.tournamentId)
                put("playerId", pay.playerId)
                put("teamId", pay.teamId)
                put("feePaid", pay.feePaid)
            })
        }
        root.put("tournamentPlayerPayments", payArr)

        val rosterEntries = db.tournamentRosterDao().getEntriesForTournamentOnce(tournamentId)
        val rosterArr = JSONArray()
        for (r in rosterEntries) {
            rosterArr.put(tournamentRosterToJson(r))
        }
        root.put("tournamentRoster", rosterArr)

        val matches = db.matchDao().getMatchesForTournamentOnce(tournamentId)
        val matchesArr = JSONArray()
        for (m in matches) {
            matchesArr.put(matchToJson(m))
        }
        root.put("matches", matchesArr)

        val events = db.matchEventDao().getAllEventsForTournamentOnce(tournamentId)
        val eventsArr = JSONArray()
        for (e in events) {
            eventsArr.put(matchEventToJson(e))
        }
        root.put("matchEvents", eventsArr)
        root.put("version", 11)
        root.put("exportMeta", JSONObject().apply {
            put("schemaVersion", 11)
            put("scope", "TOURNAMENT")
            put("tournamentId", tournamentId)
            put("exportedAt", System.currentTimeMillis())
        })
        root.put("assetManifest", buildAssetManifest(context, teams, players, includeImages))

        root.toString(2)
    }

    suspend fun exportDatabaseToJson(
        context: Context = TheBiGApp.instance,
        includeImages: Boolean = true
    ): String = withContext(Dispatchers.IO) {
        val root = JSONObject()
        root.put("app", "TheBiG")
        root.put("version", 11)
        root.put("timestamp", System.currentTimeMillis())

        val tList = db.tournamentDao().getAllTournamentsOnce()
        val tArr = JSONArray()
        for (t in tList) {
            tArr.put(tournamentToJson(t))
        }
        root.put("tournaments", tArr)

        val teamList = db.teamDao().getAllTeamsOnce()
        val teamArr = JSONArray()
        for (team in teamList) {
            teamArr.put(teamToJson(team, context, includeImages))
        }
        root.put("teams", teamArr)

        val playerList = db.playerDao().getAllPlayersOnce()
        val playerArr = JSONArray()
        for (p in playerList) {
            playerArr.put(playerToJson(p, context, includeImages))
        }
        root.put("players", playerArr)

        val crossRefs = db.tournamentTeamDao().getAllCrossRefsOnce()
        val crossArr = JSONArray()
        for (cr in crossRefs) {
            crossArr.put(JSONObject().apply {
                put("tournamentId", cr.tournamentId)
                put("teamId", cr.teamId)
                put("feePaid", cr.feePaid)
                put("isWithdrawn", cr.isWithdrawn)
            })
        }
        root.put("tournamentTeams", crossArr)

        val payments = db.tournamentPlayerPaymentDao().getAllPaymentsOnce()
        val payArr = JSONArray()
        for (pay in payments) {
            payArr.put(JSONObject().apply {
                put("tournamentId", pay.tournamentId)
                put("playerId", pay.playerId)
                put("teamId", pay.teamId)
                put("feePaid", pay.feePaid)
            })
        }
        root.put("tournamentPlayerPayments", payArr)

        val matches = db.matchDao().getAllMatchesOnce()
        val matchesArr = JSONArray()
        for (m in matches) {
            matchesArr.put(matchToJson(m))
        }
        root.put("matches", matchesArr)

        val events = mutableListOf<MatchEvent>()
        for (t in tList) {
            events.addAll(db.matchEventDao().getAllEventsForTournamentOnce(t.id))
        }
        val eventsArr = JSONArray()
        for (e in events.distinctBy { it.id }) {
            eventsArr.put(matchEventToJson(e))
        }
        root.put("matchEvents", eventsArr)

        val rosterEntries = db.tournamentRosterDao().getAllEntriesOnce()
        val rosterArr = JSONArray()
        for (r in rosterEntries) {
            rosterArr.put(tournamentRosterToJson(r))
        }
        root.put("tournamentRoster", rosterArr)

        root.put("exportMeta", JSONObject().apply {
            put("schemaVersion", 11)
            put("scope", "FULL")
            put("exportedAt", System.currentTimeMillis())
        })
        root.put("assetManifest", buildAssetManifest(context, teamList, playerList, includeImages))

        root.toString(2)
    }

    suspend fun exportSelectedClubsToJson(
        teamIds: Set<Long>,
        context: Context = TheBiGApp.instance,
        includeImages: Boolean = true
    ): String = withContext(Dispatchers.IO) {
        val root = JSONObject()
        root.put("app", "TheBiG")
        root.put("version", 11)
        root.put("timestamp", System.currentTimeMillis())
        root.put("exportMeta", JSONObject().apply {
            put("schemaVersion", 11)
            put("scope", "CLUBS")
            put("exportedAt", System.currentTimeMillis())
        })
        val teams = db.teamDao().getAllTeamsOnce().filter { teamIds.contains(it.id) }
        val teamArr = JSONArray()
        teams.forEach { teamArr.put(teamToJson(it, context, includeImages)) }
        root.put("teams", teamArr)
        val players = if (teams.isNotEmpty()) db.playerDao().getPlayersForTeamsOnce(teams.map { it.id }) else emptyList()
        val playerArr = JSONArray()
        players.forEach { playerArr.put(playerToJson(it, context, includeImages)) }
        root.put("players", playerArr)
        root.put("assetManifest", buildAssetManifest(context, teams, players, includeImages))
        root.toString(2)
    }

    suspend fun exportSelectedTournamentsToJson(
        tournamentIds: Set<Long>,
        context: Context = TheBiGApp.instance,
        includeImages: Boolean = true
    ): String = withContext(Dispatchers.IO) {
        val root = JSONObject()
        root.put("app", "TheBiG")
        root.put("version", 11)
        root.put("timestamp", System.currentTimeMillis())
        root.put("exportMeta", JSONObject().apply {
            put("schemaVersion", 11)
            put("scope", "TOURNAMENTS")
            put("exportedAt", System.currentTimeMillis())
        })
        val tournaments = db.tournamentDao().getAllTournamentsOnce().filter { tournamentIds.contains(it.id) }
        val tArr = JSONArray()
        tournaments.forEach { tArr.put(tournamentToJson(it)) }
        root.put("tournaments", tArr)

        val crossRefs = db.tournamentTeamDao().getAllCrossRefsOnce().filter { tournamentIds.contains(it.tournamentId) }
        val teamIdSet = crossRefs.map { it.teamId }.toSet()
        val teams = db.teamDao().getAllTeamsOnce().filter { teamIdSet.contains(it.id) }
        val teamArr = JSONArray()
        teams.forEach { teamArr.put(teamToJson(it, context, includeImages)) }
        root.put("teams", teamArr)

        val players = if (teams.isNotEmpty()) db.playerDao().getPlayersForTeamsOnce(teams.map { it.id }) else emptyList()
        val playerArr = JSONArray()
        players.forEach { playerArr.put(playerToJson(it, context, includeImages)) }
        root.put("players", playerArr)

        val crossArr = JSONArray()
        crossRefs.forEach { cr ->
            crossArr.put(JSONObject().apply {
                put("tournamentId", cr.tournamentId)
                put("teamId", cr.teamId)
                put("feePaid", cr.feePaid)
                put("isWithdrawn", cr.isWithdrawn)
            })
        }
        root.put("tournamentTeams", crossArr)

        val payArr = JSONArray()
        db.tournamentPlayerPaymentDao().getAllPaymentsOnce()
            .filter { tournamentIds.contains(it.tournamentId) }
            .forEach { pay ->
                payArr.put(JSONObject().apply {
                    put("tournamentId", pay.tournamentId)
                    put("playerId", pay.playerId)
                    put("teamId", pay.teamId)
                    put("feePaid", pay.feePaid)
                })
            }
        root.put("tournamentPlayerPayments", payArr)

        val rosterArr = JSONArray()
        db.tournamentRosterDao().getAllEntriesOnce()
            .filter { tournamentIds.contains(it.tournamentId) }
            .forEach { rosterArr.put(tournamentRosterToJson(it)) }
        root.put("tournamentRoster", rosterArr)

        val matches = db.matchDao().getAllMatchesOnce().filter { tournamentIds.contains(it.tournamentId) }
        val matchArr = JSONArray()
        matches.forEach { matchArr.put(matchToJson(it)) }
        root.put("matches", matchArr)

        val eventsArr = JSONArray()
        val matchIds = matches.map { it.id }.toSet()
        tournaments.flatMap { db.matchEventDao().getAllEventsForTournamentOnce(it.id) }
            .filter { matchIds.contains(it.matchId) }
            .distinctBy { it.id }
            .forEach { eventsArr.put(matchEventToJson(it)) }
        root.put("matchEvents", eventsArr)

        root.put("assetManifest", buildAssetManifest(context, teams, players, includeImages))
        root.toString(2)
    }

    suspend fun importDatabaseFromJson(
        jsonStr: String,
        context: Context = TheBiGApp.instance
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val root = JSONObject(jsonStr)
            val tArr = root.optJSONArray("tournaments") ?: JSONArray()
            val teamArr = root.optJSONArray("teams") ?: JSONArray()
            val playerArr = root.optJSONArray("players") ?: JSONArray()

            for (i in 0 until tArr.length()) {
                val obj = tArr.getJSONObject(i)
                db.tournamentDao().insertTournament(jsonToTournament(obj))
            }

            val tObj = root.optJSONObject("tournament")
            if (tObj != null) {
                db.tournamentDao().insertTournament(jsonToTournament(tObj))
            }

            for (i in 0 until teamArr.length()) {
                val obj = teamArr.getJSONObject(i)
                val shieldUri = if (obj.has("customShieldBase64")) {
                    TheBiGBackupHelper.base64ToFileUri(context, obj.getString("customShieldBase64"), "team_shields", "imported_shield_${obj.optLong("id", i.toLong())}")
                } else if (obj.has("customShieldUri") && !obj.isNull("customShieldUri")) {
                    obj.getString("customShieldUri")
                } else null

                val tm = Team(
                    id = obj.optLong("id", 0),
                    name = obj.getString("name"),
                    shortName = obj.optString("shortName", "BIG"),
                    shieldVectorIndex = obj.optInt("shieldVectorIndex", 0),
                    shieldPrimaryColorHex = obj.optString("shieldPrimaryColorHex", "#F59E0B"),
                    primaryColorHex = obj.optString("primaryColorHex", "#F59E0B"),
                    secondaryColorHex = obj.optString("secondaryColorHex", "#0F172A"),
                    borderColorHex = obj.optString("borderColorHex", "#FFFFFF"),
                    jerseyPattern = obj.optString("jerseyPattern", "SOLID"),
                    goalkeeperColorHex = obj.optString("goalkeeperColorHex", "#10B981"),
                    customShieldUri = shieldUri
                )
                db.teamDao().insertTeam(tm)
            }

            for (i in 0 until playerArr.length()) {
                val obj = playerArr.getJSONObject(i)
                val photoUri = if (obj.has("photoBase64")) {
                    TheBiGBackupHelper.base64ToFileUri(context, obj.getString("photoBase64"), "player_photos", "imported_player_${obj.optLong("id", i.toLong())}")
                } else if (obj.has("photoUri") && !obj.isNull("photoUri")) {
                    obj.getString("photoUri")
                } else null

                val p = Player(
                    id = obj.optLong("id", 0),
                    teamId = obj.getLong("teamId"),
                    name = obj.getString("name"),
                    dorsal = obj.getInt("dorsal"),
                    isGoalkeeper = obj.optBoolean("isGoalkeeper", false),
                    isCaptain = obj.optBoolean("isCaptain", false),
                    feePaid = false,
                    photoUri = photoUri,
                    pitchX = obj.optDouble("pitchX", -1.0).toFloat(),
                    pitchY = obj.optDouble("pitchY", -1.0).toFloat(),
                    isStarter = obj.optBoolean("isStarter", true),
                    cropZoom = obj.optDouble("cropZoom", 1.0).toFloat(),
                    cropOffsetX = obj.optDouble("cropOffsetX", 0.0).toFloat(),
                    cropOffsetY = obj.optDouble("cropOffsetY", 0.0).toFloat(),
                    cropRotation = obj.optDouble("cropRotation", 0.0).toFloat()
                )
                db.playerDao().insertPlayer(p)
            }

            val crossArr = root.optJSONArray("tournamentTeams")
            if (crossArr != null) {
                for (i in 0 until crossArr.length()) {
                    val crObj = crossArr.getJSONObject(i)
                    db.tournamentTeamDao().insertCrossRef(
                        TournamentTeamCrossRef(
                            tournamentId = crObj.getLong("tournamentId"),
                            teamId = crObj.getLong("teamId"),
                            feePaid = crObj.optBoolean("feePaid", false),
                            isWithdrawn = crObj.optBoolean("isWithdrawn", false)
                        )
                    )
                }
            } else if (tObj != null) {
                val tId = tObj.optLong("id", 0)
                for (i in 0 until teamArr.length()) {
                    val tmId = teamArr.getJSONObject(i).optLong("id", 0)
                    if (tId > 0 && tmId > 0) {
                        db.tournamentTeamDao().insertCrossRef(
                            TournamentTeamCrossRef(tournamentId = tId, teamId = tmId, feePaid = false)
                        )
                    }
                }
            }

            val payArr = root.optJSONArray("tournamentPlayerPayments")
            if (payArr != null) {
                val list = mutableListOf<TournamentPlayerPayment>()
                for (i in 0 until payArr.length()) {
                    val obj = payArr.getJSONObject(i)
                    list.add(
                        TournamentPlayerPayment(
                            tournamentId = obj.getLong("tournamentId"),
                            playerId = obj.getLong("playerId"),
                            teamId = obj.getLong("teamId"),
                            feePaid = obj.optBoolean("feePaid", false)
                        )
                    )
                }
                if (list.isNotEmpty()) {
                    db.tournamentPlayerPaymentDao().upsertAllPayments(list)
                }
            }

            val rosterArr = root.optJSONArray("tournamentRoster")
            if (rosterArr != null) {
                val list = mutableListOf<com.example.data.local.entity.TournamentRosterEntry>()
                for (i in 0 until rosterArr.length()) {
                    val obj = rosterArr.getJSONObject(i)
                    list.add(
                        com.example.data.local.entity.TournamentRosterEntry(
                            tournamentId = obj.getLong("tournamentId"),
                            playerId = obj.getLong("playerId"),
                            originalTeamId = obj.getLong("originalTeamId"),
                            activeTeamId = obj.getLong("activeTeamId"),
                            status = obj.optString("status", com.example.data.local.entity.TournamentRosterEntry.STATUS_ACTIVE)
                        )
                    )
                }
                if (list.isNotEmpty()) {
                    db.tournamentRosterDao().upsertAll(list)
                }
            }

            val matchArr = root.optJSONArray("matches")
            if (matchArr != null) {
                for (i in 0 until matchArr.length()) {
                    val obj = matchArr.getJSONObject(i)
                    val homeId = obj.getLong("homeTeamId")
                    val awayId = obj.getLong("awayTeamId")
                    if (homeId == awayId) continue
                    val m = Match(
                        id = obj.optLong("id", 0),
                        tournamentId = obj.optLong("tournamentId", tObj?.optLong("id", 0) ?: 0),
                        homeTeamId = homeId,
                        awayTeamId = awayId,
                        homeScore = obj.optInt("homeScore", 0),
                        awayScore = obj.optInt("awayScore", 0),
                        homePenalties = if (obj.has("homePenalties") && !obj.isNull("homePenalties")) obj.getInt("homePenalties") else null,
                        awayPenalties = if (obj.has("awayPenalties") && !obj.isNull("awayPenalties")) obj.getInt("awayPenalties") else null,
                        roundName = obj.optString("roundName", "Jornada 1"),
                        status = obj.optString("status", "SCHEDULED"),
                        currentPeriod = obj.optString("currentPeriod", "FIRST_HALF"),
                        elapsedSeconds = obj.optInt("elapsedSeconds", 0),
                        addedTimeSeconds = obj.optInt("addedTimeSeconds", 0),
                        isInAddedTime = obj.optBoolean("isInAddedTime", false),
                        mvpPlayerId = if (obj.has("mvpPlayerId") && !obj.isNull("mvpPlayerId")) obj.getLong("mvpPlayerId") else null,
                        scheduledTimestamp = obj.optLong("scheduledTimestamp", System.currentTimeMillis())
                    )
                    db.matchDao().insertMatch(m)
                }
            }

            val eventsArr = root.optJSONArray("matchEvents")
            if (eventsArr != null) {
                for (i in 0 until eventsArr.length()) {
                    val obj = eventsArr.getJSONObject(i)
                    db.matchEventDao().insertEvent(
                        MatchEvent(
                            id = obj.optLong("id", 0),
                            matchId = obj.getLong("matchId"),
                            teamId = obj.getLong("teamId"),
                            playerId = if (obj.has("playerId") && !obj.isNull("playerId")) obj.getLong("playerId") else null,
                            assistPlayerId = if (obj.has("assistPlayerId") && !obj.isNull("assistPlayerId")) obj.getLong("assistPlayerId") else null,
                            eventType = obj.getString("eventType"),
                            minute = obj.optInt("minute", 0),
                            extraInfo = obj.optString("extraInfo", ""),
                            finePaid = obj.optBoolean("finePaid", false),
                            timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                        )
                    )
                }
            }

            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private fun tournamentToJson(t: Tournament) = JSONObject().apply {
        put("id", t.id)
        put("name", t.name)
        put("edition", t.edition)
        put("entryFee", t.entryFee)
        put("playersPerTeam", t.playersPerTeam)
        put("playersOnField", t.playersOnField)
        put("matchDurationMinutes", t.matchDurationMinutes)
        put("status", t.status)
        put("tournamentType", t.tournamentType)
        put("awardTiming", t.awardTiming)
        put("financesEnabled", t.financesEnabled)
        put("financialModel", t.financialModel)
        put("isHomeAwayEnabled", t.isHomeAwayEnabled)
        put("regularTwoLegged", t.regularTwoLegged)
        put("repechajeTwoLegged", t.repechajeTwoLegged)
        put("semiFinalsTwoLegged", t.semiFinalsTwoLegged)
        put("regularRounds", t.regularRounds)
        put("whatsappGroupUrl", t.whatsappGroupUrl)
        put("championTeamId", t.championTeamId)
        put("runnerUpTeamId", t.runnerUpTeamId)
        put("prizeChampionAmount", t.prizeChampionAmount)
        put("prizeRunnerUpAmount", t.prizeRunnerUpAmount)
        put("prizeTopScorerAmount", t.prizeTopScorerAmount)
        put("prizeTopAssisterAmount", t.prizeTopAssisterAmount)
        put("prizeBestGkAmount", t.prizeBestGkAmount)
        put("prizeMvpAmount", t.prizeMvpAmount)
        put("yellowCardFine", t.yellowCardFine)
        put("redCardFine", t.redCardFine)
    }

    private fun jsonToTournament(obj: JSONObject) = Tournament(
        id = obj.optLong("id", 0),
        name = obj.getString("name"),
        edition = obj.optString("edition", "1"),
        entryFee = obj.optDouble("entryFee", 0.0),
        playersPerTeam = obj.optInt("playersPerTeam", 7),
        playersOnField = obj.optInt("playersOnField", obj.optInt("playersPerTeam", 7)),
        matchDurationMinutes = obj.optInt("matchDurationMinutes", 20),
        status = obj.optString("status", "PLANNING"),
        tournamentType = obj.optString("tournamentType", "LEAGUE"),
        awardTiming = obj.optString("awardTiming", "END_OF_LEAGUE"),
        financesEnabled = obj.optBoolean("financesEnabled", true),
        financialModel = obj.optString("financialModel", "BY_TEAM"),
        isHomeAwayEnabled = obj.optBoolean("isHomeAwayEnabled", false),
        regularTwoLegged = obj.optBoolean("regularTwoLegged", obj.optBoolean("isHomeAwayEnabled", false)),
        repechajeTwoLegged = obj.optBoolean("repechajeTwoLegged", false),
        semiFinalsTwoLegged = obj.optBoolean("semiFinalsTwoLegged", obj.optBoolean("isHomeAwayEnabled", false)),
        regularRounds = obj.optInt("regularRounds", 3).coerceAtLeast(3),
        whatsappGroupUrl = if (obj.has("whatsappGroupUrl") && !obj.isNull("whatsappGroupUrl")) obj.getString("whatsappGroupUrl") else null,
        championTeamId = if (obj.has("championTeamId") && !obj.isNull("championTeamId")) obj.getLong("championTeamId") else null,
        runnerUpTeamId = if (obj.has("runnerUpTeamId") && !obj.isNull("runnerUpTeamId")) obj.getLong("runnerUpTeamId") else null,
        prizeChampionAmount = obj.optDouble("prizeChampionAmount", 0.0),
        prizeRunnerUpAmount = obj.optDouble("prizeRunnerUpAmount", 0.0),
        prizeTopScorerAmount = obj.optDouble("prizeTopScorerAmount", 0.0),
        prizeTopAssisterAmount = obj.optDouble("prizeTopAssisterAmount", 0.0),
        prizeBestGkAmount = obj.optDouble("prizeBestGkAmount", 0.0),
        prizeMvpAmount = obj.optDouble("prizeMvpAmount", 0.0),
        yellowCardFine = obj.optDouble("yellowCardFine", 5.0),
        redCardFine = obj.optDouble("redCardFine", 10.0)
    )

    private fun teamToJson(team: Team, context: Context, includeImages: Boolean) = JSONObject().apply {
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
        if (includeImages && team.customShieldUri != null) {
            val bytes = com.example.util.BitmapAssetCache.readBytesForUri(context, team.customShieldUri)
            if (bytes != null && bytes.isNotEmpty()) {
                put("customShieldSha256", com.example.util.BitmapAssetCache.sha256(bytes))
                put("customShieldRelativePath", "crests/shield_team_${team.id}.png")
                put("customShieldBase64", android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP))
            }
        }
    }

    private fun playerToJson(p: Player, context: Context, includeImages: Boolean) = JSONObject().apply {
        put("id", p.id)
        put("teamId", p.teamId)
        put("name", p.name)
        put("dorsal", p.dorsal)
        put("isGoalkeeper", p.isGoalkeeper)
        put("isCaptain", p.isCaptain)
        put("pitchX", p.pitchX.toDouble())
        put("pitchY", p.pitchY.toDouble())
        put("isStarter", p.isStarter)
        put("cropZoom", p.cropZoom.toDouble())
        put("cropOffsetX", p.cropOffsetX.toDouble())
        put("cropOffsetY", p.cropOffsetY.toDouble())
        put("cropRotation", p.cropRotation.toDouble())
        if (includeImages && p.photoUri != null) {
            val bytes = com.example.util.BitmapAssetCache.readBytesForUri(context, p.photoUri)
            if (bytes != null && bytes.isNotEmpty()) {
                put("photoSha256", com.example.util.BitmapAssetCache.sha256(bytes))
                put("photoRelativePath", "photos/player_${p.id}.png")
                put("photoBase64", android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP))
            }
        }
    }

    private fun tournamentRosterToJson(r: com.example.data.local.entity.TournamentRosterEntry) = JSONObject().apply {
        put("tournamentId", r.tournamentId)
        put("playerId", r.playerId)
        put("originalTeamId", r.originalTeamId)
        put("activeTeamId", r.activeTeamId)
        put("status", r.status)
    }

    private fun buildAssetManifest(
        context: Context,
        teams: List<Team>,
        players: List<Player>,
        includeImages: Boolean
    ): JSONArray {
        val manifest = JSONArray()
        if (!includeImages) return manifest
        teams.forEach { t ->
            if (!t.customShieldUri.isNullOrBlank()) {
                val bytes = com.example.util.BitmapAssetCache.readBytesForUri(context, t.customShieldUri)
                if (bytes != null && bytes.isNotEmpty()) {
                    manifest.put(JSONObject().apply {
                        put("assetId", "team_shield_${t.id}")
                        put("ownerType", "TEAM")
                        put("ownerId", t.id)
                        put("relativePath", "crests/shield_team_${t.id}.png")
                        put("mimeType", "image/png")
                        put("byteSize", bytes.size)
                        put("sha256", com.example.util.BitmapAssetCache.sha256(bytes))
                    })
                }
            }
        }
        players.forEach { p ->
            if (!p.photoUri.isNullOrBlank()) {
                val bytes = com.example.util.BitmapAssetCache.readBytesForUri(context, p.photoUri)
                if (bytes != null && bytes.isNotEmpty()) {
                    manifest.put(JSONObject().apply {
                        put("assetId", "player_photo_${p.id}")
                        put("ownerType", "PLAYER")
                        put("ownerId", p.id)
                        put("relativePath", "photos/player_${p.id}.png")
                        put("mimeType", "image/png")
                        put("byteSize", bytes.size)
                        put("sha256", com.example.util.BitmapAssetCache.sha256(bytes))
                    })
                }
            }
        }
        return manifest
    }

    private fun matchToJson(m: Match) = JSONObject().apply {
        put("id", m.id)
        put("tournamentId", m.tournamentId)
        put("homeTeamId", m.homeTeamId)
        put("awayTeamId", m.awayTeamId)
        put("homeScore", m.homeScore)
        put("awayScore", m.awayScore)
        if (m.homePenalties != null) put("homePenalties", m.homePenalties)
        if (m.awayPenalties != null) put("awayPenalties", m.awayPenalties)
        put("roundName", m.roundName)
        put("status", m.status)
        put("currentPeriod", m.currentPeriod)
        put("elapsedSeconds", m.elapsedSeconds)
        put("addedTimeSeconds", m.addedTimeSeconds)
        put("isInAddedTime", m.isInAddedTime)
        if (m.mvpPlayerId != null) put("mvpPlayerId", m.mvpPlayerId)
        put("scheduledTimestamp", m.scheduledTimestamp)
    }

    private fun matchEventToJson(e: MatchEvent) = JSONObject().apply {
        put("id", e.id)
        put("matchId", e.matchId)
        put("teamId", e.teamId)
        if (e.playerId != null) put("playerId", e.playerId)
        if (e.assistPlayerId != null) put("assistPlayerId", e.assistPlayerId)
        put("eventType", e.eventType)
        put("minute", e.minute)
        if (e.extraInfo.isNotEmpty()) put("extraInfo", e.extraInfo)
        put("finePaid", e.finePaid)
        put("timestamp", e.timestamp)
    }

    // --- Tournament-scoped Roster (isolated from global players.teamId) ---
    fun getTournamentRosterEntriesFlow(tournamentId: Long) =
        db.tournamentRosterDao().getEntriesForTournament(tournamentId)

    suspend fun getTournamentRosterEntriesOnce(tournamentId: Long) =
        db.tournamentRosterDao().getEntriesForTournamentOnce(tournamentId)

    suspend fun loanPlayerInTournament(
        tournamentId: Long,
        playerId: Long,
        originalTeamId: Long,
        toTeamId: Long
    ) = withContext(Dispatchers.IO) {
        db.tournamentRosterDao().upsert(
            com.example.data.local.entity.TournamentRosterEntry(
                tournamentId = tournamentId,
                playerId = playerId,
                originalTeamId = originalTeamId,
                activeTeamId = toTeamId,
                status = com.example.data.local.entity.TournamentRosterEntry.STATUS_LOANED
            )
        )
    }

    suspend fun removePlayerFromTournament(
        tournamentId: Long,
        playerId: Long,
        originalTeamId: Long
    ) = withContext(Dispatchers.IO) {
        db.tournamentRosterDao().upsert(
            com.example.data.local.entity.TournamentRosterEntry(
                tournamentId = tournamentId,
                playerId = playerId,
                originalTeamId = originalTeamId,
                activeTeamId = originalTeamId,
                status = com.example.data.local.entity.TournamentRosterEntry.STATUS_REMOVED
            )
        )
    }

    suspend fun restorePlayerInTournament(
        tournamentId: Long,
        playerId: Long,
        originalTeamId: Long
    ) = withContext(Dispatchers.IO) {
        db.tournamentRosterDao().upsert(
            com.example.data.local.entity.TournamentRosterEntry(
                tournamentId = tournamentId,
                playerId = playerId,
                originalTeamId = originalTeamId,
                activeTeamId = originalTeamId,
                status = com.example.data.local.entity.TournamentRosterEntry.STATUS_ACTIVE
            )
        )
    }

    suspend fun updatePlayerPitchPosition(
        playerId: Long,
        pitchX: Float,
        pitchY: Float,
        isStarter: Boolean
    ) = withContext(Dispatchers.IO) {
        val current = db.playerDao().getPlayerById(playerId) ?: return@withContext
        db.playerDao().updatePlayer(
            current.copy(
                pitchX = pitchX,
                pitchY = pitchY,
                isStarter = isStarter
            )
        )
    }

    suspend fun updatePlayerPhotoAndCrop(
        playerId: Long,
        photoUri: String,
        cropZoom: Float,
        cropOffsetX: Float,
        cropOffsetY: Float,
        cropRotation: Float
    ) = withContext(Dispatchers.IO) {
        val current = db.playerDao().getPlayerById(playerId) ?: return@withContext
        com.example.util.BitmapAssetCache.evictOwner("player_photo", playerId)
        db.playerDao().updatePlayer(
            current.copy(
                photoUri = photoUri,
                cropZoom = cropZoom,
                cropOffsetX = cropOffsetX,
                cropOffsetY = cropOffsetY,
                cropRotation = cropRotation
            )
        )
    }

    suspend fun setMatchEventFinePaid(eventId: Long, paid: Boolean) = withContext(Dispatchers.IO) {
        val allTournaments = db.tournamentDao().getAllTournamentsOnce()
        val target = allTournaments
            .flatMap { db.matchEventDao().getAllEventsForTournamentOnce(it.id) }
            .firstOrNull { it.id == eventId } ?: return@withContext
        db.matchEventDao().insertEvent(target.copy(finePaid = paid))
    }
}
