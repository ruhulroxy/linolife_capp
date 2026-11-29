/* Startup handoff: authentication is resolved by Laravel before this document is sent. */
(() => {
    'use strict';
    if (window.top && window.top !== window) return;
    let sent = false, fallback;
    const ready = () => {
        if (sent || document.documentElement.dataset.appReady !== 'true') return;
        const api = window.Capacitor?.Plugins?.LinoLifeStartup;
        if (!api?.ready) return;
        sent = true;
        clearTimeout(fallback);
        api.ready().catch(() => { sent = false; });
    };
    window.addEventListener('linolife:ready', ready);
    document.addEventListener('DOMContentLoaded', ready, { once: true });
    // Older hosted releases can still hand off once their final app document has rendered.
    const rendered = () => {
        // Recognized server error pages are final documents too (e.g. a useful 403).
        if (!document.querySelector('[data-capp],[data-papp],[data-aapp],[data-error-surface]') ||
            window.LinoLifeEntryRedirect) return;
        const handoff = () => {
            if (sent || window.LinoLifeEntryRedirect) return;
            window.LinoLifeNavigationArrival?.finish();
            requestAnimationFrame(() => requestAnimationFrame(() => {
                if (window.LinoLifeEntryRedirect) return;
                document.documentElement.dataset.appReady = 'true';
                ready();
            }));
        };
        // The web runtime normally signals first. A failed script must not keep
        // a fully rendered document trapped behind the native launch cover.
        if (document.querySelector('meta[name="linolife-startup"]')) fallback = setTimeout(handoff, 1200);
        else handoff();
        ready();
    };
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', rendered, { once: true });
    else rendered();
})();
