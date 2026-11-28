package de.dartvision.neo

import de.dartvision.neo.domain.*
import org.json.JSONArray
import org.json.JSONObject

/** Strict schema for raw drafts; never trims names or silently repairs damaged input. */
object SetupDraftCodec {
    fun encode(draft: SetupDraft): String = JSONObject().apply {
        put("schema", 1); put("count", draft.playerCount); put("names", JSONArray(draft.rawNames))
        put("mode", draft.mode.name); put("step", draft.step.name); put("inProgress", draft.inProgress)
    }.toString()

    fun decode(value: String): SetupDraft {
        val j=JSONObject(value)
        require(j.get("schema") is Int && j.getInt("schema")==1) { "Unbekannte Entwurfsversion" }
        require(j.get("count") is Int && j.get("inProgress") is Boolean)
        require(j.get("mode") is String && j.get("step") is String)
        val names=j.getJSONArray("names")
        require((0 until names.length()).all { names.get(it) is String })
        return SetupDraft(j.getInt("count"), (0 until names.length()).map { names.getString(it) },
            GameMode.valueOf(j.getString("mode")), SetupStep.valueOf(j.getString("step")), j.getBoolean("inProgress"))
    }
}
