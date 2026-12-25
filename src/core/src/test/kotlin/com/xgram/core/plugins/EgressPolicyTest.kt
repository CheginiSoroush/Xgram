package com.xgram.core.plugins

import java.net.InetAddress
import java.net.UnknownHostException
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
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
    fun a_private_ip_literal_needs_the_exact_address_granted() {
        // the domain grant cannot carry a request into the LAN: only the address literal itself passes,
        // and that grant shows on the install sheet like any other scope
        assertEquals(
            "not-granted",
            readErrorCode(EgressPolicy.screenHop(grants("fetch(example.com)"), "http://192.168.1.1/x")),
        )
        assertNull(EgressPolicy.screenHop(grants("fetch(example.com)", "fetch(192.168.1.1)"), "http://192.168.1.1/x"))
        assertNull(EgressPolicy.screenHop(grants("fetch(192.168.1.1)"), "http://192.168.1.1/x"))
    }

    @Test
    fun the_private_ranges_are_blocked_even_when_a_domain_grant_covers_the_path() {
        val denied = listOf(
            "127.0.0.1", "10.0.0.1", "172.16.5.4", "172.31.255.255", "192.168.0.15",
            "169.254.169.254", "100.64.1.2", "0.0.0.0", "255.255.255.255", "224.0.0.1",
            "198.18.0.1", "203.0.113.9", "[::1]", "[::]", "[fc00::1]", "[fd12::1]", "[fe80::1]",
            "[::ffff:10.0.0.1]", "[::ffff:127.0.0.1]", "[64:ff9b::10.0.0.2]", "[2002:c0a8:1::1]",
        )
        for (host in denied) {
            assertEquals(
                "not-granted",
                readErrorCode(EgressPolicy.screenHop(grants("fetch(example.com)"), "http://$host/x")),
                host,
            )
        }
    }

    @Test
    fun a_public_address_literal_is_granted_exactly_and_never_resolved() {
        val mustNotResolve = { _: String -> throw AssertionError("address literals must not resolve") }
        assertNull(EgressPolicy.screenHop(grants("fetch(93.184.216.34)"), "http://93.184.216.34/x", mustNotResolve))
        assertNull(EgressPolicy.screenHop(grants("fetch(2606:4700::6810:85e5)"), "http://[2606:4700::6810:85e5]/x", mustNotResolve))
    }

    @Test
    fun a_domain_resolving_private_is_refused_until_the_literal_is_granted() {
        val lan = { _: String -> arrayOf(InetAddress.getByName("192.168.1.5")) }
        val wire = EgressPolicy.screenHop(grants("fetch(lan.example)"), "http://lan.example/x", lan)
        assertEquals("not-granted", readErrorCode(wire))
        val decoded = PluginWire.decode(wire!!) as PluginWire.Value.PluginErr
        assertEquals("fetch(192.168.1.5)", decoded.grant, "the hint must be the installable literal scope")
        assertNull(EgressPolicy.screenHop(grants("fetch(lan.example)", "fetch(192.168.1.5)"), "http://lan.example/x", lan))
    }

    @Test
    fun a_domain_resolving_public_passes_without_a_literal_grant() {
        val public = { _: String -> arrayOf(InetAddress.getByName("93.184.216.34")) }
        assertNull(EgressPolicy.screenHop(grants("fetch(lan.example)"), "http://lan.example/x", public))
    }

    @Test
    fun an_unresolvable_domain_is_not_treated_as_private() {
        val dead = { _: String -> throw UnknownHostException("lan.example") }
        assertNull(EgressPolicy.screenHop(grants("fetch(lan.example)"), "http://lan.example/x", dead))
    }

    @Test
    fun a_mapped_tunnelled_or_6to4_address_is_judged_by_the_ipv4_it_carries() {
        assertTrue(EgressPolicy.isPrivateAddress(InetAddress.getByName("10.1.2.3")))
        assertTrue(EgressPolicy.isPrivateAddress(InetAddress.getByName("::ffff:10.1.2.3")))
        assertTrue(EgressPolicy.isPrivateAddress(InetAddress.getByName("64:ff9b::192.168.0.1")))
        assertTrue(EgressPolicy.isPrivateAddress(InetAddress.getByName("2002:c0a8:1::1")))
        assertFalse(EgressPolicy.isPrivateAddress(InetAddress.getByName("2002:0808:0808::1")))
        assertFalse(EgressPolicy.isPrivateAddress(InetAddress.getByName("93.184.216.34")))
        assertFalse(EgressPolicy.isPrivateAddress(InetAddress.getByName("2606:4700::6810:85e5")))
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
