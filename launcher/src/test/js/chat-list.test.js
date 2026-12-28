import assert from 'node:assert/strict';
import {beforeEach, test} from 'node:test';
import {setImmediate} from 'node:timers/promises';

const views = '../../../../console/src/main/resources/static/console/ui/views/';
const group = {chatId: 'g:1', name: 'Group', type: 'group'};
const user = {chatId: 'u:1', name: 'User', type: 'private'};
const elements = new Map();
const warnings = [];
let request;
let confirm;

function element(id) {
    if (!elements.has(id)) {
        elements.set(id, {
            value: '',
            dataset: {},
            querySelectorAll: () => [],
            insertAdjacentHTML() {},
            addEventListener(event, listener) {
                this[event] = listener;
            },
            press(dataset) {
                this.click({target: {closest: () => ({dataset})}});
            }
        });
    }
    return elements.get(id);
}

globalThis.window = {
    ConsoleUI: {t: key => key},
    ConsoleUtils: {
        $: element, escapeHtml: String, formatTime: String,
        api: (...args) => request(...args),
        confirmAction: () => confirm.promise,
        toast: text => warnings.push(text)
    }
};

beforeEach(() => {
    elements.clear();
    warnings.length = 0;
    confirm = Promise.withResolvers();
});

for (const view of ['messages', 'memories']) {
    test(view + ' ignores obsolete detail errors after switching to an empty tab', async () => {
        const page = await import(views + view + '.js?empty');
        const detail = Promise.withResolvers();
        request = path => path.endsWith('/chats') ? [user] : detail.promise;
        page.bind();
        const loading = element(view + '-refresh').onclick();
        await setImmediate();
        const tabs = element(view + '-chat-switch');
        assert.equal(tabs.dataset.active, 'private');
        tabs.press({chatKind: 'group'});
        detail.reject(new Error('stale'));
        await loading;
        assert.equal(element(view + '-head').hidden, true);
        assert.match(element(view + '-chat-list').innerHTML, /emptyGroupChats/);
        assert.deepEqual(warnings, []);
    });
}

test('the newest list wins and a manual tab choice survives a refresh', async () => {
    const page = await import(views + 'messages.js?refresh');
    const first = Promise.withResolvers();
    request = () => first.promise;
    page.bind();
    const stale = page.loadMessages();
    request = path => path.endsWith('/chats') ? [group, user, {type: 'other'}] : [];
    await page.loadMessages();
    first.resolve([]);
    await stale;
    assert.equal(element('messages-chat-id').textContent, group.chatId);
    element('messages-chat-switch').press({chatKind: 'private'});
    await page.loadMessages();
    assert.equal(element('messages-chat-id').textContent, user.chatId);
    assert.equal(element('messages-group-count').textContent, 1);
    assert.equal(element('messages-private-count').textContent, 1);
});

test('switching chats clears the memory filter and cancels a pending deletion', async () => {
    const page = await import(views + 'memories.js?confirm');
    const deleted = [];
    request = (path, options) => {
        if (options?.method === 'DELETE') {
            deleted.push(path);
        }
        return path.endsWith('/chats') ? [group, user] : {semantic: [{id: 1, content: 'fact'}]};
    };
    page.bind();
    await page.loadMemories();
    const list = element('memories-list');
    list.input({target: {id: 'memories-search', value: 'search'}});
    await page.loadMemories();
    assert.match(list.innerHTML, /value="search"/);
    list.press({action: 'clear-semantic'});
    element('memories-chat-switch').press({chatKind: 'private'});
    confirm.resolve(true);
    await setImmediate();
    assert.doesNotMatch(list.innerHTML, /value="search"/);
    assert.deepEqual(deleted, []);
});

test('confirmed memory actions target the displayed chat and the intended resource', async () => {
    const page = await import(views + 'memories.js?delete');
    const deleted = [];
    request = (path, options) => {
        if (options?.method === 'DELETE') {
            deleted.push(path);
        }
        return path.endsWith('/chats') ? [group] : {semantic: [{id: 7}], episodic: {content: 'fact'}};
    };
    page.bind();
    await page.loadMemories();
    confirm.resolve(true);
    for (const action of ['delete-episodic', 'delete-semantic', 'clear-semantic']) {
        element('memories-list').press({action, id: '7'});
        await setImmediate();
    }
    assert.deepEqual(deleted, [
        '/memories/episodic?chatId=g%3A1',
        '/memories/semantic/7?chatId=g%3A1',
        '/memories/semantic?chatId=g%3A1'
    ]);
});
