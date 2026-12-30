package com.github.hmiyado.kottage.repository.entries

import com.github.hmiyado.kottage.model.Comment
import java.time.ZonedDateTime

interface EntryCommentRepository {
    /**
     * if [entrySerialNumber] is null, return comment count with all entries.
     * if [entrySerialNumber] is not null, return comment count with the specified entry.
     * hidden comments are counted only if [includeHidden] is true.
     */
    fun getTotalComments(
        entrySerialNumber: Long?,
        includeHidden: Boolean,
    ): Long

    fun getComment(
        entrySerialNumber: Long,
        commentId: Long,
    ): Comment?

    /**
     * if [entrySerialNumber] is null, return comments with all entries.
     * if [entrySerialNumber] is not null, return comments with the specified entry.
     * hidden comments are returned only if [includeHidden] is true.
     */
    fun getComments(
        entrySerialNumber: Long?,
        limit: Long,
        offset: Long,
        includeHidden: Boolean,
    ): List<Comment>

    fun createComment(
        entrySerialNumber: Long,
        name: String,
        body: String,
        userId: Long?,
        ipAddress: String?,
    ): Comment

    /**
     * return the updated comment, or null if there is no such comment.
     */
    fun updateCommentHidden(
        entrySerialNumber: Long,
        commentId: Long,
        hidden: Boolean,
    ): Comment?

    fun deleteComment(
        entrySerialNumber: Long,
        commentId: Long,
    )

    /**
     * clear IP addresses of comments created before [threshold], and return the number of cleared comments.
     */
    fun clearIpAddressesCreatedBefore(threshold: ZonedDateTime): Int
}
