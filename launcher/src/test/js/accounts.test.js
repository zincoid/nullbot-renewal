import assert from 'node:assert/strict';
import {beforeEach, describe, test} from 'node:test';
import {setImmediate} from 'node:timers/promises';

const elements = new Map();
const requests = [];
const notices = [];
const confirmations = [];

function element(id) {
    if (!elements.has(id)) {
        elements.set(id, {
            value: '',
            addEventListener(event, handler) {
                this['on' + event] = handler;
            },
            appendChild() {},
            focus() {},
            showModal() {
                this.open = true;
            },
            close() {
                this.open = false;
                this.onclose();
            },
            reset() {
                for (const input of this.elements) input.value = '';
            }
        });
    }
    return elements.get(id);
}

function api(path, options) {
    if (path.endsWith('/cmd-disables') && options?.method === 'POST') {
        requests.push({path, body: JSON.parse(options.body)});
        return;
    }
    if (path.endsWith('/keywords')) {
        if (!options) return [{id: 1, keyword: 'hi', cmd: 'Echo', args: [], enabled: true}];
        const request = Promise.withResolvers();
        requests.push({path, body: JSON.parse(options.body), ...request});
        return request.promise;
    }
    if (options?.method === 'DELETE') {
        requests.push({path, method: options.method});
        return;
    }
    if (path.endsWith('/setting')) {
        const request = Promise.withResolvers();
        requests.push({path, body: options?.body && JSON.parse(options.body), ...request});
        return request.promise;
    }
    if (path.includes('?')) return {items: [{id: 'A', name: 'Alice'}, {id: 'B'}], total: 2};
    return [];
}

globalThis.document = {querySelectorAll: () => [], createElement: () => ({})};
globalThis.window = {
    ConsoleUI: {t: (key, params) => params?.name ? key + ' ' + params.name : key},
    ConsoleUtils: {
        $: element, api, escapeHtml: String, emptyRow: () => '', renderPager() {},
        confirmAction(message) {
            const confirmation = Promise.withResolvers();
            confirmations.push({message, ...confirmation});
            return confirmation.promise;
        },
        setStatus: (status, text) => status.textContent = text,
        toast: text => notices.push(text)
    }
};

const accounts = await import('../../../../console/src/main/resources/static/console/ui/views/accounts.js');

function settings(prompt) {
    return {
        privateAiPrompt: prompt, aiPrompt: prompt, limitCapacity: '5',
        limitRefill: '2', limitInterval: '1', aiChatFrequency: '0.1'
    };
}

for (const type of ['user', 'group']) {
    const prefix = type === 'user' ? 'us-' : 'gs-';
    const promptKey = type === 'user' ? 'privateAiPrompt' : 'aiPrompt';
    const dialog = () => element(type + '-dialog');
    const form = () => element(type + '-setting-form');
    const prompt = () => element(prefix + 'prompt');
    const status = () => element(prefix + 'status').textContent;
    const submit = () => form().onsubmit({preventDefault() {}});

    function open(id) {
        const button = {closest: () => ({dataset: {id}})};
        const closest = selector => selector === '[data-' + type + '-settings]' ? button : null;
        element(type + 's-body').onclick({target: {closest}});
        return requests.at(-1);
    }

    describe(type + ' accounts', () => {
        beforeEach(async () => {
            elements.clear();
            requests.length = 0;
            notices.length = 0;
            confirmations.length = 0;
            form().elements = [prompt(), element('save')];
            accounts.bind();
            accounts.showAccountsTab(type + 's');
            accounts.loadAccounts();
            await setImmediate();
        });

        if (type === 'group') {
            test('only the whole-group option can submit a wildcard disable rule', async () => {
                open('A').resolve(settings('A'));
                await setImmediate();
                const count = requests.length;
                element('gcd-cmd').value = 'Echo';
                element('gcd-target').value = 'user';
                element('gcd-user').value = ' * ';
                await element('gcd-add').onclick();
                assert.equal(requests.length, count);
                assert.equal(element('gcd-status').textContent, 'cmdDisable.userWildcard');

                element('gcd-target').value = '*';
                element('gcd-target').onchange();
                assert.equal(element('gcd-status').textContent, '');
                await element('gcd-add').onclick();
                assert.deepEqual(requests.at(-1), {
                    path: '/groups/A/cmd-disables',
                    body: {userId: '*', cmd: 'Echo', duration: ''}
                });
                dialog().close();
            });

            test('keyword conflicts are localized and cleared when editing a rule', async () => {
                open('A').resolve(settings('A'));
                await setImmediate();
                element('kw-keyword').value = 'hi';
                element('kw-cmd').value = 'Echo';
                const saving = element('kw-save').onclick();
                const request = requests.at(-1);
                assert.equal(request.path, '/groups/A/keywords');
                assert.deepEqual(request.body, {keyword: 'hi', cmd: 'Echo', args: []});
                request.reject(Object.assign(new Error('Keyword exists: hi'), {status: 409}));
                await saving;
                assert.equal(element('kw-status').textContent, 'group.keywordExists');

                const button = {dataset: {id: '1', kwAction: 'edit'}};
                element('kw-body').onclick({target: {closest: () => button}});
                assert.equal(element('kw-status').textContent, '');
                assert.equal(element('kw-save').textContent, 'group.keywordSave');
                dialog().close();
            });

            test('a late keyword conflict cannot overwrite another group form', async () => {
                open('A').resolve(settings('A'));
                await setImmediate();
                element('kw-keyword').value = 'hi';
                element('kw-cmd').value = 'Echo';
                const saving = element('kw-save').onclick();
                const pending = requests.at(-1);
                dialog().close();
                open('B').resolve(settings('B'));
                await setImmediate();
                element('kw-keyword').value = 'other';
                pending.reject(Object.assign(new Error('Keyword exists: hi'), {status: 409}));
                await saving;
                assert.equal(element('kw-keyword').value, 'other');
                assert.equal(element('kw-status').textContent, '');
                dialog().close();
            });
        }

        test('removing a registration requires confirmation for the selected account', async () => {
            const body = element(type + 's-body');
            assert.match(body.innerHTML, /accounts\.removeRegistration/);
            const button = {closest: () => ({dataset: {id: 'A'}})};
            const closest = selector => selector === '[data-delete-' + type + ']' ? button : null;

            body.onclick({target: {closest}});
            assert.equal(confirmations[0].message, 'accounts.' + type + 'RemoveConfirm Alice');
            confirmations[0].resolve(false);
            await setImmediate();
            assert.equal(requests.length, 0);

            body.onclick({target: {closest}});
            confirmations[1].resolve(true);
            await setImmediate();
            assert.deepEqual(requests, [{path: '/' + type + 's/A', method: 'DELETE'}]);
            assert.deepEqual(notices, ['accounts.' + type + 'Removed']);
        });

        test('a late response cannot be submitted for a different account', async () => {
            const first = open('A');
            dialog().close();
            open('B').resolve(settings('B'));
            await setImmediate();
            first.resolve(settings('A'));
            await setImmediate();
            assert.equal(prompt().value, 'B');
            const saving = submit();
            const pending = requests.at(-1);
            assert.equal(pending.path, '/' + type + 's/B/setting');
            assert.equal(pending.body[promptKey], 'B');
            dialog().close();
            open('A').resolve(settings('fresh'));
            await setImmediate();
            pending.resolve();
            await saving;
            assert.equal(dialog().open, true);
            assert.equal(prompt().value, 'fresh');
            assert.equal(requests.length, 4);
            assert.deepEqual(notices, []);
            dialog().close();
        });

        test('reopening the same account ignores old errors and blocks unready saves', async () => {
            const first = open('A');
            dialog().close();
            const retry = open('A');
            const count = requests.length;
            assert.equal(prompt().value, '');
            assert.equal(element('save').disabled, true);
            submit();
            retry.reject(new Error('load failed'));
            await setImmediate();
            first.reject(new Error('obsolete'));
            await setImmediate();
            assert.equal(status(), 'load failed');
            submit();
            assert.equal(requests.length, count);
            dialog().close();
        });

        test('save failures allow retry and duplicate submissions are ignored', async () => {
            open('A').resolve(settings('saved'));
            await setImmediate();
            const count = requests.length;
            const saving = submit();
            submit();
            assert.equal(requests.length, count + 1);
            requests.at(-1).reject(new Error('save failed'));
            await saving;
            assert.equal(status(), 'save failed');
            assert.equal(element('save').disabled, false);
            const retry = submit();
            requests.at(-1).resolve();
            await retry;
            if (type === 'group') {
                requests.at(-1).resolve(settings('refreshed'));
                await setImmediate();
                assert.equal(prompt().value, 'refreshed');
                assert.equal(element('save').disabled, false);
                dialog().close();
            } else {
                assert.equal(dialog().open, false);
            }
            assert.equal(notices.length, 1);
        });
    });
}
