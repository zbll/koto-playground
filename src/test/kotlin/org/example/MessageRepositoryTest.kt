package org.example

import org.example.repository.MessageRepository
import kotlin.test.Test
import kotlin.test.assertEquals

class MessageRepositoryTest {

    @Test
    fun `add 按顺序递增 id 并保持加入顺序`() {
        val repo = MessageRepository()
        val m1 = repo.add("a")
        val m2 = repo.add("b")

        assertEquals(1, m1.id)
        assertEquals(2, m2.id)
        assertEquals(listOf("a", "b"), repo.all().map { it.text })
        assertEquals(2, repo.count())
    }

    @Test
    fun `并发 add 不丢失数据且 id 唯一`() {
        val repo = MessageRepository()
        val threads = (1..8).map { n ->
            Thread {
                repeat(100) { repo.add("m$n-$it") }
            }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }

        val all = repo.all()
        assertEquals(800, all.size)
        // 并发下 id 分配顺序与加入顺序不一定一致，但 id 必须恰好覆盖 1..800 且无重复
        assertEquals((1L..800L).toSet(), all.map { it.id }.toSet())
    }
}
