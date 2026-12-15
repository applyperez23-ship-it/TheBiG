package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.local.entity.TournamentPlayerPayment
import kotlinx.coroutines.flow.Flow

@Dao
interface TournamentPlayerPaymentDao {
    @Query("SELECT * FROM tournament_player_payments WHERE tournamentId = :tournamentId")
    fun getPaymentsForTournament(tournamentId: Long): Flow<List<TournamentPlayerPayment>>

    @Query("SELECT * FROM tournament_player_payments WHERE tournamentId = :tournamentId")
    suspend fun getPaymentsForTournamentOnce(tournamentId: Long): List<TournamentPlayerPayment>

    @Query("SELECT * FROM tournament_player_payments")
    suspend fun getAllPaymentsOnce(): List<TournamentPlayerPayment>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPayment(payment: TournamentPlayerPayment)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllPayments(payments: List<TournamentPlayerPayment>)

    @Query("UPDATE tournament_player_payments SET feePaid = :feePaid WHERE tournamentId = :tournamentId AND teamId = :teamId")
    suspend fun setTeamPlayersPayment(tournamentId: Long, teamId: Long, feePaid: Boolean)

    @Query("DELETE FROM tournament_player_payments WHERE tournamentId = :tournamentId AND teamId = :teamId")
    suspend fun deletePaymentsForTeamInTournament(tournamentId: Long, teamId: Long)
}
