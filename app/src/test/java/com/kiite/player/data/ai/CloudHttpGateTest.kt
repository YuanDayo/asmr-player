package com.kiite.player.data.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 明文 HTTP 闸门判定矩阵（计划书 §9.5 / §12.2）。 */
class CloudHttpGateTest {

    private val secure = CloudHttpGate(CleartextMode.SECURE)
    private val lan = CloudHttpGate(CleartextMode.LAN)

    @Test
    fun `https always allowed in both modes`() {
        for (gate in listOf(secure, lan)) {
            assertTrue(gate.isAllowed("https://api.deepseek.com/v1/chat/completions"))
            assertTrue(gate.isAllowed("HTTPS://api.openai.com/v1"))
            assertTrue(gate.isAllowed("https://8.8.8.8/v1"))
            assertTrue(gate.isAllowed("https://192.168.1.1:8443/v1"))
        }
    }

    @Test
    fun `secure mode only allows loopback over cleartext http`() {
        assertTrue(secure.isAllowed("http://localhost:11434/v1"))
        assertTrue(secure.isAllowed("http://localhost"))
        assertTrue(secure.isAllowed("http://127.0.0.1:11434/v1/chat/completions"))
        assertTrue(secure.isAllowed("http://[::1]:11434/v1"))
        assertTrue(secure.isAllowed("http://LOCALHOST:8080/"))

        assertFalse(secure.isAllowed("http://127.0.0.2:11434"))
        assertFalse(secure.isAllowed("http://192.168.1.10:11434/v1"))
        assertFalse(secure.isAllowed("http://10.0.0.1"))
        assertFalse(secure.isAllowed("http://[fd00::1]:11434"))
        assertFalse(secure.isAllowed("http://example.com/v1"))
        assertFalse(secure.isAllowed("http://8.8.8.8/v1"))
    }

    @Test
    fun `lan mode allows private literal ips over cleartext http`() {
        assertTrue(lan.isAllowed("http://192.168.1.10:11434/v1"))
        assertTrue(lan.isAllowed("http://10.0.0.5:11434"))
        assertTrue(lan.isAllowed("http://172.16.0.1:8080"))
        assertTrue(lan.isAllowed("http://172.31.255.254"))
        assertTrue(lan.isAllowed("http://127.0.0.2:11434"))
        assertTrue(lan.isAllowed("http://localhost:11434"))
        assertTrue(lan.isAllowed("http://[::1]:11434"))
        assertTrue(lan.isAllowed("http://[fd00::1]:11434"))
        assertTrue(lan.isAllowed("http://[fc12:3456::1]:11434"))
        // IPv4-mapped IPv6 按内嵌 IPv4 判定
        assertTrue(lan.isAllowed("http://[::ffff:192.168.1.10]:11434"))

        assertFalse(lan.isAllowed("http://172.32.0.1"))
        assertFalse(lan.isAllowed("http://172.15.0.1"))
        assertFalse(lan.isAllowed("http://192.169.1.1"))
        assertFalse(lan.isAllowed("http://[fe80::1]:11434"))
        assertFalse(lan.isAllowed("http://[2001:db8::1]:11434"))
        assertFalse(lan.isAllowed("http://8.8.8.8/v1"))
        assertFalse(lan.isAllowed("http://my-nas.example.com:11434"))
    }

    @Test
    fun `obfuscated and legacy ip encodings are rejected`() {
        for (gate in listOf(secure, lan)) {
            assertFalse(gate.isAllowed("http://127.1:11434"))
            assertFalse(gate.isAllowed("http://2130706433:11434"))
            assertFalse(gate.isAllowed("http://0x7f000001:11434"))
            assertFalse(gate.isAllowed("http://0177.0.0.1:11434"))
            assertFalse(gate.isAllowed("http://192.168.1.1.evil.com"))
            assertFalse(gate.isAllowed("http://192.168.1.1@evil.com"))
            assertFalse(gate.isAllowed("http://user:pass@192.168.1.1:11434"))
            assertFalse(gate.isAllowed("http://192.168.1.1:0"))
            assertFalse(gate.isAllowed("http://192.168.1.1:70000"))
            assertFalse(gate.isAllowed("http://192.168.1.1:999999999999"))
        }
    }

    @Test
    fun `invalid urls and unsupported schemes are denied`() {
        for (gate in listOf(secure, lan)) {
            assertFalse(gate.isAllowed(""))
            assertFalse(gate.isAllowed("   "))
            assertFalse(gate.isAllowed("ftp://example.com/file"))
            assertFalse(gate.isAllowed("file:///etc/hosts"))
            assertFalse(gate.isAllowed("javascript:alert(1)"))
            assertFalse(gate.isAllowed("http://"))
            assertFalse(gate.isAllowed("http://exa mple.com"))
            assertFalse(gate.isAllowed("not a url"))
            assertFalse(gate.isAllowed("http://-bad-.example.com"))
            assertFalse(gate.isAllowed("http://192.168.1.1:11434\n"))
        }
    }

    @Test
    fun `custom origins are matched exactly by host and port`() {
        val gate = CloudHttpGate(
            CleartextMode.SECURE,
            listOf("http://ollama.local:11434", "http://192.168.50.2:8080", "http://nas.example.com"),
        )
        assertTrue(gate.isAllowed("http://ollama.local:11434/v1/chat/completions"))
        assertTrue(gate.isAllowed("http://OLLAMA.LOCAL:11434/v1"))
        assertTrue(gate.isAllowed("http://192.168.50.2:8080/v1"))
        assertTrue(gate.isAllowed("http://nas.example.com/v1"))

        assertFalse(gate.isAllowed("http://ollama.local:11435/v1"))
        assertFalse(gate.isAllowed("http://ollama.local/v1"))
        assertFalse(gate.isAllowed("http://evil.ollama.local:11434/v1"))
        assertFalse(gate.isAllowed("http://192.168.50.2:8081/v1"))
        assertFalse(gate.isAllowed("http://nas.example.com:8080/v1"))
        // 未在名单里的私网地址在安全模式下仍被拦截
        assertFalse(gate.isAllowed("http://192.168.50.3:8080/v1"))
    }

    @Test
    fun `custom origins also work in lan mode for public hosts`() {
        val gate = CloudHttpGate(CleartextMode.LAN, listOf("http://nas.example.com:8080"))
        assertTrue(gate.isAllowed("http://nas.example.com:8080/v1"))
        assertTrue(gate.isAllowed("http://192.168.1.9:11434"))
        assertFalse(gate.isAllowed("http://nas.example.com:9090/v1"))
    }

    @Test
    fun `normalizeOrigin canonicalizes and rejects unsafe entries`() {
        assertEquals("http://ollama.local:11434", CloudHttpGate.normalizeOrigin("HTTP://Ollama.Local:11434/"))
        assertEquals("http://192.168.1.5:80", CloudHttpGate.normalizeOrigin("http://192.168.1.5"))
        assertEquals("http://[fd00::1]:11434", CloudHttpGate.normalizeOrigin("http://[FD00::1]:11434"))
        assertEquals("http://nas.example.com:8080", CloudHttpGate.normalizeOrigin(" http://nas.example.com:8080/ "))

        assertNull(CloudHttpGate.normalizeOrigin("http://*:11434"))
        assertNull(CloudHttpGate.normalizeOrigin("http://*.local:11434"))
        assertNull(CloudHttpGate.normalizeOrigin("https://ollama.local:11434"))
        assertNull(CloudHttpGate.normalizeOrigin("http://ollama.local:11434/v1"))
        assertNull(CloudHttpGate.normalizeOrigin("http://ollama.local:11434?x=1"))
        assertNull(CloudHttpGate.normalizeOrigin("http://user@ollama.local:11434"))
        assertNull(CloudHttpGate.normalizeOrigin("http://127.1:11434"))
        assertNull(CloudHttpGate.normalizeOrigin("http://2130706433:11434"))
        assertNull(CloudHttpGate.normalizeOrigin("ollama.local:11434"))
        assertNull(CloudHttpGate.normalizeOrigin(""))
    }

    @Test
    fun `invalid custom entries are ignored instead of weakening the gate`() {
        val gate = CloudHttpGate(CleartextMode.SECURE, listOf("*", "http://*", "not-an-origin", "http://127.1:1"))
        assertFalse(gate.isAllowed("http://example.com"))
        assertFalse(gate.isAllowed("http://127.1:1"))
        assertTrue(gate.isAllowed("http://localhost:11434"))
    }

    @Test
    fun `denial carries a readable reason`() {
        val decision = secure.check("http://192.168.1.10:11434/v1")
        assertTrue(decision is HttpGateDecision.Denied)
        val reason = (decision as HttpGateDecision.Denied).reason
        assertTrue(reason.contains("http://192.168.1.10:11434"))
        assertTrue(CloudHttpGate(CleartextMode.LAN).check("http://192.168.1.10:11434/v1") is HttpGateDecision.Allowed)
    }
}
