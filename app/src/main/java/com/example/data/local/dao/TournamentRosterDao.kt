package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.TournamentRosterEntry
import kotlinx.coroutines.flow.Flow

@Dao
interface TournamentRosterDao {
    @Query("SELECT * FROM tournament_roster_entries WHERE tournamentId = :tournamentId")
    fun getEntriesForTournament(tournamentId: Long): Flow<List<TournamentRosterEntry>>

    @Query("SELECT * FROM tournament_roster_entries WHERE tournamentId = :tournamentId")
    suspend fun getEntriesForTournamentOnce(tournamentId: Long): List<TournamentRosterEntry>

    @Query("SELECT * FROM tournament_roster_entries")
    suspend fun getAllEntriesOnce(): List<TournamentRosterEntry>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: TournamentRosterEntry)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<TournamentRosterEntry>)

    @Query("DELETE FROM tournament_roster_entries WHERE tournamentId = :tournamentId AND playerId = :playerId")
    suspend fun deleteEntry(tournamentId: Long, playerId: Long)

    @Query("DELETE FROM tournament_roster_entries")
    suspend fun clearAll()
}
