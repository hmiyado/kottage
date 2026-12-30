package com.github.hmiyado.kottage.service.entries

import com.github.hmiyado.kottage.model.Comment
import com.github.hmiyado.kottage.model.Entry
import com.github.hmiyado.kottage.model.Page
import com.github.hmiyado.kottage.model.User
import com.github.hmiyado.kottage.model.validator.InvalidParametersException
import com.github.hmiyado.kottage.repository.entries.EntryCommentRepository
import com.github.hmiyado.kottage.repository.entries.EntryRepository
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.Spec
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.core.test.TestCase
import io.kotest.engine.test.TestResult
import io.kotest.matchers.shouldBe
import io.mockk.MockKAnnotations
import io.mockk.Runs
import io.mockk.clearAllMocks
import io.mockk.every
import io.mockk.impl.annotations.MockK
import io.mockk.just
import io.mockk.verify
import java.time.ZonedDateTime

class EntriesCommentsServiceImplTest : DescribeSpec() {
    @MockK
    lateinit var entryRepository: EntryRepository

    @MockK
    lateinit var entryCommentRepository: EntryCommentRepository
    private lateinit var service: EntriesCommentsService

    override suspend fun beforeSpec(spec: Spec) {
        super.beforeSpec(spec)
        MockKAnnotations.init(this, relaxUnitFun = true)
        service = EntriesCommentsServiceImpl(entryRepository, entryCommentRepository)
    }

    override suspend fun afterEach(
        testCase: TestCase,
        result: TestResult,
    ) {
        super.afterEach(testCase, result)
        clearAllMocks()
    }

    init {
        describe("getComments") {
            it("should return comments for all entry") {
                val totalCount = 100L
                val comments = (1..20).map { Comment(id = 1, entrySerialNumber = it.toLong()) }
                every { entryCommentRepository.getTotalComments(null, false) } returns totalCount
                every { entryCommentRepository.getComments(null, any(), any(), false) } returns comments
                val actual = service.getComments(null, null, null)
                actual shouldBe Page(totalCount, comments)
            }
            it("should return comments with the specified entry") {
                val totalCount = 100L
                val comments = (1..20).map { Comment(id = it.toLong()) }
                every { entryRepository.getEntry(1) } returns Entry()
                every { entryCommentRepository.getTotalComments(1, false) } returns totalCount
                every { entryCommentRepository.getComments(1, any(), any(), false) } returns comments
                val actual = service.getComments(1, null, null)
                actual shouldBe Page(totalCount, comments)
            }
            it("should return comments with limit and offset") {
                val totalCount = 100L
                val limit = 10L
                val offset = 5L
                val comments = (1..limit).map { Comment(id = it + offset) }
                every { entryRepository.getEntry(1) } returns Entry()
                every { entryCommentRepository.getTotalComments(1, false) } returns totalCount
                every { entryCommentRepository.getComments(1, limit, offset, false) } returns comments
                val actual = service.getComments(1, limit, offset)
                actual shouldBe Page(totalCount, comments)
            }
            it("should return comments including hidden ones when includeHidden is true") {
                val comments = listOf(Comment(id = 1), Comment(id = 2, hidden = true))
                every { entryRepository.getEntry(1) } returns Entry()
                every { entryCommentRepository.getTotalComments(1, true) } returns 2
                every { entryCommentRepository.getComments(1, any(), any(), true) } returns comments
                val actual = service.getComments(1, null, null, includeHidden = true)
                actual shouldBe Page(2, comments)
            }
            it("should return comments with max limit") {
                val totalCount = 100L
                val limit = 10000L
                val offset = 5L
                val comments = (1..20).map { Comment(id = it + offset) }
                every { entryRepository.getEntry(1) } returns Entry()
                every { entryCommentRepository.getTotalComments(1, false) } returns totalCount
                every {
                    entryCommentRepository.getComments(
                        1,
                        EntriesCommentsService.MAX_LIMIT,
                        offset,
                        false,
                    )
                } returns comments
                val actual = service.getComments(1, limit, offset)
                actual shouldBe Page(totalCount, comments)
            }
            it("should throw not found entry exception") {
                every { entryRepository.getEntry(any()) } returns null
                shouldThrow<EntriesService.NoSuchEntryException> { service.getComments(100, null, null) }
            }
        }

        describe("addComment") {
            it("should add comment with user") {
                val name = "name"
                val body = "body"
                val user = User()
                val expected = Comment(body = body, author = user)
                every { entryRepository.getEntry(1) } returns Entry()
                every { entryCommentRepository.createComment(1, name, body, user.id, "203.0.113.5") } returns expected
                val actual = service.addComment(1, name, body, user, "203.0.113.5")
                actual shouldBe expected
            }
            it("should add comment without user") {
                val name = "name"
                val body = "body"
                val expected = Comment(body = body, author = null)
                every { entryRepository.getEntry(1) } returns Entry()
                every { entryCommentRepository.createComment(1, name, body, null, null) } returns expected
                val actual = service.addComment(1, name, body, null, null)
                actual shouldBe expected
            }
            it("should throw not found entry exception") {
                every { entryRepository.getEntry(any()) } returns null
                shouldThrow<EntriesService.NoSuchEntryException> { service.addComment(100, "name", "body", User(), null) }
            }
            it("should throw illegal parameters exception when name is invalid") {
                every { entryRepository.getEntry(1) } returns Entry()
                every {
                    entryCommentRepository.createComment(
                        1,
                        "",
                        "",
                        null,
                        null,
                    )
                } throws InvalidParametersException(listOf("name", "body"))
                val exception =
                    shouldThrow<InvalidParametersException> {
                        service.addComment(1, "", "", null, null)
                    }
                exception.parameters shouldBe listOf("name", "body")
            }
        }

        describe("clearExpiredIpAddresses") {
            it("should clear IP addresses of comments created more than 90 days ago") {
                val now = ZonedDateTime.parse("2026-12-30T00:00:00Z")
                every {
                    entryCommentRepository.clearIpAddressesCreatedBefore(ZonedDateTime.parse("2026-10-01T00:00:00Z"))
                } returns 3
                service.clearExpiredIpAddresses(now) shouldBe 3
            }
        }

        describe("setCommentHidden") {
            it("should return the updated comment") {
                val expected = Comment(id = 10, hidden = true)
                every { entryRepository.getEntry(1) } returns Entry()
                every { entryCommentRepository.updateCommentHidden(1, 10, true) } returns expected
                service.setCommentHidden(1, 10, true) shouldBe expected
            }
            it("should throw when no such entry") {
                every { entryRepository.getEntry(1) } returns null
                shouldThrow<EntriesService.NoSuchEntryException> { service.setCommentHidden(1, 10, true) }
                verify(exactly = 0) { entryCommentRepository.updateCommentHidden(any(), any(), any()) }
            }
            it("should throw when no such comment") {
                every { entryRepository.getEntry(1) } returns Entry()
                every { entryCommentRepository.updateCommentHidden(1, 10, true) } returns null
                shouldThrow<EntriesCommentsService.NoSuchCommentException> { service.setCommentHidden(1, 10, true) }
            }
        }

        describe("removeComment") {
            it("should remove comment") {
                val user = User()
                every { entryRepository.getEntry(1) } returns Entry()
                every { entryCommentRepository.getComment(1, 10) } returns Comment(id = 10, author = user)
                every { entryCommentRepository.deleteComment(any(), any()) } just Runs
                service.removeComment(1, 10, user)
                verify { entryCommentRepository.deleteComment(1, 10) }
            }
            it("should not remove comment when no such entry") {
                every { entryRepository.getEntry(1) } returns null
                shouldThrow<EntriesService.NoSuchEntryException> { service.removeComment(1, 10, User()) }
                verify(exactly = 0) { entryCommentRepository.deleteComment(any(), any()) }
            }
            it("should not remove comment when no such comment") {
                every { entryRepository.getEntry(1) } returns Entry()
                every { entryCommentRepository.getComment(1, 10) } returns null
                shouldThrow<EntriesCommentsService.NoSuchCommentException> { service.removeComment(1, 10, User()) }
                verify(exactly = 0) { entryCommentRepository.deleteComment(any(), any()) }
            }
            it("should not remove comment when the author of the comment is not much the user") {
                every { entryRepository.getEntry(1) } returns Entry()
                every { entryCommentRepository.getComment(1, 10) } returns Comment(author = User(id = 99))
                shouldThrow<EntriesCommentsService.ForbiddenOperationException> { service.removeComment(1, 10, User()) }
                verify(exactly = 0) { entryCommentRepository.deleteComment(any(), any()) }
            }
        }
    }
}
