package io.github.mangi.eta.agent.approval

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PolicyEngineTest {

    @Test
    fun fullAccessAllowsWrites() {
        val verdict = PolicyEngine.evaluate("write_file", "{}", AgentPermissionMode.FULL_ACCESS)
        assertEquals(PolicyVerdict.Allow, verdict)
    }

    @Test
    fun smartApprovalAllowsReadsAndAsksForWrites() {
        assertEquals(
            PolicyVerdict.Allow,
            PolicyEngine.evaluate("observe_screen", "{}", AgentPermissionMode.SMART_APPROVAL),
        )
        assertEquals(
            PolicyVerdict.Allow,
            PolicyEngine.evaluate("read_file", "{}", AgentPermissionMode.SMART_APPROVAL),
        )
        assertTrue(
            PolicyEngine.evaluate("write_file", "{}", AgentPermissionMode.SMART_APPROVAL)
                is PolicyVerdict.AskUser,
        )
    }

    @Test
    fun manualApprovalAsksEvenForPersonalReads() {
        assertTrue(
            PolicyEngine.evaluate("read_file", "{}", AgentPermissionMode.MANUAL_APPROVAL)
                is PolicyVerdict.AskUser,
        )
        assertEquals(
            PolicyVerdict.Allow,
            PolicyEngine.evaluate("observe_screen", "{}", AgentPermissionMode.MANUAL_APPROVAL),
        )
    }

    @Test
    fun hardRedLineDeniesInEveryMode() {
        val command = """{"command":"rm -rf /"}"""
        AgentPermissionMode.entries.forEach { mode ->
            val verdict = PolicyEngine.evaluate("terminal", command, mode)
            assertTrue("mode=$mode", verdict is PolicyVerdict.Deny)
        }
    }

    @Test
    fun credentialToolsAreTreatedAsCredentialRisk() {
        val assessment = ApprovalRules.assess("wifi_credentials", "{}")
        assertEquals(ApprovalRisk.CREDENTIAL, assessment.risk)
    }

    @Test
    fun unknownToolFallsBackToWriteRisk() {
        val assessment = ApprovalRules.assess("some_future_tool", "{}")
        assertEquals(ApprovalRisk.SENSITIVE_WRITE, assessment.risk)
    }

    @Test
    fun argumentsSummaryIsTruncated() {
        val long = "{\"command\":\"" + "a".repeat(400) + "\"}"
        val summary = PolicyEngine.summarizeArguments(long)
        assertTrue(summary.length <= 201)
        assertTrue(summary.endsWith("…"))
    }
}
