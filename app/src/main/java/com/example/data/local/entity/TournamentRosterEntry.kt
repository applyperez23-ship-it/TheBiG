package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/**
 * Tournament-scoped player roster record.
 * Keeps player removals and temporary loans strictly isolated to a single tournament
 * without mutating the player's global club assignment (`players.teamId`).
 *
 * status:
 *  - "ACTIVE"  : Enrolled normally with original/current team in this tournament
 *  - "LOANED"  : Temporarily loaned to [activeTeamId] for this tournament only
 *  - "REMOVED" : Removed from this tournament only (still belongs to global club)
 */
@Entity(
    tableName = "tournament_roster_entries",
    primaryKeys = ["tournamentId", "playerId"],
    foreignKeys = [
        ForeignKey(
            entity = Tournament::class,
            parentColumns = ["id"],
            childColumns = ["tournamentId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = Player::class,
            parentColumns = ["id"],
            childColumns = ["playerId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["tournamentId"]),
        Index(value = ["playerId"]),
        Index(value = ["activeTeamId"])
    ]
)
data class TournamentRosterEntry(
    val tournamentId: Long,
    val playerId: Long,
    val originalTeamId: Long,
    val activeTeamId: Long,
    val status: String = STATUS_ACTIVE
) {
    companion object {
        const val STATUS_ACTIVE = "ACTIVE"
        const val STATUS_LOANED = "LOANED"
        const val STATUS_REMOVED = "REMOVED"
    }
}
