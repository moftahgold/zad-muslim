package com.zadalmuslim.app.data

import android.content.Context
import org.json.JSONObject

/**
 * One famous muezzin. The recordings belong to their owners, so none of them is in the app until the owner
 * agrees: [page] is where the user can hear the adhan and get it for their own use. One whose owner has agreed
 * moves to [com.zadalmuslim.app.alarm.Sounds].
 */
data class Muezzin(val id: String, val name: String, val about: String, val fajr: Boolean, val page: String)

data class MuezzinGroup(val title: String, val muezzins: List<Muezzin>)

object Muezzins {
    fun load(context: Context): List<MuezzinGroup> {
        val groups = JSONObject(context.assets.open("muezzins.json").use { String(it.readBytes()) }).getJSONArray("groups")
        return List(groups.length()) { groups.getJSONObject(it) }.map { group ->
            val items = group.getJSONArray("i")
            MuezzinGroup(
                group.getString("t"),
                List(items.length()) { items.getJSONObject(it) }.map {
                    Muezzin(it.getString("id"), it.getString("n"), it.getString("a"), it.optInt("r") == 1, it.getString("p"))
                },
            )
        }
    }
}
