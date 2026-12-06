package com.example.data

import com.example.data.local.ListeningHistoryEntity
import com.example.model.MediaTrack
import com.example.model.RecommendedTrack

object RecommendationEngine {

    fun recommend(
        allTracks: List<MediaTrack>,
        history: List<ListeningHistoryEntity>,
        preferredGenres: List<String>,
        favoriteTrackIds: Set<String>,
        currentTrackId: String?
    ): List<RecommendedTrack> {
        if (allTracks.isEmpty()) return emptyList()

        val genreScores = mutableMapOf<String, Double>()
        val artistScores = mutableMapOf<String, Double>()
        val now = System.currentTimeMillis()

        preferredGenres.forEachIndexed { idx, genre ->
            val weight = 30.0 - (idx * 3.0).coerceAtMost(15.0)
            genreScores[genre] = (genreScores[genre] ?: 0.0) + weight
        }

        val trackLookup = allTracks.associateBy { it.id }
        favoriteTrackIds.forEach { favId ->
            trackLookup[favId]?.let { fav ->
                genreScores[fav.genre] = (genreScores[fav.genre] ?: 0.0) + 18.0
                artistScores[fav.artist] = (artistScores[fav.artist] ?: 0.0) + 14.0
            }
        }

        history.forEach { entry ->
            val ageHours = ((now - entry.lastPlayedAtMs).coerceAtLeast(0L) / 3_600_000.0)
            val recencyFactor = 1.0 / (1.0 + ageHours / 24.0)
            val score = entry.playCount.coerceAtMost(12) * 5.0 * recencyFactor
            genreScores[entry.genre] = (genreScores[entry.genre] ?: 0.0) + score
            artistScores[entry.artist] = (artistScores[entry.artist] ?: 0.0) + score * 0.8
        }

        return allTracks
            .filter { it.id != currentTrackId }
            .map { track ->
                val gScore = genreScores[track.genre] ?: 6.0
                val aScore = artistScores[track.artist] ?: 0.0
                val favBonus = if (track.id in favoriteTrackIds) 10.0 else 0.0
                val videoBonus = if (track.hasVideo) 4.0 else 0.0
                val rawScore = (52.0 + gScore + aScore + favBonus + videoBonus).coerceIn(64.0, 99.0)

                val reason = when {
                    track.genre in preferredGenres -> "Matches your ${track.genre} preference"
                    aScore > 0.0 -> "Because you listen to ${track.artist}"
                    gScore > 12.0 -> "Inspired by your ${track.genre} history"
                    track.hasVideo -> "Spatial Audio + 16:9 Music Video"
                    else -> "Trending in AuraPlay"
                }

                RecommendedTrack(
                    track = track,
                    matchPercent = rawScore.toInt(),
                    reason = reason
                )
            }
            .sortedByDescending { it.matchPercent }
            .take(5)
    }
}
