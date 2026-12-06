import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { runInNewContext } from 'node:vm';
const source = readFileSync(new URL('../www/native-payment-return.js', import.meta.url), 'utf8');
const reference = 'SSL-ABCDEFGHIJKLMNOPQRST';
const schemes = { capp: 'co.linolife.app', papp: 'co.linolife.papp', aapp: 'co.linolife.aapp' };
async function setup({ surface = 'capp', origin = 'https://linolife.co', native = true, frame = false,
    launch, store = new Map(), pathname = `/${surface}`, blocked = false, eventAtRegistration } = {}) {
    const visits = []; let listener;
    const window = { Capacitor: { isNativePlatform: () => native, Plugins: { App: {
        addListener: async (_, fn) => { listener = fn; if (eventAtRegistration) fn({ url: eventAtRegistration }); },
        getLaunchUrl: async () => launch,
    } } } };
    window.top = frame ? {} : window;
    runInNewContext(source, { window, URL, Date, location: { origin, pathname, assign: path => visits.push(path) },
        sessionStorage: { getItem: key => { if (blocked) throw Error(); return store.get(key); },
            setItem: (key, value) => store.set(key, value) } });
    await new Promise(resolve => setImmediate(resolve));
    return { visits, emit: url => listener?.({ url }), listening: !!listener };
}
test('warm payment links return each app to its own authenticated server route once', async () => {
    for (const [surface, scheme] of Object.entries(schemes)) {
        const app = await setup({ surface });
        const url = `${scheme}://payment-return/${reference}`;
        app.emit(url); app.emit(url);
        assert.deepEqual(app.visits, [`/${surface}/payments/return/${reference}`]);
    }
});
test('cold launch is consumed across documents without re-opening an old payment', async () => {
    const store = new Map(), launch = { url: `co.linolife.app://payment-return/${reference}` };
    assert.equal((await setup({ launch, store })).visits.length, 1);
    assert.equal((await setup({ launch, store })).visits.length, 0);
    const current = await setup({ pathname: `/capp/payments/return/${reference}` });
    current.emit(launch.url); assert.equal(current.visits.length, 0);
    assert.equal((await setup({ launch, blocked: true })).visits.length, 0);
});
test('a newer retained payment return wins over a stale initial launch URL', async () => {
    const fresh = 'SSL-' + 'Z'.repeat(20);
    const state = await setup({ launch: { url: `co.linolife.app://payment-return/${reference}` },
        eventAtRegistration: `co.linolife.app://payment-return/${fresh}` });
    assert.deepEqual(state.visits, [`/capp/payments/return/${fresh}`]);
});
test('untrusted links cannot navigate, authenticate or declare payment success', async () => {
    const app = await setup();
    for (const url of [
        'https://evil.test/capp', `co.linolife.papp://payment-return/${reference}`,
        `co.linolife.app://other/${reference}`, `co.linolife.app://payment-return/${reference}?paid=1`,
        `co.linolife.app://user@payment-return/${reference}`, `co.linolife.app://payment-return:443/${reference}`,
        `co.linolife.app://payment-return/${reference}#x`, 'co.linolife.app://payment-return/../logout',
        'co.linolife.app://payment-return/SSL-invalid',
    ]) app.emit(url);
    assert.deepEqual(app.visits, []);
    for (const options of [{ native: false }, { frame: true }, { origin: 'https://evil.test' }, { surface: 'capp-other' }])
        assert.equal((await setup(options)).listening, false);
});

test('both platforms bundle the handler and register the correct app scheme', () => {
    const config = JSON.parse(readFileSync(new URL('../capacitor.config.json', import.meta.url)));
    const surface = new URL(config.server.url).pathname.slice(1);
    assert.equal(config.appId, schemes[surface]);
    for (const prefix of ['android/app/src/main/assets/', 'ios/App/App/']) {
        const synced = JSON.parse(readFileSync(new URL('../' + prefix + 'capacitor.config.json', import.meta.url)));
        assert.equal(synced.appendUserAgent, `LinoLifeNative/${surface}/1`);
        assert.equal(synced.plugins.App.disableBackButtonHandler, true);
        assert.equal(readFileSync(new URL('../' + prefix + 'public/native-payment-return.js', import.meta.url), 'utf8'), source);
    }
    const android = JSON.parse(readFileSync(new URL('../android/app/src/main/assets/capacitor.plugins.json', import.meta.url)));
    assert.ok(android.some(plugin => plugin.pkg === '@capacitor/app'));
    const ios = readFileSync(new URL('../ios/App/App/Info.plist', import.meta.url), 'utf8');
    assert.match(ios, new RegExp(`<key>CFBundleURLSchemes</key><array><string>${config.appId.replaceAll('.', '\\.')}</string>`));
});
