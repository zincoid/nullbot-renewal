import {$, api, escapeHtml, t, toast} from './app-shared.js';

export function createChatList(view, {renderSide, meta, onSelect}) {
    const field = name => $(view + '-' + name);
    const byKind = {group: [], private: []};
    let kind = 'group';
    // 用户手动选择会话类型后，刷新列表时保留选择，即使该分类暂时为空。
    let chosen = false;

    const list = {
        items: [],
        id: null,
        loading: false,
        error: '',
        requestId: 0,
        get current() {
            return byKind[kind].find(chat => chat.chatId === list.id) || null;
        },
        bind, load, replace, render, emptyState
    };

    function emptyState(text, retry = false) {
        const button = retry
            ? ` <button type="button" class="small" data-action="retry">${escapeHtml(t('common.refresh'))}</button>`
            : '';
        return `<div class="${view}-state">${escapeHtml(text)}${button}</div>`;
    }

    function render() {
        const chat = list.current;
        field('head').hidden = !chat;
        if (chat) {
            field('chat-name').textContent = chat.name || chat.chatId;
            const id = field('chat-id');
            id.textContent = chat.chatId;
            id.title = chat.chatId;
            field('chat-meta').textContent = meta(chat);
            const badge = field('chat-kind');
            badge.textContent = t('messages.kind.' + kind);
            badge.className = `${view}-kind ${view}-kind--${kind}`;
        }

        field('group-count').textContent = byKind.group.length;
        field('private-count').textContent = byKind.private.length;
        const switcher = field('chat-switch');
        switcher.dataset.active = kind;
        switcher.querySelectorAll('button[data-chat-kind]').forEach(button => {
            const active = button.dataset.chatKind === kind;
            button.classList.toggle('active', active);
            button.setAttribute('aria-pressed', String(active));
        });

        const rows = field('chat-list');
        if (list.loading || list.error) {
            rows.innerHTML = emptyState(list.loading ? t('common.loading') : list.error);
        } else if (!byKind[kind].length) {
            rows.innerHTML = emptyState(t(view + (kind === 'private' ? '.emptyPrivateChats' : '.emptyGroupChats')));
        } else {
            rows.innerHTML = byKind[kind].map(renderRow).join('');
        }
    }

    function renderRow(chat) {
        const active = chat.chatId === list.id;
        const name = chat.name || chat.chatId;
        const secondary = name === chat.chatId ? '' : chat.chatId;
        return `
            <button type="button" class="${view}-chat${active ? ' active' : ''}"
                    data-chat-id="${escapeHtml(chat.chatId)}" aria-pressed="${active}">
                <span class="${view}-chat__main">
                    <span class="${view}-chat__name">${escapeHtml(name)}</span>
                    ${secondary ? `<span class="${view}-chat__id">${escapeHtml(secondary)}</span>` : ''}
                </span>
                ${renderSide(chat)}
            </button>`;
    }

    function replace(items, error = '') {
        list.items = items;
        list.error = error;
        byKind.group = items.filter(chat => chat.type === 'group');
        byKind.private = items.filter(chat => chat.type === 'private');
        if (!chosen && !error) {
            chosen = true;
            if (!byKind.group.length && byKind.private.length) {
                kind = 'private';
            }
        }
        if (!list.current) {
            list.id = byKind[kind][0]?.chatId ?? null;
        }
        render();
    }

    async function load() {
        // 请求可能乱序返回，只有最近发起的请求可以更新列表状态。
        const requestId = ++list.requestId;
        list.loading = true;
        list.error = '';
        render();
        let items;
        let error = '';
        try {
            const chats = await api('/' + view + '/chats');
            items = Array.isArray(chats) ? chats : [];
        } catch (e) {
            items = [];
            error = t(view + '.loadChatsFailed', {msg: e.message});
        }
        if (requestId !== list.requestId) return;
        list.loading = false;
        const previous = list.id;
        replace(items, error);
        if (error) {
            toast(error, 'error');
        }
        await onSelect(list.id, previous !== list.id);
    }

    function bind() {
        field('refresh').onclick = load;
        field('chat-list').addEventListener('click', event => {
            const id = event.target.closest('button[data-chat-id]')?.dataset.chatId;
            if (!id || id === list.id) return;
            list.id = id;
            render();
            onSelect(id, true);
        });
        field('chat-switch').addEventListener('click', event => {
            const next = event.target.closest('button[data-chat-kind]')?.dataset.chatKind;
            if (next === kind || (next !== 'group' && next !== 'private')) return;
            kind = next;
            chosen = true;
            list.id = byKind[kind][0]?.chatId ?? null;
            render();
            onSelect(list.id, true);
        });
    }

    return list;
}
