package com.nuvio.app.totaleclipse

import com.nuvio.app.core.logging.InAppLogger
import com.nuvio.app.features.livetv.LiveTvSportsFollows
import com.nuvio.app.features.livetv.LiveTvSportsRepository
import com.nuvio.app.features.livetv.hasTeams
import com.nuvio.app.features.livetv.liveTvSportsLeague
import com.nuvio.app.features.profiles.ProfileRepository
import kotlinx.coroutines.CancellationException

/**
 * Total Eclipse: the teams followed and "Hide Scores" now live in upstream's [LiveTvSportsFollows]
 * (1.1.0). This moves the choices made before that over, and spots followed teams in titles.
 */
internal object TotalEclipseSportsPrefs {
    private const val TEAMS = "totaleclipse.sports.teams."
    private const val HIDE_SCORES = "totaleclipse.sports.hideScores."

    /**
     * Moves this profile's old choices to SportsHub, once. Old teams were kept as "league:Team
     * Name"; SportsHub wants ESPN's team number, so each league's team list is asked for. Teams
     * whose list can't be fetched stay for the next time.
     */
    suspend fun moveToSportsHub() {
        val profile = ProfileRepository.activeProfileId
        LiveTvSportsFollows.sync()
        if (HouseholdCloudStore.loadLocal(HIDE_SCORES + profile) == "yes" && !LiveTvSportsFollows.state.value.hideScores) {
            LiveTvSportsFollows.toggleHideScores()
        }
        HouseholdCloudStore.saveLocal(HIDE_SCORES + profile, "")
        var waiting = HouseholdCloudStore.loadLocal(TEAMS + profile)?.split('\n')?.filter(String::isNotBlank).orEmpty()
        for ((leagueId, keys) in waiting.groupBy { it.substringBefore(':') }) {
            val league = liveTvSportsLeague(leagueId)
            val teams = if (league?.hasTeams != true) emptyList() else try {
                LiveTvSportsRepository.teams(league).ifEmpty { null }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                null
            } ?: continue
            if (ProfileRepository.activeProfileId != profile) return
            for (key in keys) {
                val name = key.substringAfter(':').trim()
                val team = teams.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: continue
                if (team.key !in LiveTvSportsFollows.state.value.teamKeys) LiveTvSportsFollows.toggleTeam(team)
            }
            waiting = waiting - keys.toSet()
            HouseholdCloudStore.saveLocal(TEAMS + profile, waiting.joinToString("\n"))
            InAppLogger.info("TotalEclipseSports", "moved ${keys.size} followed teams ($leagueId) to SportsHub")
        }
    }

    /** The followed teams as "league:Team Name". */
    fun followedNames(): Set<String> =
        LiveTvSportsFollows.state.value.teams.mapTo(mutableSetOf()) { "${it.leagueId}:${it.name}" }

    /**
     * Whether a programme title ("Dolphins at Jets", "Coming up: Lakers at Suns") names a followed
     * team: the team's last word ("Miami Dolphins" → "dolphins"), as event slots use short names.
     */
    fun titleMentionsFollowed(title: String, teams: Set<String> = followedNames()): Boolean {
        if (teams.isEmpty()) return false
        val words = title.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).toSet()
        return teams.any { team ->
            val nickname = team.substringAfter(':').trim().split(' ').lastOrNull()?.lowercase()
            !nickname.isNullOrBlank() && nickname.length > 2 && nickname in words
        }
    }
}
