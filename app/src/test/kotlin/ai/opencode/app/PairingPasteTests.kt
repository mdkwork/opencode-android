package ai.opencode.app

import ai.opencode.core.dependencies.PasteboardClient
import ai.opencode.core.testing.TestIsolationRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/** The scanner's Paste Link. Ordinary mistakes stay beside Paste, never the error report card. */
class PairingPasteTests {
    @get:Rule val isolation = TestIsolationRule()

    private val shared = AppTestShared()

    @Test
    fun failedPasteSaysWhyBesidePasteWithoutTheErrorCard() = runTest {
        val clipboard = Locked<String?>(null)
        val effects = detachedScope(coroutineContext)
        val store = shared.appStore(shared.appState(), effects) {
            this[PasteboardClient] = PasteboardClient(setURL = {}, string = { clipboard.value })
        }
        store.send(AppFeature.Action.PastePairingCodeTapped) {
            it.copy(pasteError = "Your clipboard is empty", connection = AppFeature.State.Connection.Picking)
        }
        assertNull(store.state.errorMessage)
        clipboard.set("hello")
        store.send(AppFeature.Action.PastePairingCodeTapped) { it.copy(pasteError = "That isn’t a pairing link") }
        // Local Pair codes on loopback are accepted, not refused.
        assertNull(pasteProblem("http://127.0.0.1:4096/auth/connect/abc"))
        store.send(AppFeature.Action.ScanPairingCodeTapped) { it.copy(pasteError = null, isScanningPairingCode = true) }
        store.finish()
        effects.skipInFlightEffects()
    }

    /** The link as a terminal wraps it, or inside the command's whole output, pastes. */
    @Test
    fun copiedPairingLinkPastes() {
        val link = "https://abc.opentunnel.xyz/auth/connect/Ab3_x-9QAb3_x-9QAb3_x-"
        assertNull(pasteProblem(link.take(50) + "\n" + link.drop(50)))
        assertNull(pasteProblem("\n  Open a link to connect. Links work once and expire in 5 minutes.\n\n  $link\n\n"))
        assertEquals("That isn’t a pairing link", pasteProblem("see https://example.com/docs."))
    }

    /** A remote link stays remote when the Local Pair flow is what pasted it. */
    @Test
    fun remoteLinkStaysRemoteAfterLocalPairing() {
        val remote = "https://abcdefghijklmnop.opentunnel.xyz/auth/connect/Ab3_x-9QAb3_x-9QAb3_x-"
        val link = validatePairing(remote, local = true).getOrThrow()
        assertFalse(link.isLoopback)
        assertFalse(link.prefersLocal)
        assertEquals("https://abcdefghijklmnop.opentunnel.xyz", link.origin)
        assertEquals(listOf("https://abcdefghijklmnop.opentunnel.xyz"), link.redeemOrigins)
        assertEquals("https://abcdefghijklmnop.opentunnel.xyz", link.server.url)
    }
}
