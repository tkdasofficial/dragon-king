package com.dragonking.android.backend

import org.json.JSONArray
import org.json.JSONObject

data class SocialPlayerSummary(
    val userId: String,
    val playerUid: String = "",
    val username: String = "DragonHero",
    val avatarId: String = "avatar_red_dragon",
    val frameId: String = "frame_obsidian_gold",
    val titleId: String = "title_ember_hatchling",
    val accountLevel: Int = 1,
    val likesCount: Int = 0,
    val totalLevelClears: Int = 0,
    val isFriend: Boolean = false,
    val incomingRequestId: String? = null,
    val outgoingRequestId: String? = null,
    val friendshipId: String? = null,
    val sinceIso: String = ""
)

data class IncomingFriendRequestItem(
    val requestId: String,
    val sender: SocialPlayerSummary,
    val createdAt: String = ""
)

data class OutgoingFriendRequestItem(
    val requestId: String,
    val receiver: SocialPlayerSummary,
    val createdAt: String = ""
)

data class FriendsSnapshot(
    val friends: List<SocialPlayerSummary> = emptyList(),
    val incomingRequests: List<IncomingFriendRequestItem> = emptyList(),
    val outgoingRequests: List<OutgoingFriendRequestItem> = emptyList()
)

data class OtherPlayerProfileDetails(
    val userId: String,
    val playerUid: String = "",
    val username: String = "DragonHero",
    val avatarId: String = "avatar_red_dragon",
    val frameId: String = "frame_obsidian_gold",
    val titleId: String = "title_ember_hatchling",
    val bio: String = "",
    val accountLevel: Int = 1,
    val totalXp: Long = 0L,
    val totalLevelClears: Int = 0,
    val highestUnlockedLevel: Int = 1,
    val totalStars: Int = 0,
    val equippedCharacterId: String = "char_red_dragon",
    val equippedCosmeticId: String? = null,
    val likesCount: Int = 0,
    val likedByMe: Boolean = false,
    val isFriend: Boolean = false,
    val incomingRequestId: String? = null,
    val outgoingRequestId: String? = null
)

data class TeamMemberInfo(
    val userId: String,
    val playerUid: String = "",
    val username: String = "DragonHero",
    val avatarId: String = "avatar_red_dragon",
    val accountLevel: Int = 1,
    val role: String = "MEMBER",
    val highestUnlockedLevel: Int = 1
)

data class PlayerTeamState(
    val teamId: String? = null,
    val teamMode: String = "SOLO",
    val maxCapacity: Int = 1,
    val status: String = "OPEN",
    val leaderId: String = "",
    val members: List<TeamMemberInfo> = emptyList(),
    val hasActiveWorldRequest: Boolean = false,
    val selectedLevelId: String = "level-1",
    val activeMatchId: String? = null
)

data class WorldRequestItem(
    val requestId: String,
    val teamId: String,
    val creatorId: String,
    val creatorPlayerUid: String = "",
    val creatorUsername: String = "DragonHero",
    val creatorAvatarId: String = "avatar_red_dragon",
    val creatorAccountLevel: Int = 1,
    val requestedMode: String = "SQUAD",
    val currentTeamSize: Int = 1,
    val maxCapacity: Int = 4,
    val createdAt: String = "",
    val expiresAt: String = ""
)

data class WorldRequestsSnapshot(
    val teamState: PlayerTeamState = PlayerTeamState(),
    val worldRequests: List<WorldRequestItem> = emptyList(),
    val ttlSeconds: Int = 300,
    val switchedFromSoloToSquad: Boolean = false
)

internal object Stage1SocialParsers {
    private fun JSONObject.optNullableString(key: String): String? {
        if (isNull(key)) return null
        return optString(key).takeIf { it.isNotBlank() && it != "null" }
    }

    fun parsePlayerSummary(obj: JSONObject?, forceFriend: Boolean = false): SocialPlayerSummary? {
        if (obj == null) return null
        val userId = obj.optNullableString("user_id") ?: return null
        return SocialPlayerSummary(
            userId = userId,
            playerUid = obj.optString("player_uid", ""),
            username = obj.optNullableString("username") ?: "DragonHero",
            avatarId = obj.optNullableString("avatar_id") ?: "avatar_red_dragon",
            frameId = obj.optNullableString("frame_id") ?: "frame_obsidian_gold",
            titleId = obj.optNullableString("title_id") ?: "title_ember_hatchling",
            accountLevel = obj.optInt("account_level", 1).coerceAtLeast(1),
            likesCount = obj.optInt("likes_count", 0).coerceAtLeast(0),
            totalLevelClears = obj.optInt("total_level_clears", 0).coerceAtLeast(0),
            isFriend = forceFriend || obj.optBoolean("is_friend", false),
            incomingRequestId = obj.optNullableString("incoming_request_id"),
            outgoingRequestId = obj.optNullableString("outgoing_request_id"),
            friendshipId = obj.optNullableString("friendship_id"),
            sinceIso = obj.optNullableString("since_iso") ?: ""
        )
    }

    fun parseFriendsSnapshot(root: JSONObject?): FriendsSnapshot {
        if (root == null) return FriendsSnapshot()
        val friendsArr = root.optJSONArray("friends") ?: JSONArray()
        val friends = buildList {
            for (i in 0 until friendsArr.length()) {
                parsePlayerSummary(friendsArr.optJSONObject(i), forceFriend = true)?.let { add(it) }
            }
        }

        val incomingArr = root.optJSONArray("incoming_requests") ?: JSONArray()
        val incoming = buildList {
            for (i in 0 until incomingArr.length()) {
                val item = incomingArr.optJSONObject(i) ?: continue
                val reqId = item.optNullableString("request_id") ?: continue
                val sender = parsePlayerSummary(item.optJSONObject("sender")) ?: continue
                add(
                    IncomingFriendRequestItem(
                        requestId = reqId,
                        sender = sender,
                        createdAt = item.optNullableString("created_at") ?: ""
                    )
                )
            }
        }

        val outgoingArr = root.optJSONArray("outgoing_requests") ?: JSONArray()
        val outgoing = buildList {
            for (i in 0 until outgoingArr.length()) {
                val item = outgoingArr.optJSONObject(i) ?: continue
                val reqId = item.optNullableString("request_id") ?: continue
                val receiver = parsePlayerSummary(item.optJSONObject("receiver")) ?: continue
                add(
                    OutgoingFriendRequestItem(
                        requestId = reqId,
                        receiver = receiver,
                        createdAt = item.optNullableString("created_at") ?: ""
                    )
                )
            }
        }

        return FriendsSnapshot(
            friends = friends,
            incomingRequests = incoming,
            outgoingRequests = outgoing
        )
    }

    fun parseSearchPlayers(root: JSONObject?): List<SocialPlayerSummary> {
        val arr = root?.optJSONArray("players") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                parsePlayerSummary(arr.optJSONObject(i))?.let { add(it) }
            }
        }
    }

    fun parseOtherPlayerProfile(root: JSONObject?): OtherPlayerProfileDetails? {
        val p = root?.optJSONObject("player_profile") ?: return null
        val userId = p.optNullableString("user_id") ?: return null
        return OtherPlayerProfileDetails(
            userId = userId,
            playerUid = p.optString("player_uid", ""),
            username = p.optNullableString("username") ?: "DragonHero",
            avatarId = p.optNullableString("avatar_id") ?: "avatar_red_dragon",
            frameId = p.optNullableString("frame_id") ?: "frame_obsidian_gold",
            titleId = p.optNullableString("title_id") ?: "title_ember_hatchling",
            bio = p.optNullableString("bio") ?: "",
            accountLevel = p.optInt("account_level", 1).coerceAtLeast(1),
            totalXp = p.optLong("total_xp", 0L).coerceAtLeast(0L),
            totalLevelClears = p.optInt("total_level_clears", 0).coerceAtLeast(0),
            highestUnlockedLevel = p.optInt("highest_unlocked_level", 1).coerceAtLeast(1),
            totalStars = p.optInt("total_stars", 0).coerceAtLeast(0),
            equippedCharacterId = p.optNullableString("equipped_character_id") ?: "char_red_dragon",
            equippedCosmeticId = p.optNullableString("equipped_cosmetic_id"),
            likesCount = p.optInt("likes_count", 0).coerceAtLeast(0),
            likedByMe = p.optBoolean("liked_by_me", false),
            isFriend = p.optBoolean("is_friend", false),
            incomingRequestId = p.optNullableString("incoming_request_id"),
            outgoingRequestId = p.optNullableString("outgoing_request_id")
        )
    }

    fun parseTeamState(obj: JSONObject?): PlayerTeamState {
        if (obj == null) return PlayerTeamState()
        val membersArr = obj.optJSONArray("members") ?: JSONArray()
        val members = buildList {
            for (i in 0 until membersArr.length()) {
                val m = membersArr.optJSONObject(i) ?: continue
                val uid = m.optNullableString("user_id") ?: continue
                add(
                    TeamMemberInfo(
                        userId = uid,
                        playerUid = m.optString("player_uid", ""),
                        username = m.optNullableString("username") ?: "DragonHero",
                        avatarId = m.optNullableString("avatar_id") ?: "avatar_red_dragon",
                        accountLevel = m.optInt("account_level", 1).coerceAtLeast(1),
                        role = m.optNullableString("role") ?: "MEMBER",
                        highestUnlockedLevel = m.optInt("highest_unlocked_level", 1).coerceAtLeast(1)
                    )
                )
            }
        }
        return PlayerTeamState(
            teamId = obj.optNullableString("team_id"),
            teamMode = obj.optNullableString("team_mode")?.uppercase() ?: "SOLO",
            maxCapacity = obj.optInt("max_capacity", 1).coerceIn(1, 4),
            status = obj.optNullableString("status")?.uppercase() ?: "OPEN",
            leaderId = obj.optNullableString("leader_id") ?: "",
            members = members,
            hasActiveWorldRequest = obj.optBoolean("has_active_world_request", false),
            selectedLevelId = obj.optNullableString("selected_level_id") ?: "level-1",
            activeMatchId = obj.optNullableString("active_match_id")
        )
    }

    fun parseWorldRequestsSnapshot(root: JSONObject?): WorldRequestsSnapshot {
        if (root == null) return WorldRequestsSnapshot()
        val teamState = parseTeamState(root.optJSONObject("team_state"))
        val reqArr = root.optJSONArray("world_requests") ?: JSONArray()
        val list = buildList {
            for (i in 0 until reqArr.length()) {
                val r = reqArr.optJSONObject(i) ?: continue
                val reqId = r.optNullableString("request_id") ?: continue
                val teamId = r.optNullableString("team_id") ?: continue
                val creatorId = r.optNullableString("creator_id") ?: continue
                add(
                    WorldRequestItem(
                        requestId = reqId,
                        teamId = teamId,
                        creatorId = creatorId,
                        creatorPlayerUid = r.optString("creator_player_uid", ""),
                        creatorUsername = r.optNullableString("creator_username") ?: "DragonHero",
                        creatorAvatarId = r.optNullableString("creator_avatar_id") ?: "avatar_red_dragon",
                        creatorAccountLevel = r.optInt("creator_account_level", 1).coerceAtLeast(1),
                        requestedMode = r.optNullableString("requested_mode")?.uppercase() ?: "SQUAD",
                        currentTeamSize = r.optInt("current_team_size", 1).coerceAtLeast(1),
                        maxCapacity = r.optInt("max_capacity", 4).coerceIn(2, 4),
                        createdAt = r.optNullableString("created_at") ?: "",
                        expiresAt = r.optNullableString("expires_at") ?: ""
                    )
                )
            }
        }
        return WorldRequestsSnapshot(
            teamState = teamState,
            worldRequests = list,
            ttlSeconds = root.optInt("ttl_seconds", 300).coerceAtLeast(30),
            switchedFromSoloToSquad = root.optBoolean("switched_from_solo_to_squad", false)
        )
    }
}
