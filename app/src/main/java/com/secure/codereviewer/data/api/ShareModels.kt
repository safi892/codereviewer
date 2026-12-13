package com.secure.codereviewer.data.api

import com.google.gson.annotations.SerializedName

data class CreateShareRequest(
    @SerializedName("recipient_id")
    val recipientId: Int,
    @SerializedName("title")
    val title: String,
    @SerializedName("language")
    val language: String = "cpp",
    @SerializedName("code")
    val code: String,
    @SerializedName("note")
    val note: String? = null,
    @SerializedName("explanation")
    val explanation: String? = null,
    @SerializedName("commented_code")
    val commentedCode: String? = null
)

/** Someone you can send code to. The backend only exposes names, never emails. */
data class ShareRecipient(
    @SerializedName("id")
    val id: Int,
    @SerializedName("name")
    val name: String
)

data class ShareRecipientsResponse(
    @SerializedName("recipients")
    val recipients: List<ShareRecipient> = emptyList()
)

/** A share between two users. Emails are never sent; ids/names only. */
data class ShareItem(
    @SerializedName("id")
    val id: Int,
    @SerializedName("sender_id")
    val senderId: Int = 0,
    @SerializedName("sender_name")
    val senderName: String,
    @SerializedName("recipient_id")
    val recipientId: Int = 0,
    @SerializedName("recipient_name")
    val recipientName: String = "",
    @SerializedName("title")
    val title: String,
    @SerializedName("language")
    val language: String,
    @SerializedName("code")
    val code: String,
    @SerializedName("note")
    val note: String? = null,
    @SerializedName("explanation")
    val explanation: String? = null,
    @SerializedName("commented_code")
    val commentedCode: String? = null,
    @SerializedName("created_at")
    val createdAt: String,
    @SerializedName("read_at")
    val readAt: String? = null
)

data class ShareListResponse(
    @SerializedName("items")
    val items: List<ShareItem> = emptyList(),
    @SerializedName("total")
    val total: Int = 0,
    @SerializedName("limit")
    val limit: Int = 20,
    @SerializedName("offset")
    val offset: Int = 0
)

/** One counterparty and how many shares exist with them. Computed by the API. */
data class SharePersonCount(
    @SerializedName("user_id")
    val userId: Int = 0,
    @SerializedName("name")
    val name: String = "",
    @SerializedName("share_count")
    val shareCount: Int = 0,
    @SerializedName("unread_count")
    val unreadCount: Int = 0,
    @SerializedName("read_count")
    val readCount: Int = 0
)

/** Distinct-counterparty counts for both directions. Computed by the API. */
data class ShareStats(
    @SerializedName("received_from_users")
    val receivedFromUsers: Int = 0,
    @SerializedName("received_total")
    val receivedTotal: Int = 0,
    @SerializedName("unread_received")
    val unreadReceived: Int = 0,
    @SerializedName("sent_to_users")
    val sentToUsers: Int = 0,
    @SerializedName("sent_total")
    val sentTotal: Int = 0,
    @SerializedName("received_from")
    val receivedFrom: List<SharePersonCount> = emptyList(),
    @SerializedName("sent_to")
    val sentTo: List<SharePersonCount> = emptyList()
)

data class ShareActionResponse(
    @SerializedName("message")
    val message: String = ""
)
