package com.example.ai

import com.example.model.AgentAction
import com.example.model.AgentActionType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionSafetyPolicyTest {
    @Test fun messagingAndSubmissionRequireApproval() {
        assertTrue(ActionSafetyPolicy.requiresApproval(AgentAction(AgentActionType.SEND_SMS)))
        assertTrue(ActionSafetyPolicy.requiresApproval(AgentAction(AgentActionType.SUBMIT_TEXT)))
        assertTrue(ActionSafetyPolicy.requiresApproval(AgentAction(AgentActionType.REPLY_NOTIFICATION)))
    }

    @Test fun paymentAndIrreversibleClicksRequireApproval() {
        assertTrue(ActionSafetyPolicy.requiresApproval(AgentAction(AgentActionType.CLICK_TEXT, "Pay now")))
        assertTrue(ActionSafetyPolicy.requiresApproval(AgentAction(AgentActionType.CLICK_TEXT, "Submit application")))
        assertTrue(ActionSafetyPolicy.requiresApproval(AgentAction(AgentActionType.CLICK_TEXT, "Continue"), true))
    }

    @Test fun harmlessNavigationDoesNotRequireApproval() {
        assertFalse(ActionSafetyPolicy.requiresApproval(AgentAction(AgentActionType.OPEN_APP, "YouTube")))
        assertFalse(ActionSafetyPolicy.requiresApproval(AgentAction(AgentActionType.SCROLL_DOWN)))
        assertFalse(ActionSafetyPolicy.requiresApproval(AgentAction(AgentActionType.SEARCH_WEB, "weather")))
    }

    @Test fun punctuationAndEmbeddedCriticalWordsRequireApproval() {
        listOf("Tap Send", "send!", "Confirm?", "Delete.", "please PAY",
            "Approve & continue", "Checkout now", "Uninstall…").forEach {
            assertTrue(it, ActionSafetyPolicy.containsIrreversibleIntent(it))
        }
    }

    @Test fun ordinaryLabelsAreNotMistakenForCriticalActions() {
        listOf("Address book", "Playback", "Payment history", "Open settings").forEach {
            assertFalse(it, ActionSafetyPolicy.containsIrreversibleIntent(it))
        }
    }
}
