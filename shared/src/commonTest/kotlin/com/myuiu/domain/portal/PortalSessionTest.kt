package com.myuiu.domain.portal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class FakeBrowser(var url: String) : BrowserHandle {
    val loaded = mutableListOf<String>()
    val scripts = mutableListOf<String>()
    override fun loadUrl(url: String) { loaded += url; this.url = url }
    override fun reload() = Unit
    override fun goBack() = Unit
    override fun currentUrl() = url
    override fun runScript(script: String) { scripts += script }
}

class PortalSessionTest {
    private val login = Credentials("011221000", "pa\"ss'</script>")

    private fun session(
        request: PortalRequest = PortalRequest(Portal.UCAM),
        saved: Credentials? = login,
        autoSignIn: Boolean = true,
        offerToSave: Boolean = true,
        bridge: Boolean = true,
    ) = PortalSession(request, { saved }, autoSignIn, { offerToSave }, bridge)

    @Test
    fun successfulAutoSignIn() {
        val s = session()
        assertTrue(s.signIn.overlayVisible)
        val script = s.scriptAfterLoad("https://ucam.uiu.ac.bd/Security/LogIn.aspx")
        assertNotNull(script)
        assertTrue("AUTO_SUBMIT = true" in script)
        s.onBridgeMessage("""{"type":"state","hasLogin":true}""")
        s.onBridgeMessage("""{"type":"autosubmit"}""")
        assertTrue(s.signIn.overlayVisible)
        // After the post-back, the home page has no login form.
        s.onBridgeMessage("""{"type":"state","hasLogin":false}""")
        assertEquals(SignInController.Phase.Done, s.signIn.phase)
        assertFalse(s.signIn.overlayVisible)
        assertFalse(s.signIn.mayAutoSubmit, "never submits twice in one visit")
    }

    @Test
    fun wrongSavedPasswordShowsTheLoginPageInsteadOfLooping() {
        val s = session()
        s.onBridgeMessage("""{"type":"autosubmit"}""")
        s.onBridgeMessage("""{"type":"state","hasLogin":true}""")
        assertEquals(SignInController.Phase.Failed, s.signIn.phase)
        assertEquals(SignInController.Failure.WRONG_PASSWORD, s.signIn.failure)
        assertFalse(s.signIn.overlayVisible)
        val retry = s.scriptAfterLoad("https://ucam.uiu.ac.bd/")!!
        assertTrue("AUTO_SUBMIT = false" in retry)
        assertTrue("var PASS = \"\";" in retry, "the rejected password is not filled in again")
        assertTrue("var USER = \"011221000\";" in retry)
    }

    @Test
    fun singlePageAppThatStaysOnTheFormIsReportedStuck() {
        val s = session(PortalRequest(Portal.UCAM_CLOUD))
        s.onBridgeMessage("""{"type":"autosubmit"}""")
        s.onBridgeMessage("""{"type":"state","stuck":true}""")
        assertEquals(SignInController.Phase.Failed, s.signIn.phase)
        assertEquals(SignInController.Failure.NOT_FINISHED, s.signIn.failure)
    }

    @Test
    fun alreadySignedInSkipsTheOverlay() {
        val s = session()
        s.onBridgeMessage("""{"type":"state","hasLogin":false}""")
        assertEquals(SignInController.Phase.Done, s.signIn.phase)
    }

    @Test
    fun noOverlayWithoutSavedLoginOrWhenTurnedOff() {
        assertEquals(SignInController.Phase.Idle, session(saved = null).signIn.phase)
        assertEquals(SignInController.Phase.Idle, session(autoSignIn = false).signIn.phase)
        assertEquals(SignInController.Phase.Idle, session(bridge = false).signIn.phase)
        assertEquals(SignInController.Phase.Idle, session(PortalRequest(Portal.WEBSITE)).signIn.phase)
    }

    @Test
    fun passwordsAreOnlyInjectedIntoThePortalsOwnHttpsPages() {
        val s = session()
        assertNull(s.scriptAfterLoad("https://evil.example.com/ucam.uiu.ac.bd"))
        assertNull(s.scriptAfterLoad("http://ucam.uiu.ac.bd/"))
        assertNull(s.scriptAfterLoad("https://elms.uiu.ac.bd/login/index.php"))
        assertNull(s.scriptAfterLoad(null))
        assertNotNull(s.scriptAfterLoad("https://ucam.uiu.ac.bd/Security/LogIn.aspx"))
    }

    @Test
    fun savedValuesAreEscapedInTheScript() {
        val script = session().scriptAfterLoad("https://ucam.uiu.ac.bd/")!!
        assertTrue("var PASS = \"pa\\\"ss'</script>\";" in script, script.lines().first { "PASS =" in it })
    }

    @Test
    fun singlePageAppsWaitLongerBeforeDecidingThereIsNoLoginForm() {
        assertTrue("var SETTLE = 3;" in session().scriptAfterLoad("https://ucam.uiu.ac.bd/")!!)
        assertTrue("var SETTLE = 8;" in session(PortalRequest(Portal.UCAM_CLOUD)).scriptAfterLoad("https://uiu.ucamcloud.com/login")!!)
    }

    @Test
    fun returnsToTheRequestedPageOnceAfterAutomaticSignIn() {
        val s = session(PortalRequest(Portal.UCAM_CLOUD, Portal.SECTION_SELECTION_URL, "Section Selection"))
        val browser = FakeBrowser("https://uiu.ucamcloud.com/login")
        s.handle = browser
        s.onBridgeMessage("""{"type":"autosubmit"}""")
        browser.url = "https://uiu.ucamcloud.com/console"
        s.onBridgeMessage("""{"type":"state","hasLogin":false}""")
        assertEquals(listOf(Portal.SECTION_SELECTION_URL), browser.loaded)
        s.onBridgeMessage("""{"type":"state","hasLogin":false}""")
        assertEquals(1, browser.loaded.size)
    }

    @Test
    fun doesNotRedirectWhenAlreadyThereOrNotAutoSubmitted() {
        val s = session(PortalRequest(Portal.UCAM_CLOUD, Portal.SECTION_SELECTION_URL))
        val browser = FakeBrowser("https://uiu.ucamcloud.com/console")
        s.handle = browser
        s.onBridgeMessage("""{"type":"state","hasLogin":false}""")
        assertTrue(browser.loaded.isEmpty(), "no redirect without an automatic sign-in")

        val s2 = session(PortalRequest(Portal.UCAM_CLOUD, Portal.SECTION_SELECTION_URL))
        val b2 = FakeBrowser("https://uiu.ucamcloud.com/console/section-select/")
        s2.handle = b2
        s2.onBridgeMessage("""{"type":"autosubmit"}""")
        s2.onBridgeMessage("""{"type":"state","hasLogin":false}""")
        assertTrue(b2.loaded.isEmpty())
    }

    @Test
    fun offersToSaveOnlyNewLogins() {
        val s = session()
        s.onBridgeMessage("""{"type":"login","u":"011221000","p":"pa\"ss'</script>"}""")
        assertNull(s.pendingSave, "same as the saved login")
        s.onBridgeMessage("""{"type":"login","u":"011221000","p":"new"}""")
        assertEquals(Credentials("011221000", "new"), s.pendingSave)

        val off = session(offerToSave = false)
        off.onBridgeMessage("""{"type":"login","u":"a","p":"b"}""")
        assertNull(off.pendingSave)
    }

    @Test
    fun ignoresMalformedMessages() {
        val s = session()
        s.onBridgeMessage("not json")
        s.onBridgeMessage("""{"type":{"nested":1}}""")
        s.onBridgeMessage("""{"type":"state","hasLogin":"maybe"}""")
        assertEquals(SignInController.Phase.SigningIn, s.signIn.phase)
    }

    @Test
    fun loadErrorsAndTimeoutRevealThePage() {
        val s = session()
        s.onMainFrameError("net::ERR_NAME_NOT_RESOLVED")
        assertEquals("net::ERR_NAME_NOT_RESOLVED", s.error)
        assertFalse(s.signIn.overlayVisible)
        s.onPageStarted()
        assertNull(s.error)

        val t = session()
        t.signIn.onTimeout()
        assertFalse(t.signIn.overlayVisible)
    }

    @Test
    fun debugCaptureOnlyOnPortalPages() {
        val s = session()
        val browser = FakeBrowser("https://www.google.com/")
        s.handle = browser
        s.requestCapture()
        assertNotNull(s.captureError)
        assertTrue(browser.scripts.isEmpty())

        browser.url = "https://ucam.uiu.ac.bd/Home.aspx"
        s.captureError = null
        s.requestCapture()
        assertEquals(1, browser.scripts.size)
        s.onBridgeMessage("""{"type":"capture","html":"<html></html>"}""")
        assertEquals("<html></html>", s.pendingCapture)
    }
}

class PortalHostsTest {
    @Test
    fun inAppHosts() {
        assertTrue(PortalHosts.isInApp("https://elms.uiu.ac.bd/my/"))
        assertTrue(PortalHosts.isInApp("https://uiu.ucamcloud.com/console"))
        assertTrue(PortalHosts.isInApp("https://login.microsoftonline.com/common"))
        assertFalse(PortalHosts.isInApp("https://drive.google.com/file/d/x"))
        assertFalse(PortalHosts.isInApp("https://uiu.ac.bd.evil.com/"))
        assertFalse(PortalHosts.isInApp("mailto:someone@uiu.ac.bd"))
    }

    @Test
    fun samePageIgnoresQueryAndSlash() {
        assertTrue(PortalHosts.samePage("https://uiu.ucamcloud.com/console/section-select/?x=1", Portal.SECTION_SELECTION_URL))
        assertFalse(PortalHosts.samePage("https://uiu.ucamcloud.com/console", Portal.SECTION_SELECTION_URL))
        assertFalse(PortalHosts.samePage(null, Portal.SECTION_SELECTION_URL))
    }

    @Test
    fun ucamCloudFallsBackToUcamLogin() {
        val store = mutableMapOf<String, String>()
        val secure = object : com.myuiu.platform.SecureStore {
            override fun get(key: String) = store[key]
            override fun put(key: String, value: String) { store[key] = value }
            override fun remove(key: String) { store.remove(key) }
            override fun contains(key: String) = key in store
        }
        val creds = com.myuiu.data.CredentialStore(secure)
        assertNull(creds.loginFor(Portal.UCAM_CLOUD))
        creds.save(Portal.UCAM, Credentials("011", "pw"))
        assertEquals(Credentials("011", "pw"), creds.loginFor(Portal.UCAM_CLOUD))
        assertEquals("""{"u":"011","p":"pw"}""", store["ucam"], "same stored format as app version 1.0")
        creds.save(Portal.UCAM_CLOUD, Credentials("011", "other"))
        assertEquals("other", creds.loginFor(Portal.UCAM_CLOUD)?.password)
    }
}
