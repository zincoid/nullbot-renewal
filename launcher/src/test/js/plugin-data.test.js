import assert from 'node:assert/strict';
import {beforeEach, test} from 'node:test';
import {setImmediate} from 'node:timers/promises';

const elements = new Map();
const requests = [];

function element(id) {
    if (!elements.has(id)) {
        elements.set(id, {
            value: '',
            addEventListener(event, handler) {
                this['on' + event] = handler;
            },
            showModal() {
                this.open = true;
            }
        });
    }
    return elements.get(id);
}

globalThis.document = {querySelectorAll: () => []};
globalThis.window = {
    ConsoleUI: {t: key => key},
    ConsoleUtils: {
        $: element,
        setStatus: (status, text) => status.textContent = text,
        api(path, options) {
            const request = Promise.withResolvers();
            requests.push({path, options, ...request});
            return request.promise;
        }
    }
};

const page = await import('../../../../console/src/main/resources/static/console/ui/views/plugin-data.js');
const plugin = {id: 'hello', jar: 'hello.jar', state: 'LOADED'};

beforeEach(() => {
    requests.length = 0;
    elements.clear();
    page.bind();
    page.openPluginData(plugin);
});

test('a failed config load blocks saving until a successful refresh', async () => {
    requests[0].reject(new Error('failed'));
    await setImmediate();
    assert.equal(element('plugin-config-save').disabled, true);
    assert.equal(element('plugin-config-save-reload').disabled, true);
    assert.equal(element('plugin-config-refresh').disabled, false);
    element('plugin-config-save').onclick();
    assert.equal(requests.length, 1);

    const refresh = element('plugin-config-refresh').onclick();
    requests[1].resolve({exists: false, content: ''});
    await refresh;
    assert.equal(element('plugin-config-save').disabled, false);
    element('plugin-config-content').value = 'enabled=true';
    const saving = element('plugin-config-save').onclick();
    assert.equal(requests[2].path, '/plugins/hello.jar/config');
    assert.equal(requests[2].options.method, 'PUT');
    assert.deepEqual(JSON.parse(requests[2].options.body), {content: 'enabled=true'});
    requests[2].resolve({content: 'enabled=true'});
    await saving;
});

test('reopening the dialog discards old inputs, close events and config responses', async () => {
    const dialog = element('plugin-data-dialog');
    dialog.open = false;
    element('plugin-data-files').value = 'old.png';
    element('plugin-data-filter').value = 'previous';
    page.openPluginData({...plugin, id: 'game', jar: 'game.jar'});
    dialog.onclose();
    requests[1].resolve({exists: true, content: 'current'});
    await setImmediate();
    requests[0].resolve({exists: true, content: 'old'});
    await setImmediate();

    assert.equal(element('plugin-data-files').value, '');
    assert.equal(element('plugin-data-filter').value, '');
    assert.equal(element('plugin-config-content').value, 'current');
    dialog.open = false;
    dialog.onclose();
    assert.equal(element('plugin-config-content').value, '');
});

test('reopening the same jar ignores a late config response during refresh', async () => {
    const dialog = element('plugin-data-dialog');
    dialog.open = false;
    dialog.onclose();
    page.openPluginData(plugin);

    requests[1].resolve({exists: true, content: 'current'});
    await setImmediate();
    const refresh = element('plugin-config-refresh').onclick();
    requests[0].resolve({exists: true, content: 'old'});
    await setImmediate();

    assert.equal(element('plugin-config-content').value, 'current');
    assert.equal(element('plugin-config-refresh').disabled, true);
    requests[2].resolve({exists: true, content: 'refreshed'});
    await refresh;
    assert.equal(element('plugin-config-content').value, 'refreshed');
    assert.equal(element('plugin-config-refresh').disabled, false);
});
