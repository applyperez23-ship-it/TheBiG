package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.dao.MatchDao
import com.example.data.local.dao.MatchEventDao
import com.example.data.local.dao.PlayerDao
import com.example.data.local.dao.TeamDao
import com.example.data.local.dao.TournamentDao
import com.example.data.local.dao.TournamentPlayerPaymentDao
import com.example.data.local.dao.TournamentRosterDao
import com.example.data.local.dao.TournamentTeamDao
import com.example.data.local.entity.Match
import com.example.data.local.entity.MatchEvent
import com.example.data.local.entity.Player
import com.example.data.local.entity.Team
import com.example.data.local.entity.Tournament
import com.example.data.local.entity.TournamentPlayerPayment
import com.example.data.local.entity.TournamentRosterEntry
import com.example.data.local.entity.TournamentTeamCrossRef

@Database(
    entities = [
        Tournament::class,
        Team::class,
        Player::class,
        TournamentTeamCrossRef::class,
        TournamentPlayerPayment::class,
        TournamentRosterEntry::class,
        Match::class,
        MatchEvent::class
    ],
    version = 11,
    exportSchema = false
)
abstract class TheBiGDatabase : RoomDatabase() {
    abstract fun tournamentDao(): TournamentDao
    abstract fun teamDao(): TeamDao
    abstract fun playerDao(): PlayerDao
    abstract fun tournamentTeamDao(): TournamentTeamDao
    abstract fun tournamentPlayerPaymentDao(): TournamentPlayerPaymentDao
    abstract fun tournamentRosterDao(): TournamentRosterDao
    abstract fun matchDao(): MatchDao
    abstract fun matchEventDao(): MatchEventDao

    companion object {
        @Volatile
        private var INSTANCE: TheBiGDatabase? = null

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE players ADD COLUMN photoUri TEXT DEFAULT NULL")
                database.execSQL("ALTER TABLE tournaments ADD COLUMN prizeTeamEnabled INTEGER NOT NULL DEFAULT 1")
                database.execSQL("ALTER TABLE tournaments ADD COLUMN prizeTeamAmount REAL NOT NULL DEFAULT 0.0")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE tournaments ADD COLUMN whatsappGroupUrl TEXT DEFAULT NULL")
                database.execSQL("ALTER TABLE tournaments ADD COLUMN isHomeAwayEnabled INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE tournaments ADD COLUMN regularRounds INTEGER NOT NULL DEFAULT 3")
                database.execSQL("ALTER TABLE tournament_teams ADD COLUMN isWithdrawn INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE tournaments ADD COLUMN financesEnabled INTEGER NOT NULL DEFAULT 1")
                database.execSQL("ALTER TABLE tournaments ADD COLUMN playersOnField INTEGER NOT NULL DEFAULT 7")
                database.execSQL("ALTER TABLE tournaments ADD COLUMN regularTwoLegged INTEGER NOT NULL DEFAULT 0")
                database.execSQL("ALTER TABLE tournaments ADD COLUMN repechajeTwoLegged INTEGER NOT NULL DEFAULT 0")
                database.execSQL("ALTER TABLE tournaments ADD COLUMN semiFinalsTwoLegged INTEGER NOT NULL DEFAULT 0")
                database.execSQL("UPDATE tournaments SET playersOnField = playersPerTeam")
                database.execSQL("UPDATE tournaments SET regularTwoLegged = isHomeAwayEnabled, semiFinalsTwoLegged = isHomeAwayEnabled")
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS tournament_player_payments (
                        tournamentId INTEGER NOT NULL,
                        playerId INTEGER NOT NULL,
                        teamId INTEGER NOT NULL,
                        feePaid INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(tournamentId, playerId),
                        FOREIGN KEY(tournamentId) REFERENCES tournaments(id) ON DELETE CASCADE,
                        FOREIGN KEY(playerId) REFERENCES players(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                database.execSQL("CREATE INDEX IF NOT EXISTS index_tournament_player_payments_tournamentId ON tournament_player_payments(tournamentId)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_tournament_player_payments_playerId ON tournament_player_payments(playerId)")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE players ADD COLUMN pitchX REAL NOT NULL DEFAULT -1.0")
                database.execSQL("ALTER TABLE players ADD COLUMN pitchY REAL NOT NULL DEFAULT -1.0")
                database.execSQL("ALTER TABLE players ADD COLUMN isStarter INTEGER NOT NULL DEFAULT 1")
                database.execSQL("ALTER TABLE players ADD COLUMN cropZoom REAL NOT NULL DEFAULT 1.0")
                database.execSQL("ALTER TABLE players ADD COLUMN cropOffsetX REAL NOT NULL DEFAULT 0.0")
                database.execSQL("ALTER TABLE players ADD COLUMN cropOffsetY REAL NOT NULL DEFAULT 0.0")
                database.execSQL("ALTER TABLE players ADD COLUMN cropRotation REAL NOT NULL DEFAULT 0.0")

                database.execSQL("ALTER TABLE matches ADD COLUMN addedTimeSeconds INTEGER NOT NULL DEFAULT 0")
                database.execSQL("ALTER TABLE matches ADD COLUMN isInAddedTime INTEGER NOT NULL DEFAULT 0")

                database.execSQL("ALTER TABLE match_events ADD COLUMN finePaid INTEGER NOT NULL DEFAULT 0")

                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS tournament_roster_entries (
                        tournamentId INTEGER NOT NULL,
                        playerId INTEGER NOT NULL,
                        originalTeamId INTEGER NOT NULL,
                        activeTeamId INTEGER NOT NULL,
                        status TEXT NOT NULL DEFAULT 'ACTIVE',
                        PRIMARY KEY(tournamentId, playerId),
                        FOREIGN KEY(tournamentId) REFERENCES tournaments(id) ON DELETE CASCADE,
                        FOREIGN KEY(playerId) REFERENCES players(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                database.execSQL("CREATE INDEX IF NOT EXISTS index_tournament_roster_entries_tournamentId ON tournament_roster_entries(tournamentId)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_tournament_roster_entries_playerId ON tournament_roster_entries(playerId)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_tournament_roster_entries_activeTeamId ON tournament_roster_entries(activeTeamId)")
            }
        }

        fun getDatabase(context: Context): TheBiGDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    TheBiGDatabase::class.java,
                    "thebig_football.db"
                )
                    .addMigrations(MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
