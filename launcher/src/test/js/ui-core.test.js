import assert from 'node:assert/strict';
import {test} from 'node:test';

globalThis.document = {readyState: 'loading', addEventListener() {}};
globalThis.window = {};
globalThis.localStorage = {getItem: () => 'test'};

await import('../../../../console/src/main/resources/static/console/ui/ui-core.js');

const {api, apiBlob} = window.ConsoleUtils;

for (const request of [api, apiBlob]) {
    test(request.name + ' preserves problem details and always provides an HTTP fallback', async () => {
        globalThis.fetch = async () => Response.json({detail: 'Invalid value'}, {status: 400});
        await assert.rejects(request('/test'), {message: 'Invalid value'});

        globalThis.fetch = async () => Response.json({}, {status: 503});
        await assert.rejects(request('/test'), {message: 'HTTP 503'});

        globalThis.fetch = async () => Response.json({detail: '  '}, {status: 502});
        await assert.rejects(request('/test'), {message: 'HTTP 502'});

        globalThis.fetch = async () => new Response(null, {status: 404, statusText: 'Not Found'});
        await assert.rejects(request('/test'), {message: 'Not Found'});
    });
}

test('unauthorized requests clear the token and return to login', async () => {
    const redirects = [];
    const removed = [];
    globalThis.location = {replace: path => redirects.push(path)};
    localStorage.removeItem = key => removed.push(key);
    globalThis.fetch = async () => new Response(null, {status: 401});

    for (const request of [api, apiBlob]) {
        await assert.rejects(request('/test'), {message: 'Unauthorized'});
    }
    assert.deepEqual(removed, ['nullbot.console.token', 'nullbot.console.token']);
    assert.deepEqual(redirects, ['login.html', 'login.html']);
});

test('successful requests preserve JSON, text, empty responses and binary data', async () => {
    globalThis.fetch = async () => Response.json({id: 'test'});
    assert.deepEqual(await api('/test'), {id: 'test'});
    globalThis.fetch = async () => new Response('hello');
    assert.equal(await api('/test'), 'hello');
    globalThis.fetch = async () => new Response(null, {status: 204});
    assert.equal(await api('/test'), null);
    globalThis.fetch = async () => new Response(new Uint8Array([255, 0, 127]));
    assert.deepEqual(await (await apiBlob('/test')).bytes(), new Uint8Array([255, 0, 127]));
});
