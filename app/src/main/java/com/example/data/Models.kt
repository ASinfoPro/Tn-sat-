package com.example.data

import java.util.UUID

data class ForumSection(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val description: String,
    val url: String,
    val iconName: String, // map to vector icons
    val category: String
)

data class ForumPost(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val author: String,
    val dateStr: String,
    val link: String,
    val sectionId: String,
    val sectionName: String,
    val isPinned: Boolean = false,
    val summary: String = ""
)

data class NotificationItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val message: String,
    val sectionId: String,
    val postUrl: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isRead: Boolean = false
)

data class BookmarkItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val url: String,
    val timestamp: Long = System.currentTimeMillis()
)
