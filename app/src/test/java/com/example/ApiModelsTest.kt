package com.example

import com.example.types.ApiCommentDto
import com.example.types.ApiPostDto
import com.example.types.ItemPriority
import com.example.types.toDomain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ApiModelsTest {

    @Test
    fun `ApiPostDto toDomain handles missing body and capitalizes title`() {
        val dto = ApiPostDto(userId = null, id = 12, title = "cloud architecture", body = null)
        val domain = dto.toDomain()
        assertNotNull(domain)
        assertEquals(12, domain!!.id)
        assertEquals(1, domain.authorId)
        assertEquals("Cloud architecture", domain.title)
        assertEquals("No summary provided by upstream API.", domain.body)
    }

    @Test
    fun `ApiPostDto toDomain returns null when title or id is invalid`() {
        assertNull(ApiPostDto(id = null, title = "No ID").toDomain())
        assertNull(ApiPostDto(id = 5, title = "   ").toDomain())
    }

    @Test
    fun `ApiCommentDto toDomain supplies safe defaults for null fields`() {
        val comment = ApiCommentDto(postId = 4, id = 9, name = null, email = "", body = "Great post").toDomain()
        assertNotNull(comment)
        assertEquals("Anonymous Reader", comment!!.authorName)
        assertEquals("reader@pulsecloud.dev", comment.email)
    }

    @Test
    fun `ItemPriority fromRaw falls back safely to MEDIUM on unknown values`() {
        assertEquals(ItemPriority.HIGH, ItemPriority.fromRaw("high"))
        assertEquals(ItemPriority.LOW, ItemPriority.fromRaw("LOW"))
        assertEquals(ItemPriority.MEDIUM, ItemPriority.fromRaw("UNKNOWN_TIER"))
        assertEquals(ItemPriority.MEDIUM, ItemPriority.fromRaw(null))
    }
}
