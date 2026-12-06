/* Native payment links select a server-owned result. They never confirm a payment. */
(() => {
    'use strict';
    if (window.top !== window || location.origin !== 'https://linolife.co') return;
    const surface = location.pathname.match(/^\/(capp|papp|aapp)(?:\/|$)/)?.[1];
    const scheme = { capp: 'co.linolife.app:', papp: 'co.linolife.papp:', aapp: 'co.linolife.aapp:' }[surface];
    const app = window.Capacitor?.Plugins?.App;
    if (!scheme || !window.Capacitor?.isNativePlatform?.() || !app) return;
    let last, receivedLink = false;
    const destination = (value) => {
        try {
            const url = new URL(value);
            if (url.protocol !== scheme || url.hostname !== 'payment-return' || url.port ||
                url.username || url.password || url.search || url.hash ||
                !/^\/SSL-[A-Z0-9]{20}$/.test(url.pathname)) return;
            return `/${surface}/payments/return${url.pathname}`;
        } catch (_) { /* Ignore links outside the payment-return contract. */ }
    };
    const open = ({ url } = {}) => {
        const path = destination(url);
        if (!path || path === location.pathname || (last?.url === url && Date.now() - last.at < 3000)) return;
        last = { url, at: Date.now() };
        // Laravel checks the existing app session, payment owner and current status.
        location.assign(path);
    };
    // Install the retained warm-start listener before querying the cold-start URL.
    Promise.resolve(app.addListener('appUrlOpen', (event) => {
        if (destination(event?.url)) receivedLink = true;
        open(event);
    })).then(() => app.getLaunchUrl()).then((launch) => {
        if (!destination(launch?.url)) return;
        try {
            const key = 'linolife-payment-launch';
            if (sessionStorage.getItem(key) === launch.url) return;
            // getLaunchUrl remains set across documents. Consume once to avoid a return loop.
            sessionStorage.setItem(key, launch.url);
        } catch (_) { return; }
        // A retained/new intent takes precedence over an older launch URL.
        if (!receivedLink) open(launch);
    }).catch(() => { /* Browser fallback keeps a visible Open app button. */ });
})();
