package com.myuiu.domain.portal

import kotlinx.serialization.json.JsonPrimitive

/**
 * JavaScript injected into a portal's own pages (never into other sites).
 *
 * It finds a login form by looking for exactly one visible password field and the
 * text field before it. That works for ELMS (Moodle), UCAM (ASP.NET) and UCAM Cloud
 * (React) without hard-coding field ids, and it ignores "change password" forms,
 * which have several password fields.
 *
 * Messages posted to the app through [BRIDGE_NAME] (only the portal's origin can reach it):
 * - `{type:'state', hasLogin:true|false}` – whether this page is a login page
 * - `{type:'state', stuck:true}` – an automatic sign-in didn't leave the login form
 *   (the button is clicked only once it is enabled, e.g. after a human check passes)
 * - `{type:'autosubmit'}` – the script pressed the sign-in button
 * - `{type:'login', u, p}` – the user signed in; offer to save these
 */
object LoginScript {
    const val BRIDGE_NAME = "myuiuBridge"

    /**
     * @param settleChecks how many 400 ms checks without a login form before the page
     *   is reported as "not a login page" (longer for single-page apps).
     */
    fun build(saved: Credentials?, autoSubmit: Boolean, settleChecks: Int = 3): String {
        val user = JsonPrimitive(saved?.username.orEmpty()).toString()
        val pass = JsonPrimitive(saved?.password.orEmpty()).toString()
        return """
(function () {
  var HAS_SAVED = ${saved != null};
  var USER = $user;
  var PASS = $pass;
  var AUTO_SUBMIT = ${autoSubmit && saved != null};
  var SETTLE = $settleChecks;

  function visible(el) {
    return !!(el.offsetWidth || el.offsetHeight || el.getClientRects().length);
  }
  function textLike(el) {
    return ['text', 'email', 'number', 'tel'].indexOf((el.type || 'text').toLowerCase()) >= 0;
  }
  function findLogin() {
    var pws = Array.prototype.filter.call(document.querySelectorAll('input[type=password]'), visible);
    if (pws.length !== 1) return null;
    var pw = pws[0];
    var scope = pw.form || document;
    var user = null;
    Array.prototype.forEach.call(scope.querySelectorAll('input'), function (el) {
      if (textLike(el) && visible(el) &&
          (el.compareDocumentPosition(pw) & Node.DOCUMENT_POSITION_FOLLOWING)) {
        user = el;
      }
    });
    return { user: user, pw: pw };
  }
  function setValue(el, value) {
    var setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set;
    setter.call(el, value);
    el.dispatchEvent(new Event('input', { bubbles: true }));
    el.dispatchEvent(new Event('change', { bubbles: true }));
  }
  function post(message) {
    try {
      if (window.$BRIDGE_NAME) window.$BRIDGE_NAME.postMessage(JSON.stringify(message));
    } catch (e) {}
  }
  function report() {
    var f = findLogin();
    if (!f || !f.pw.value) return;
    post({ type: 'login', u: f.user ? f.user.value : '', p: f.pw.value });
  }
  function submit(f, done) {
    var form = f.pw.form;
    var button = (form || document).querySelector(
      'button[type=submit], input[type=submit], input[type=image], button:not([type])');
    // Some portals keep the button disabled until a "verify you're human" check passes.
    // Wait for it like a person would (never try to get around the check).
    var waited = 0;
    (function attempt() {
      if (button && (button.disabled || button.getAttribute('aria-disabled') === 'true') && waited < 40) {
        waited++;
        setTimeout(attempt, 500);
        return;
      }
      if (button) button.click();
      else if (form && form.requestSubmit) form.requestSubmit();
      else if (form) form.submit();
      done();
    })();
  }
  function watchAfterSubmit() {
    // Single-page apps (UCAM Cloud) sign in without reloading, so watch the form.
    var checks = 0;
    var w = setInterval(function () {
      checks++;
      if (!findLogin()) { clearInterval(w); post({ type: 'state', hasLogin: false }); }
      else if (checks >= 20) { clearInterval(w); post({ type: 'state', stuck: true }); }
    }, 500);
  }

  if (!window.__myuiuHooked) {
    window.__myuiuHooked = true;
    document.addEventListener('submit', report, true);
    document.addEventListener('click', function (e) {
      var t = e.target && e.target.closest
        ? e.target.closest('button, input[type=submit], input[type=image], a')
        : null;
      if (t) report();
    }, true);
    document.addEventListener('keydown', function (e) {
      if (e.key === 'Enter') report();
    }, true);
  }

  if (window.__myuiuPolling) return;
  window.__myuiuPolling = true;
  var tries = 0;
  function check() {
    tries++;
    var f = findLogin();
    if (!f) {
      if (tries === SETTLE) post({ type: 'state', hasLogin: false });
      if (tries > SETTLE + 25) { clearInterval(timer); window.__myuiuPolling = false; }
      return;
    }
    clearInterval(timer);
    window.__myuiuPolling = false;
    post({ type: 'state', hasLogin: true });
    if (!HAS_SAVED || window.__myuiuFilled) return;
    window.__myuiuFilled = true;
    if (f.user && !f.user.value) setValue(f.user, USER);
    if (!f.pw.value) setValue(f.pw, PASS);
    if (!AUTO_SUBMIT) return;
    post({ type: 'autosubmit' });
    setTimeout(function () { submit(f, watchAfterSubmit); }, 300);
  }
  var timer = setInterval(check, 400);
  check();
})();
""".trimIndent()
    }
}
