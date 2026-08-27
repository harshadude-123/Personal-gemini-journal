package com.example.model

data class JournalMessage(
    val id: String = "",
    val sender: String = "user", // "user" or "gemini"
    val text: String = "",
    val timestamp: Long = System.currentTimeMillis()
) {
    fun toMap(): Map<String, Any> {
        return mapOf(
            "id" to id,
            "sender" to sender,
            "text" to text,
            "timestamp" to timestamp
        )
    }

    companion object {
        fun fromMap(map: Map<String, Any>): JournalMessage {
            return JournalMessage(
                id = map["id"] as? String ?: "",
                sender = map["sender"] as? String ?: "user",
                text = map["text"] as? String ?: "",
                timestamp = (map["timestamp"] as? Number)?.toLong() ?: System.currentTimeMillis()
            )
        }
    }
}

data class JournalEntry(
    val id: String = "",
    val userId: String = "",
    val title: String = "",
    val content: String = "",
    val mood: String = "Reflective",
    val tags: List<String> = emptyList(),
    val summary: String = "",
    val keyInsights: List<String> = emptyList(),
    val conversations: List<JournalMessage> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun toMap(): Map<String, Any> {
        return mapOf(
            "id" to id,
            "userId" to userId,
            "title" to title,
            "content" to content,
            "mood" to mood,
            "tags" to tags,
            "summary" to summary,
            "keyInsights" to keyInsights,
            "conversations" to conversations.map { it.toMap() },
            "createdAt" to createdAt,
            "updatedAt" to updatedAt
        )
    }

    companion object {
        @Suppress("UNCHECKED_CAST")
        fun fromMap(id: String, map: Map<String, Any>): JournalEntry {
            val convList = (map["conversations"] as? List<Map<String, Any>>)?.map {
                JournalMessage.fromMap(it)
            } ?: emptyList()

            return JournalEntry(
                id = id,
                userId = map["userId"] as? String ?: "",
                title = map["title"] as? String ?: "",
                content = map["content"] as? String ?: "",
                mood = map["mood"] as? String ?: "Reflective",
                tags = (map["tags"] as? List<String>) ?: emptyList(),
                summary = map["summary"] as? String ?: "",
                keyInsights = (map["keyInsights"] as? List<String>) ?: emptyList(),
                conversations = convList,
                createdAt = (map["createdAt"] as? Number)?.toLong() ?: System.currentTimeMillis(),
                updatedAt = (map["updatedAt"] as? Number)?.toLong() ?: System.currentTimeMillis()
            )
        }
    }
}

data class UserProfile(
    val uid: String,
    val email: String,
    val displayName: String,
    val photoUrl: String? = null,
    val isAnonymous: Boolean = false
)
