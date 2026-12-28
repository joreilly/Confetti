package dev.johnoreilly.confetti.agent

import de.infix.testBalloon.framework.core.testSuite
import org.junit.Assert.assertEquals

/**
 * The assistant names the AppFunctions it may call by ID; a renamed or removed function would
 * silently drop out of its tools. Check each ID against the inventory the AppFunctions compiler
 * generates (read reflectively: the inventory type is library-internal).
 */
val AgentFunctionsTest by testSuite {
    test("every agent function ID is a generated AppFunction") {
        val inventory = Class
            .forName("dev.johnoreilly.confetti.functions.\$BaseConfettiAppFunctionService_AppFunctionInventory")
            .getDeclaredConstructor()
            .newInstance()
        val functionIds = (inventory.javaClass.getMethod("getFunctionIdToMetadataMap").invoke(inventory) as Map<*, *>).keys

        assertEquals(emptyList<String>(), AGENT_FUNCTION_IDS.filterNot { it in functionIds })
    }
}
