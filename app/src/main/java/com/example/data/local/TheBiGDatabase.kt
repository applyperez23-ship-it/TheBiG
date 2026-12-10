package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.local.dao.MatchDao
import com.example.data.local.dao.MatchEventDao
import com.example.data.local.dao.PlayerDao
import com.example.data.local.dao.TeamDao
import com.example.data.local.dao.TournamentDao
import com.example.data.local.dao.TournamentTeamDao
import com.example.data.local.entity.Match
import com.example.data.local.entity.MatchEvent
import com.example.data.local.entity.Player
import com.example.data.local.entity.Team
import com.example.data.local.entity.Tournament
import com.example.data.local.entity.TournamentTeamCrossRef

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        Tournament::class,
        Team::class,
        Player::class,
        TournamentTeamCrossRef::class,
        Match::class,
        MatchEvent::class
    ],
    version = 9,
    exportSchema = false
)
abstract class TheBiGDatabase : RoomDatabase() {
    abstract fun tournamentDao(): TournamentDao
    abstract fun teamDao(): TeamDao
    abstract fun playerDao(): PlayerDao
    abstract fun tournamentTeamDao(): TournamentTeamDao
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

        fun getDatabase(context: Context): TheBiGDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    TheBiGDatabase::class.java,
                    "thebig_football.db"
                )
                    .addMigrations(MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

