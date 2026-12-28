package com.auralis.app.data.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedUrlPolicyTest {
    @Test
    fun rejectsLoopbackAndPrivateDestinations() {
        listOf("https://127.0.0.1/feed.xml", "https://10.0.0.1/feed.xml",
            "https://192.168.1.1/feed.xml", "https://[::1]/feed.xml").forEach { url ->
            assertTrue("Expected rejection for $url", runCatching {
                FeedUrlPolicy.requirePublicHttps(url)
            }.isFailure)
        }
    }

    @Test
    fun rejectsPlainHttpAndCredentialedUrlsBeforeDnsLookup() {
        assertTrue(runCatching { FeedUrlPolicy.requirePublicHttps("http://example.com/feed.xml") }.isFailure)
        assertTrue(runCatching { FeedUrlPolicy.requirePublicHttps("https://user:pass@example.com/feed.xml") }.isFailure)
    }

    @Test
    fun normalizesValidHttpsUrl() {
        assertEquals("https://example.com/feed.xml", FeedUrlPolicy.normalize("https://example.com/feed.xml"))
    }

    @Test
    fun filtersNonPublicRecordsFromMixedCdnDnsAnswers() {
        val publicAddress = java.net.InetAddress.getByName("8.8.8.8")
        val privateAddress = java.net.InetAddress.getByName("10.0.0.8")

        assertEquals(
            listOf(publicAddress),
            FeedUrlPolicy.filterPublicAddresses(listOf(privateAddress, publicAddress)),
        )
    }

    @Test
    fun rejectsDnsAnswersWithoutAnyPublicAddress() {
        val privateAddresses = listOf(
            java.net.InetAddress.getByName("10.0.0.8"),
            java.net.InetAddress.getByName("192.168.1.10"),
            java.net.InetAddress.getByName("127.0.0.1"),
        )

        assertTrue(runCatching {
            FeedUrlPolicy.filterPublicAddresses(privateAddresses)
        }.exceptionOrNull() is FeedException.UnsafeDestination)
    }

    @Test
    fun keepsEveryPublicAddressInMultiAddressDnsAnswer() {
        val addresses = listOf(
            java.net.InetAddress.getByName("8.8.8.8"),
            java.net.InetAddress.getByName("1.1.1.1"),
        )

        assertEquals(addresses, FeedUrlPolicy.filterPublicAddresses(addresses))
    }

    @Test
    fun rejectsReservedIpv4AndIpv6Destinations() {
        listOf(
            "192.0.2.10",
            "198.18.0.1",
            "203.0.113.10",
            "2001:db8::1",
            "fc00::1",
            "fe80::1",
            "ff02::1",
        ).forEach { address ->
            assertTrue(
                "Expected rejection for $address",
                !FeedUrlPolicy.isPublicAddress(java.net.InetAddress.getByName(address)),
            )
        }
    }

    @Test
    fun acceptsMegaphoneNasaFeedUrlShape() {
        val url = "https://feeds.megaphone.fm/NATIONALAERONAUTICSANDSPACEADMINISTRATION1776343825"

        assertEquals(url, FeedUrlPolicy.normalize(url))
    }

    @Test
    fun rejectsIpv4MappedPrivateAndNonGlobalIpv6Addresses() {
        val mappedLoopback = java.net.InetAddress.getByName("::ffff:127.0.0.1")
        val nonGlobalIpv6 = java.net.InetAddress.getByName("4000::1")
        val publicIpv6 = java.net.InetAddress.getByName("2001:4860:4860::8888")

        assertTrue(!FeedUrlPolicy.isPublicAddress(mappedLoopback))
        assertTrue(!FeedUrlPolicy.isPublicAddress(nonGlobalIpv6))
        assertTrue(FeedUrlPolicy.isPublicAddress(publicIpv6))
    }
}
