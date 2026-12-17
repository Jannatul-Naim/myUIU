package com.myuiu.domain.portal

/**
 * Scripts behind "Save page for debugging".
 *
 * The file lets developers see how a portal page is built (for example UCAM Cloud's
 * section list) without the user sharing their password:
 * - every input value is removed (passwords, IDs typed in forms),
 * - API responses keep only data; any field that looks like a token, password,
 *   secret, OTP or cookie is replaced with "[removed]", and sign-in calls are skipped.
 */
object DebugCaptureScripts {

    /** Runs at document start: remembers the last API responses in page memory only. */
    val networkRecorder: String = """
(function () {
  if (window.__myuiuNet) return;
  var log = window.__myuiuNet = [];
  var SECRET = /token|password|passwd|secret|otp|cookie|session|authorization|refresh/i;
  function redact(v) {
    if (Array.isArray(v)) return v.map(redact);
    if (v && typeof v === 'object') {
      var o = {};
      Object.keys(v).forEach(function (k) { o[k] = SECRET.test(k) ? '[removed]' : redact(v[k]); });
      return o;
    }
    return v;
  }
  function remember(url, status, text) {
    try {
      if (/\/auth\/|login|token|passkey/i.test(url)) return;
      var body;
      try { body = redact(JSON.parse(text)); } catch (e) { return; } // JSON only
      log.push({ url: String(url).split('?')[0], status: status, at: new Date().toISOString(), body: body });
      if (log.length > 40) log.shift();
    } catch (e) {}
  }
  var origFetch = window.fetch;
  if (origFetch) {
    window.fetch = function (input, init) {
      return origFetch.apply(this, arguments).then(function (resp) {
        try {
          var url = typeof input === 'string' ? input : (input && input.url) || '';
          resp.clone().text().then(function (t) { remember(url, resp.status, t); }, function () {});
        } catch (e) {}
        return resp;
      });
    };
  }
  var open = XMLHttpRequest.prototype.open;
  XMLHttpRequest.prototype.open = function (method, url) {
    this.__myuiuUrl = url;
    this.addEventListener('load', function () {
      try {
        if (this.responseType === '' || this.responseType === 'text') remember(this.__myuiuUrl, this.status, this.responseText);
      } catch (e) {}
    });
    return open.apply(this, arguments);
  };
})();
""".trimIndent()

    /** Collects a cleaned copy of the page and posts it as `{type:'capture', ...}`. */
    val capture: String = """
(function () {
  try {
    var doc = document.documentElement.cloneNode(true);
    Array.prototype.forEach.call(doc.querySelectorAll('input, textarea, select'), function (el) {
      el.removeAttribute('value');
      if (el.tagName === 'TEXTAREA') el.textContent = '';
    });
    Array.prototype.forEach.call(doc.querySelectorAll('script, noscript, iframe, svg, link[rel=preload]'), function (el) {
      el.parentNode && el.parentNode.removeChild(el);
    });
    var html = '<!-- myUIU debug capture: ' + location.href.split('?')[0] + ' at ' + new Date().toISOString() + ' -->\n' +
      '<!doctype html>\n' + doc.outerHTML;
    var net = JSON.stringify(window.__myuiuNet || [], null, 2);
    if (net.length > 3000000) net = net.slice(0, 3000000) + '\n... (cut)';
    html += '\n<script type="application/json" id="myuiu-network-log">\n' + net.replace(/<\//g, '<\\/') + '\n</script>\n';
    window.${LoginScript.BRIDGE_NAME}.postMessage(JSON.stringify({ type: 'capture', html: html }));
  } catch (e) {
    try { window.${LoginScript.BRIDGE_NAME}.postMessage(JSON.stringify({ type: 'capture', error: String(e) })); } catch (e2) {}
  }
})();
""".trimIndent()
}
