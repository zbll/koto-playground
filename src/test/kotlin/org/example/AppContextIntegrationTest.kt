package org.example

import org.example.container.AppContext
import org.example.controller.MessageController
import org.example.database.DatabaseManager
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertSame

/** 验证 AppContext 能自动装配出真实业务三层（连本地库） */
class AppContextIntegrationTest {

    @Test
    fun `自动装配出 MessageController 且依赖注入正确`() {
        val db = DatabaseManager()
        try {
            val context = AppContext()
                .provide(db)
                .provideValue(Int::class.java, 500)
                .scan("org.example")
            val controller = context.get(MessageController::class.java)
            assertNotNull(controller)
            assertSame(controller, context.get(MessageController::class.java))
        } finally {
            db.close()
        }
    }
}
