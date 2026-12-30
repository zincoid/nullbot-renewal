import assert from 'node:assert/strict';
import {beforeEach, test} from 'node:test';
import {setImmediate} from 'node:timers/promises';

const views = '../../../../console/src/main/resources/static/console/ui/views/';
const group = {chatId: 'g:1', name: 'Group', type: 'group'};
const user = {chatId: 'p:1', name: 'User', type: 'private'};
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
                this[event === 'close' ? 'onclose' : event] = listener;
            },
            showModal() {
                this.open = true;
            },
            close() {
                this.open = false;
                this.onclose?.();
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
        apiBlob: path => request(path),
        formatBytes: String,
        setStatus: (node, value) => node.textContent = value,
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

test('changing chats while a reset is pending cancels the old confirmation', async () => {
    const page = await import(views + 'messages.js?confirm');
    const deleted = [];
    request = (path, options) => {
        if (options?.method === 'DELETE') deleted.push(path);
        return path.endsWith('/chats') ? [group, user] : [];
    };
    page.bind();
    await page.loadMessages();
    const reset = element('messages-reset').onclick();
    element('messages-chat-switch').press({chatKind: 'private'});
    confirm.resolve(true);
    await reset;
    assert.deepEqual(deleted, []);
    assert.deepEqual(warnings, []);
});

test('a pending send cannot leave group text in the private composer', async () => {
    const page = await import(views + 'messages.js?send');
    const delivery = Promise.withResolvers();
    request = (path, options) => {
        if (options?.method === 'POST') return delivery.promise;
        return path.endsWith('/chats') ? [group, user] : [];
    };
    page.bind();
    await page.loadMessages();
    const input = element('messages-input');
    input.style = {};
    input.value = 'for the group';
    const sending = element('messages-compose').submit({preventDefault() {}});
    element('messages-chat-switch').press({chatKind: 'private'});
    assert.equal(input.value, '');
    delivery.resolve({stored: true});
    await sending;
    assert.equal(input.disabled, false);
    assert.deepEqual(warnings, []);
});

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

test('message refresh tracks late images and reused platform ids without rounding record ids', async t => {
    const page = await import(views + 'messages.js?records');
    let refresh;
    t.mock.method(globalThis, 'setInterval', callback => { refresh = callback; });
    globalThis.document = {hidden: false};
    const item = {chatId: group.chatId, id: '9', recordId: '9007199254740993', attachmentCount: 0};
    const last = {...item, id: '10', recordId: '9007199254740994'};
    let first = item;
    const pending = Promise.withResolvers();
    const paths = [];
    request = path => {
        if (path.endsWith('/chats')) return [group];
        if (path.includes('/attachments')) {
            paths.push(path);
            return pending.promise;
        }
        return [first, last];
    };
    page.bind();
    await page.loadMessages();
    const timeline = element('messages-timeline');
    assert.doesNotMatch(timeline.innerHTML, /data-record-id/);
    first = {...item, attachmentCount: 1};
    const toggle = element('messages-auto-refresh');
    toggle.checked = true;
    toggle.change();
    await setImmediate();
    assert.match(timeline.innerHTML, /data-record-id="9007199254740993"/);
    timeline.press({action: 'attachments', recordId: item.recordId});
    assert.deepEqual(paths, ['/messages/9007199254740993/attachments?chatId=g%3A1']);
    first = {...first, recordId: '9007199254740995'};
    await refresh();
    assert.match(timeline.innerHTML, /data-record-id="9007199254740995"/);
    assert.equal(element('message-attachments-dialog').open, false);
    pending.reject(new Error('obsolete'));
    await setImmediate();
    assert.equal(element('message-attachments-status').textContent, '');
});

test('attachment thumbnails, previews and downloads expire when the chat changes', async t => {
    const page = await import(views + 'messages.js?attachments');
    const content = Promise.withResolvers();
    const paths = [];
    const urls = t.mock.method(URL, 'createObjectURL', () => 'blob:test');
    globalThis.document = {querySelector: () => ({})};
    request = path => {
        if (path.endsWith('/chats')) return [group, user];
        if (path.includes('/content?')) {
            paths.push(path);
            return content.promise;
        }
        if (path.includes('/attachments?')) return [{id: 8, original: 'a.png', contentType: 'image/png'}];
        return [{chatId: group.chatId, id: '9', recordId: '21', attachmentCount: 1}];
    };
    page.bind();
    await page.loadMessages();
    element('messages-timeline').press({action: 'attachments', recordId: '21'});
    await setImmediate();
    const list = element('message-attachments-list');
    list.press({action: 'preview-attachment', id: '8'});
    list.press({action: 'download-attachment', id: '8'});
    assert.deepEqual(paths, Array(3).fill('/messages/21/attachments/8/content?chatId=g%3A1'));
    element('messages-chat-switch').press({chatKind: 'private'});
    content.resolve(new Blob());
    await setImmediate();
    assert.equal(urls.mock.callCount(), 0);
    assert.equal(element('message-attachments-dialog').open, false);
    assert.deepEqual(warnings, []);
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

test('late deletion errors and details stay in the originating chat', async () => {
    const page = await import(views + 'memories.js?late');
    const deletion = Promise.withResolvers();
    const detail = Promise.withResolvers();
    request = (path, options) => {
        if (path.endsWith('/chats')) return [group, user];
        if (options?.method === 'DELETE') return deletion.promise;
        if (path.includes('p%3A1')) return {semantic: [{id: 1, content: 'private fact'}]};
        return detail.promise;
    };
    page.bind();
    const loading = page.loadMemories();
    await setImmediate();
    element('memories-chat-switch').press({chatKind: 'private'});
    detail.resolve({semantic: [{id: 1, content: 'group fact'}]});
    await loading;
    assert.match(element('memories-facts').innerHTML, /private fact/);
    confirm.resolve(true);
    element('memories-list').press({action: 'delete-semantic', id: '1'});
    await setImmediate();
    element('memories-chat-switch').press({chatKind: 'group'});
    deletion.reject(new Error('stale response'));
    await setImmediate();
    assert.match(element('memories-facts').innerHTML, /group fact/);
    assert.deepEqual(warnings, []);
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
