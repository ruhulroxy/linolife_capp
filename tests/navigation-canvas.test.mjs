import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

test('native and synced app canvases match the light hosted page without changing authentication', () => {
    for (const path of ['capacitor.config.json', 'android/app/src/main/assets/capacitor.config.json', 'ios/App/App/capacitor.config.json']) {
        const config = JSON.parse(readFileSync(new URL('../' + path, import.meta.url), 'utf8'));
        assert.equal(config.backgroundColor, '#ffffff');
        assert.equal(config.server.url, 'https://linolife.co/capp');
    }
    assert.match(readFileSync(new URL('../capacitor.config.ts', import.meta.url), 'utf8'), /backgroundColor: '#ffffff'/);
    const theme = readFileSync(new URL('../android/app/src/main/res/values/styles.xml', import.meta.url), 'utf8');
    assert.ok(theme.includes('<item name="android:windowBackground">@android:color/white</item>'));
    const swift = readFileSync(new URL('../ios/App/App/LinoLifeViewController.swift', import.meta.url), 'utf8');
    assert.ok(swift.includes('underPageBackgroundColor = .white'));
    assert.ok(swift.includes('WKWebsiteDataStore.default()'));
    assert.ok(!swift.includes('nonPersistent(') && !swift.includes('removeData('));
    assert.ok(readFileSync(new URL('../ios/App/App/SceneDelegate.swift', import.meta.url), 'utf8').includes('appWindow.backgroundColor = .white'));
});
