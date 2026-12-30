package com.github.hmiyado.kottage.service.entries

import com.github.hmiyado.kottage.model.Comment
import com.github.hmiyado.kottage.model.Page
import com.github.hmiyado.kottage.model.User
import com.github.hmiyado.kottage.repository.entries.EntryCommentRepository
import com.github.hmiyado.kottage.repository.entries.EntryRepository
import java.time.ZonedDateTime

interface EntriesCommentsService {
    /**
     * hidden comments are returned and counted only if [includeHidden] is true.
     */
    @Throws(EntriesService.NoSuchEntryException::class)
    fun getComments(
        entrySerialNumber: Long?,
        limit: Long?,
        offset: Long?,
        includeHidden: Boolean = false,
    ): Page<Comment>

    @Throws(EntriesService.NoSuchEntryException::class)
    fun addComment(
        entrySerialNumber: Long,
        name: String,
        body: String,
        author: User?,
        ipAddress: String?,
    ): Comment

    @Throws(
        EntriesService.NoSuchEntryException::class,
        NoSuchCommentException::class,
        ForbiddenOperationException::class,
    )
    fun removeComment(
        entrySerialNumber: Long,
        commentId: Long,
        user: User,
    )

    @Throws(EntriesService.NoSuchEntryException::class, NoSuchCommentException::class)
    fun setCommentHidden(
        entrySerialNumber: Long,
        commentId: Long,
        hidden: Boolean,
    ): Comment

    /**
     * clear IP addresses of comments older than [IP_ADDRESS_RETENTION_DAYS], and return the number of cleared comments.
     */
    fun clearExpiredIpAddresses(now: ZonedDateTime = ZonedDateTime.now()): Int

    companion object {
        const val DEFAULT_LIMIT = 20L
        const val MAX_LIMIT = 100L
        const val DEFAULT_OFFSET = 0L
        const val IP_ADDRESS_RETENTION_DAYS = 90L
    }

    data class NoSuchCommentException(
        val commentId: Long,
    ) : NoSuchElementException("No comment with id: $commentId")

    data class ForbiddenOperationException(
        val serialNumber: Long,
        val commentId: Long,
        val userId: Long,
    ) : IllegalStateException("user $userId cannot operate comment $commentId of entry $serialNumber")
}

class EntriesCommentsServiceImpl(
    private val entryRepository: EntryRepository,
    private val entryCommentRepository: EntryCommentRepository,
) : EntriesCommentsService {
    override fun getComments(
        entrySerialNumber: Long?,
        limit: Long?,
        offset: Long?,
        includeHidden: Boolean,
    ): Page<Comment> {
        val actualLimit = minOf(limit ?: EntriesCommentsService.DEFAULT_LIMIT, EntriesCommentsService.MAX_LIMIT)
        val actualOffset = offset ?: EntriesCommentsService.DEFAULT_OFFSET

        if (entrySerialNumber != null) {
            entryRepository.getEntry(entrySerialNumber) ?: throw EntriesService.NoSuchEntryException(entrySerialNumber)
        }

        val comments = entryCommentRepository.getComments(entrySerialNumber, actualLimit, actualOffset, includeHidden)
        return Page(
            totalCount = entryCommentRepository.getTotalComments(entrySerialNumber, includeHidden),
            items = comments,
        )
    }

    override fun addComment(
        entrySerialNumber: Long,
        name: String,
        body: String,
        author: User?,
        ipAddress: String?,
    ): Comment {
        entryRepository.getEntry(entrySerialNumber) ?: throw EntriesService.NoSuchEntryException(entrySerialNumber)
        return entryCommentRepository.createComment(entrySerialNumber, name, body, author?.id, ipAddress)
    }

    override fun setCommentHidden(
        entrySerialNumber: Long,
        commentId: Long,
        hidden: Boolean,
    ): Comment {
        entryRepository.getEntry(entrySerialNumber) ?: throw EntriesService.NoSuchEntryException(entrySerialNumber)
        return entryCommentRepository.updateCommentHidden(entrySerialNumber, commentId, hidden)
            ?: throw EntriesCommentsService.NoSuchCommentException(commentId)
    }

    override fun removeComment(
        entrySerialNumber: Long,
        commentId: Long,
        user: User,
    ) {
        entryRepository.getEntry(entrySerialNumber) ?: throw EntriesService.NoSuchEntryException(entrySerialNumber)
        val comment =
            entryCommentRepository.getComment(entrySerialNumber, commentId)
                ?: throw EntriesCommentsService.NoSuchCommentException(commentId)
        if (comment.author != user) {
            throw EntriesCommentsService.ForbiddenOperationException(entrySerialNumber, commentId, user.id)
        }
        entryCommentRepository.deleteComment(entrySerialNumber, comment.id)
    }

    override fun clearExpiredIpAddresses(now: ZonedDateTime): Int =
        entryCommentRepository.clearIpAddressesCreatedBefore(
            now.minusDays(EntriesCommentsService.IP_ADDRESS_RETENTION_DAYS),
        )
}
