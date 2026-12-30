package com.github.hmiyado.kottage.repository.entries

import com.github.hmiyado.kottage.model.Comment
import com.github.hmiyado.kottage.repository.users.UserRepositoryDatabase
import com.github.hmiyado.kottage.repository.users.Users
import org.jetbrains.exposed.v1.core.ResultRow
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.and
import org.jetbrains.exposed.v1.core.dao.id.EntityID
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.isNotNull
import org.jetbrains.exposed.v1.core.less
import org.jetbrains.exposed.v1.jdbc.Query
import org.jetbrains.exposed.v1.jdbc.andWhere
import org.jetbrains.exposed.v1.jdbc.deleteWhere
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import java.time.ZoneOffset
import java.time.ZonedDateTime

class EntryCommentRepositoryDatabase : EntryCommentRepository {
    override fun getTotalComments(
        entrySerialNumber: Long?,
        includeHidden: Boolean,
    ): Long =
        transaction {
            selectComments(entrySerialNumber, includeHidden).count()
        }

    override fun getComment(
        entrySerialNumber: Long,
        commentId: Long,
    ): Comment? =
        transaction {
            Comments
                .selectAll()
                .where { (Comments.entry eq entrySerialNumber) and (Comments.id eq commentId) }
                .firstOrNull()
                ?.toComment()
        }

    override fun getComments(
        entrySerialNumber: Long?,
        limit: Long,
        offset: Long,
        includeHidden: Boolean,
    ): List<Comment> =
        transaction {
            selectComments(entrySerialNumber, includeHidden)
                .limit(limit.toInt())
                .offset(offset)
                .orderBy(Comments.createdAt, SortOrder.DESC)
                .map { it.toComment() }
        }

    override fun createComment(
        entrySerialNumber: Long,
        name: String,
        body: String,
        userId: Long?,
        ipAddress: String?,
    ): Comment =
        transaction {
            val inserted =
                Comments.insert {
                    it[Comments.name] = name
                    it[entry] = entrySerialNumber
                    it[createdAt] = ZonedDateTime.now().withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime()
                    it[Comments.body] = body
                    it[author] = userId?.let { EntityID(userId, Users) }
                    it[Comments.ipAddress] = ipAddress
                }
            inserted.resultedValues?.first()?.toComment() ?: throw IllegalStateException("no comment is created")
        }

    override fun updateCommentHidden(
        entrySerialNumber: Long,
        commentId: Long,
        hidden: Boolean,
    ): Comment? =
        transaction {
            Comments.update({ (Comments.entry eq entrySerialNumber) and (Comments.id eq commentId) }) {
                it[Comments.hidden] = hidden
            }
            getComment(entrySerialNumber, commentId)
        }

    override fun deleteComment(
        entrySerialNumber: Long,
        commentId: Long,
    ) {
        transaction {
            Comments.deleteWhere {
                (entry eq entrySerialNumber) and (id eq commentId)
            }
        }
    }

    override fun clearIpAddressesCreatedBefore(threshold: ZonedDateTime): Int =
        transaction {
            val utcThreshold = threshold.withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime()
            Comments.update({ (Comments.createdAt less utcThreshold) and Comments.ipAddress.isNotNull() }) {
                it[ipAddress] = null
            }
        }

    private fun selectComments(
        entrySerialNumber: Long?,
        includeHidden: Boolean,
    ): Query {
        val query = Comments.selectAll()
        if (entrySerialNumber != null) {
            query.andWhere { Comments.entry eq entrySerialNumber }
        }
        if (!includeHidden) {
            query.andWhere { Comments.hidden eq false }
        }
        return query
    }

    private fun ResultRow.toComment() =
        Comment(
            id = get(Comments.id).value,
            entrySerialNumber = get(Comments.entry).value,
            name = get(Comments.name),
            body = get(Comments.body),
            createdAt = get(Comments.createdAt).atZone(ZoneOffset.UTC),
            author =
                get(Comments.author)?.let { userId ->
                    Users
                        .selectAll()
                        .where { Users.id eq userId }
                        .first()
                        .let {
                            with(UserRepositoryDatabase) {
                                it.toUser()
                            }
                        }
                },
            hidden = get(Comments.hidden),
        )
}
