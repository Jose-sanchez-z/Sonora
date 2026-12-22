package com.sonora.player.data

import com.sonora.player.domain.*

internal fun Song.target(p: Proposal) =
    copy(name = p.name, title = p.title, artist = p.artist, album = p.album)

internal val Song.directory
    get() = "$volume/$folder"

internal fun validProposal(s: Song, p: Proposal) =
    p.title.isNotBlank() && runCatching { fileName(s.name, p.name) }.isSuccess

// Approval is for one exact file revision and proposal. A scan or a new suggestion
// must never silently extend the write request.
internal class RenameReview(plan: Map<Song, Proposal>, approved: Map<Song, Proposal>) {
    private val requested =
        plan.filter { (s, p) -> approved[s] == p && s != s.target(p) && validProposal(s, p) }
    private val names =
        NameReservations(
            plan.map { (s, _) ->
                NameTarget(s.id, s.directory, s.name, requested[s]?.name ?: s.name)
            }
        )

    fun conflict(s: Song, p: Proposal) = names.taken(s.id, s.directory, p.name)

    fun alternative(s: Song, p: Proposal) = names.alternative(s.id, s.directory, p.name)

    val chosen = requested.filter { (s, p) -> !conflict(s, p) }
}
