package com.xgram.core.plugins

import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

/** That `PluginFetch` asks per hop is the transport's own property and is a device test. */
class EgressPolicyTest {
    private fun grants(vararg tokens: String) = PluginPermissions.parse(tokens.toList())

    private fun readErrorCode(wire: String?): String? {
        val decoded = PluginWire.decode(wire ?: return null)
        return (decoded as PluginWire.Value.PluginErr).code
    }

    @Test
    fun the_host_is_the_one_the_request_connects_to_never_the_one_it_reads_as() {
        assertEquals("example.com", EgressPolicy.parseHost("https://example.com/x"))
        assertEquals("example.com", EgressPolicy.parseHost("https://EXAMPLE.com.:8443/x?q=1"))
        assertEquals("::1", EgressPolicy.parseHost("http://[::1]:8080/x"))
        assertNull(EgressPolicy.parseHost("https://allowed.com@127.0.0.1/x"), "userinfo hides the real host")
        assertNull(EgressPolicy.parseHost("file:///etc/hosts"))
        assertNull(EgressPolicy.parseHost("content://media/external/1"))
        assertNull(EgressPolicy.parseHost("ftp://example.com/x"))
        assertNull(EgressPolicy.parseHost("not a url"))
    }

    @Test
    fun a_host_the_grant_does_not_cover_is_refused() {
        assertEquals("not-granted", readErrorCode(EgressPolicy.screenHop(grants("fetch(example.com)"), "https://evil.com/x")))
    }

    @Test
    fun a_granted_host_passes() {
        assertNull(EgressPolicy.screenHop(grants("fetch(example.com)"), "https://api.example.com/x"))
    }

    @Test
    fun an_address_literal_canonicalizes_the_way_the_native_gate_prints_it() {
        // mirrors std Ipv6Addr's Display, which the native target always arrives in
        assertEquals("::1", EgressPolicy.canonicalIpv6("::1"))
        assertEquals("::1", EgressPolicy.canonicalIpv6("0:0::1"))
        assertEquals("::", EgressPolicy.canonicalIpv6("::"))
        assertEquals("2001:db8::1", EgressPolicy.canonicalIpv6("2001:DB8::1"))
        assertEquals("2001:db8::1", EgressPolicy.canonicalIpv6("2001:0db8:0:0:0:0:0:1"))
        assertEquals("1::", EgressPolicy.canonicalIpv6("1::"))
        // v4-mapped renders dotted, v4-compatible does not (std only special-cases the mapped form)
        assertEquals("::ffff:1.2.3.4", EgressPolicy.canonicalIpv6("::ffff:1.2.3.4"))
        assertEquals("::ffff:1.2.3.4", EgressPolicy.canonicalIpv6("0:0:0:0:0:ffff:0102:0304").let { it })
        assertEquals("::102:304", EgressPolicy.canonicalIpv6("::1.2.3.4"))
        assertEquals("1::203:405", EgressPolicy.canonicalIpv6("1::2.3.4.5"))
        for (bad in listOf("", ":", "a:b:c", ":::", "1::2::3", "1:2:3:4:5:6:7:8:9", "fe80::1%eth0", "::ffff:01.2.3.4", "babe.cafe:8080", "1:2.3.4.5.6", "12345::1")) {
            assertNull(EgressPolicy.canonicalIpv6(bad), bad)
        }
    }

    @Test
    fun a_scoped_grant_targets_an_ipv6_literal_by_its_canonical_form() {
        val permissions = grants("fetch(2001:db8::1)")
        assertNull(EgressPolicy.screenHop(permissions, "http://[2001:DB8:0:0:0:0:0:1]/x"))
        assertEquals("not-granted", readErrorCode(EgressPolicy.screenHop(permissions, "http://[::1]/x")))
        // a domain-shaped scope cannot ride the suffix rule onto an address literal
        assertEquals("not-granted", readErrorCode(EgressPolicy.screenHop(grants("fetch(2.3.4)"), "http://[::ffff:1.2.3.4]/x")))
    }
}
