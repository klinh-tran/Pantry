package app.mypantry.fridge.data

import app.mypantry.fridge.data.lookup.HttpReply
import app.mypantry.fridge.data.lookup.LastSearch
import app.mypantry.fridge.data.lookup.OffFetcher
import app.mypantry.fridge.data.lookup.PhotoAsks
import app.mypantry.fridge.data.lookup.PhotoSearchOutcome
import app.mypantry.fridge.data.lookup.PhotoSearchQueue
import app.mypantry.fridge.domain.PhotoSuggest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The search queue: one at a time, 6 s apart, back-off, and a quiet stop when offline or failing. */
class PhotoSearchQueueTest {
    private val pepsi = """{"products":[{"product_name":"Pepsi Max","brands":"Pepsi",
        "image_front_url":"https://images.openfoodfacts.org/images/products/1/front_en.jpg"}]}"""

    private class Timeout : Exception()

    private inner class Fake(val replies: MutableList<() -> HttpReply>) : OffFetcher {
        var clock = 0L
        val starts = mutableListOf<Long>()
        val urls = mutableListOf<String>()
        var inFlight = 0
        var maxInFlight = 0
        override suspend fun get(url: String): HttpReply {
            starts += clock; urls += url
            inFlight++; maxInFlight = maxOf(maxInFlight, inFlight)
            try { yield(); return (replies.removeFirstOrNull() ?: { HttpReply(200, pepsi) })() } finally { inFlight-- }
        }
        fun queue(last: LastSearch = LastSearch()) = PhotoSearchQueue(this, now = { clock }, sleep = { clock += it }, timeout = { it is Timeout }, lastStartBox = last)
    }

    private fun query(name: String) = assertNotNull(PhotoSuggest.queryFor(name, "", ""))

    @Test fun searchesAreSerialAndAtLeastSixSecondsApart() = runBlocking<Unit> {
        val f = Fake(mutableListOf())
        val q = f.queue()
        repeat(4) { f.clock += 1_000; assertIs<PhotoSearchOutcome.Done>(q.search(query("Pepsi Max"))) }
        assertEquals(listOf(1_000L, 7_000L, 13_000L, 19_000L), f.starts)
        assertEquals(1, f.maxInFlight)
        assertTrue(f.urls.all { it.startsWith("https://world.openfoodfacts.org/cgi/search.pl?search_terms=pepsi+max&") })
    }

    @Test fun aNewAddFlowStillWaitsForTheGap() = runBlocking<Unit> {
        val f = Fake(mutableListOf())
        val last = LastSearch()
        f.queue(last).search(query("Pepsi Max"))
        f.clock += 1_000                       // closed and reopened the Add flow straight away
        f.queue(last).search(query("Pepsi Max"))
        assertEquals(listOf(0L, 6_000L), f.starts)
    }

    @Test fun aLateSearchDoesNotWait() = runBlocking<Unit> {
        val f = Fake(mutableListOf())
        val q = f.queue()
        q.search(query("Pepsi Max"))
        f.clock += 60_000
        q.search(query("Pepsi Max"))
        assertEquals(listOf(0L, 60_000L), f.starts)
    }

    @Test fun busyServerBacksOffThenSucceeds() = runBlocking<Unit> {
        val f = Fake(mutableListOf({ HttpReply(429, "") }, { HttpReply(503, "") }))
        val r = f.queue().search(query("Pepsi Max"))
        assertEquals("Pepsi Max", assertIs<PhotoSearchOutcome.Done>(r).suggestion?.label)
        // 0, then 6 s back-off, then 12 s back-off (each also ≥ 6 s after the last start)
        assertEquals(listOf(0L, 6_000L, 18_000L), f.starts)
    }

    @Test fun threeFailuresInARowStopForGood() = runBlocking<Unit> {
        val f = Fake(mutableListOf({ HttpReply(500, "") }, { throw Timeout() }, { HttpReply(429, "") }))
        val q = f.queue()
        assertEquals(PhotoSearchOutcome.Stopped, q.search(query("Pepsi Max")))
        assertTrue(q.stopped)
        assertEquals(PhotoSearchOutcome.Stopped, q.search(query("Pepsi Max")))
        assertEquals(3, f.starts.size) // nothing more is sent
    }

    @Test fun backOffDoublesUpToAMinute() {
        assertEquals(listOf(6_000L, 12_000L, 24_000L, 48_000L, 60_000L, 60_000L), (1..6).map(PhotoSearchQueue::backoffMs))
    }

    @Test fun offlineStopsAtOnceQuietly() = runBlocking<Unit> {
        val f = Fake(mutableListOf({ throw IOException("no network") }))
        val q = f.queue()
        assertEquals(PhotoSearchOutcome.Stopped, q.search(query("Pepsi Max")))
        assertEquals(PhotoSearchOutcome.Stopped, q.search(query("Pepsi Max")))
        assertEquals(1, f.starts.size)
        assertEquals(0L, f.clock) // never waited
    }

    @Test fun aSuccessResetsTheFailureCount() = runBlocking<Unit> {
        val f = Fake(mutableListOf({ HttpReply(500, "") }, { HttpReply(500, "") }, { HttpReply(200, pepsi) },
            { HttpReply(500, "") }, { HttpReply(500, "") }))
        val q = f.queue()
        assertIs<PhotoSearchOutcome.Done>(q.search(query("Pepsi Max")))
        assertIs<PhotoSearchOutcome.Done>(q.search(query("Pepsi Max")))
    }

    @Test fun notFoundIsAnAnswerNotAFailure() = runBlocking<Unit> {
        val f = Fake(MutableList(5) { { HttpReply(404, "") } })
        val q = f.queue()
        repeat(5) { assertEquals(PhotoSearchOutcome.Done(null), q.search(query("Pepsi Max"))) }
    }

    @Test fun cancellingStopsTheSearch() = runBlocking<Unit> {
        val hang = object : OffFetcher { override suspend fun get(url: String): HttpReply = awaitCancellation() }
        val q = PhotoSearchQueue(hang, now = { 0L }, sleep = {})
        val job = async { q.search(query("Pepsi Max")) }
        yield()
        job.cancel()
        assertFailsWith<CancellationException> { job.await() }
    }

    @Test fun eachNameIsAskedOnceInOrder() {
        val asks = PhotoAsks()
        val a = query("PEPSI MAX 2L"); val b = query("Pepsi Max 330ml"); val c = query("Cadbury Dairy Milk")
        assertEquals(a.key, b.key) // sizes share one search
        assertEquals(listOf(a, c), asks.want(listOf(a, b, c)))
        assertEquals(emptyList(), asks.want(listOf(a, b, c))) // asked already (found or not: never again)
    }

    @Test fun atMostThirtyPerReceipt() {
        val asks = PhotoAsks()
        val qs = (1..40).map { assertNotNull(PhotoSuggest.queryFor("Heinz soup " + "z".repeat(it + 1), "", "")) }
        assertEquals(qs.take(30), asks.want(qs))
        assertEquals(emptyList(), asks.want(qs))
    }

    @Test fun aLineEditedAwayBeforeItsTurnIsSkippedAndCanBeAskedAgain() {
        val asks = PhotoAsks()
        val a = query("Pepsi Max"); val b = query("Pepsi Max Cherry")
        asks.want(listOf(a))
        asks.want(listOf(b))               // renamed before the search ran
        assertEquals(false, asks.stillWanted(a))
        assertEquals(true, asks.stillWanted(b))
        assertEquals(listOf(a), asks.want(listOf(a))) // renamed back: asked again
    }
}
