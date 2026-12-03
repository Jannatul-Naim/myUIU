package com.myuiu.app.ui.portal

import com.myuiu.app.data.Credentials
import org.json.JSONObject

/**
 * JavaScript injected into a portal's own pages (never into other sites).
 *
 * It finds a login form by looking for exactly one visible password field and the
 * text field before it. That works for ELMS (Moodle), UCAM (ASP.NET) and UCAM Cloud
 * without hard-coding field ids, and it ignores "change password" forms, which have
 * several password fields.
 *
 * - Capture: when the user signs in, the typed username/password are posted to the app
 *   through [BRIDGE_NAME], which only the portal's origin can reach.
 * - Fill: if a login is saved, it is typed into the form (and optionally submitted).
 */
object LoginScript {
    const val BRIDGE_NAME = "myuiuBridge"

    fun build(saved: Credentials?, autoSubmit: Boolean): String {
        val user = JSONObject.quote(saved?.username.orEmpty())
        val pass = JSONObject.quote(saved?.password.orEmpty())
        return """
(function () {
  var HAS_SAVED = ${saved != null};
  var USER = $user;
  var PASS = $pass;
  var AUTO_SUBMIT = $autoSubmit;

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
    if (window.$BRIDGE_NAME) window.$BRIDGE_NAME.postMessage(JSON.stringify(message));
  }
  function report() {
    var f = findLogin();
    if (!f || !f.pw.value) return;
    post({ type: 'login', u: f.user ? f.user.value : '', p: f.pw.value });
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

  if (!HAS_SAVED || window.__myuiuFilled) return;
  var tries = 0;
  var timer = setInterval(function () {
    var f = findLogin();
    if (f || ++tries > 20) clearInterval(timer);
    if (!f || window.__myuiuFilled) return;
    window.__myuiuFilled = true;
    if (f.user && !f.user.value) setValue(f.user, USER);
    if (!f.pw.value) setValue(f.pw, PASS);
    if (!AUTO_SUBMIT) return;
    var form = f.pw.form;
    var button = form
      ? form.querySelector('button[type=submit], input[type=submit], input[type=image], button:not([type])')
      : null;
    post({ type: 'autosubmit' });
    setTimeout(function () {
      if (button) button.click();
      else if (form && form.requestSubmit) form.requestSubmit();
      else if (form) form.submit();
    }, 300);
  }, 500);
})();
""".trimIndent()
    }
}
