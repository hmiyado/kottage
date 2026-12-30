package com.github.hmiyado.kottage.repository.entries

import com.github.hmiyado.kottage.model.Comment
import com.github.hmiyado.kottage.model.User
import java.time.ZonedDateTime

class EntryCommentRepositoryMemory : EntryCommentRepository {
    private val comments = (1..10).map { Comment(id = it.toLong()) }

    override fun getTotalComments(
        entrySerialNumber: Long?,
        includeHidden: Boolean,
    ): Long = comments.size.toLong()

    override fun getComment(
        entrySerialNumber: Long,
        commentId: Long,
    ): Comment? = comments.firstOrNull()

    override fun getComments(
        entrySerialNumber: Long?,
        limit: Long,
        offset: Long,
        includeHidden: Boolean,
    ): List<Comment> = comments

    override fun createComment(
        entrySerialNumber: Long,
        name: String,
        body: String,
        userId: Long?,
        ipAddress: String?,
    ): Comment =
        Comment(
            body = body,
            author =
                userId?.let {
                    User(id = userId)
                },
        )

    override fun updateCommentHidden(
        entrySerialNumber: Long,
        commentId: Long,
        hidden: Boolean,
    ): Comment? = comments.firstOrNull()?.copy(hidden = hidden)

    override fun deleteComment(
        entrySerialNumber: Long,
        commentId: Long,
    ) {
    }

    override fun clearIpAddressesCreatedBefore(threshold: ZonedDateTime): Int = 0
}
