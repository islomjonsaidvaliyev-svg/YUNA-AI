package com.yuna.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YunaActionPolicyTest {
    @Test fun harmlessActionsDoNotRequireApproval() {
        val action = YunaAction(type = YunaActionType.OPEN_APP, title = "Open Maps", description = "Open Maps")
        assertEquals(YunaActionRisk.SAFE, YunaActionPolicy.riskOf(action))
        assertTrue(YunaActionPolicy.mayRunWithoutPrompt(action))
        assertFalse(YunaActionPolicy.requiresApproval(action))
    }

    @Test fun messageAndPublishingActionsRequireApproval() {
        listOf(YunaActionType.SEND_MESSAGE, YunaActionType.SEND_EMAIL, YunaActionType.PUBLISH_CONTENT).forEach { type ->
            val action = YunaAction(type = type, title = "Protected action", description = "Test")
            assertEquals(YunaActionRisk.SENSITIVE, YunaActionPolicy.riskOf(action))
            assertTrue(YunaActionPolicy.requiresApproval(action))
        }
    }

    @Test fun financialActionsMustHandOffToOfficialApp() {
        listOf(YunaActionType.TRANSFER_MONEY, YunaActionType.MAKE_PAYMENT).forEach { type ->
            val action = YunaAction(type = type, title = "Financial action", description = "Test")
            assertEquals(YunaActionRisk.FINANCIAL_HANDOFF, YunaActionPolicy.riskOf(action))
            assertEquals(YunaGateResult.FinancialHandoffRequired, YunaPermissionGate.evaluate(action))
        }
    }

    @Test fun unknownActionsAreBlockedByDefault() {
        val action = YunaAction(type = YunaActionType.UNKNOWN, title = "Unknown", description = "Test")
        assertEquals(YunaActionRisk.BLOCKED, YunaActionPolicy.riskOf(action))
        assertEquals(YunaGateResult.Blocked, YunaPermissionGate.evaluate(action))
    }

    @Test fun safeActionsPassWithoutPrompt() {
        val action = YunaAction(type = YunaActionType.WEB_SEARCH, title = "Search", description = "Search web")
        assertEquals(YunaGateResult.Allowed, YunaPermissionGate.evaluate(action))
    }
}
