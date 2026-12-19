// Keep this independent of ES modules so a WebView that cannot parse the UI still gives guidance.
(function () {
  function failed() {
    var panel = document.getElementById('webError');
    if (!panel || !panel.hidden) return;
    document.querySelector('#startup > p').hidden = true;
    panel.hidden = false;
    if (window.Road) window.Road.call('event', '{"group":"system","code":"WEB_START"}');
  }
  window.addEventListener('error', failed, true);
  window.setTimeout(function () {
    window.removeEventListener('error', failed, true);
    failed();
  }, 12000);
}());
