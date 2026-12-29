import assert from 'node:assert/strict';
import {test} from 'node:test';

test('configuration cards use the key, description and value supplied by the API', async () => {
    const item = {
        key: 'test_dynamic_setting',
        description: 'A setting supplied by the server',
        value: 'custom value',
        defaultValue: 'default value',
        customized: true
    };
    const input = {};
    const cards = [];
    const elements = {
        'config-status': {},
        'config-total': {},
        configs: {appendChild: card => cards.push(card)}
    };
    globalThis.document = {
        createElement: () => ({querySelector: selector => selector === '.value' ? input : {}})
    };
    globalThis.window = {
        ConsoleUI: {t: key => key},
        ConsoleUtils: {
            $: id => elements[id],
            api: async path => {
                assert.equal(path, '/config');
                return [item];
            },
            escapeHtml: String,
            setStatus() {}
        }
    };

    const {loadConfig} = await import('../../../../console/src/main/resources/static/console/ui/views/config.js');
    await loadConfig();

    assert.equal(cards.length, 1);
    assert.ok(cards[0].innerHTML.includes(`<code>${item.key}</code>`));
    assert.ok(cards[0].innerHTML.includes(item.description));
    assert.equal(input.value, item.value);
});
