import {
    $, t, api, escapeHtml, formatTime, toast, confirmAction
} from '../app-shared.js';
import {createChatList} from '../chat-list.js';

const state = {
    detail: null,
    search: '',
    detailLoading: false,
    detailError: '',
    busy: false
};
const chats = createChatList('memories', {renderSide, meta, onSelect: loadDetail});
export const loadMemories = chats.load;

let detailRequestId = 0;

function filteredFacts() {
    const facts = state.detail && Array.isArray(state.detail.semantic)
        ? state.detail.semantic : [];
    const keyword = state.search.trim().toLowerCase();
    if (!keyword) return facts;
    return facts.filter(fact => String(fact.content || '').toLowerCase().includes(keyword));
}

function memoryTime(memory) {
    const created = formatTime(memory.createdAt);
    const updated = formatTime(memory.updatedAt);
    return updated !== '-' && updated !== created
        ? `${created} – ${updated}` : created;
}

// ════ Render ══════════════════

function renderSide(chat) {
    const badges = [];
    if (Number(chat.episodic) > 0) {
        badges.push(`<span class="memories-badge"
                title="${escapeHtml(t('memories.episodic'))}">${escapeHtml(t('memories.episodicShort'))}</span>`);
    }
    if (Number(chat.semantic) > 0) {
        const count = escapeHtml(t('memories.semanticCount', {n: chat.semantic}));
        badges.push(`<span class="memories-badge" title="${count}">${count}</span>`);
    }
    const badgeHtml = badges.length
        ? `<span class="memories-chat__badges">${badges.join('')}</span>`
        : '';
    const timeHtml = chat.lastAt
        ? `<time class="memories-chat__time">${escapeHtml(formatTime(chat.lastAt))}</time>`
        : '';
    return badgeHtml || timeHtml
        ? `<span class="memories-chat__side">${timeHtml}${badgeHtml}</span>`
        : '';
}

function meta(chat) {
    const parts = [];
    if (Number(chat.episodic) > 0) {
        parts.push(t('memories.episodic'));
    }
    parts.push(t('memories.semanticCount', {n: chat.semantic}));
    return parts.join(' · ');
}

function renderFacts() {
    const container = $('memories-facts');
    if (!container) return;
    const facts = filteredFacts();
    if (!facts.length) {
        container.innerHTML = `<div class="memories-empty">${escapeHtml(t(
            state.search.trim() ? 'memories.searchEmpty' : 'memories.semanticEmpty'))}</div>`;
        return;
    }
    container.innerHTML = facts.map(fact => `
        <article class="memories-fact">
            <div class="memories-fact__head">
                <span class="memories-fact__id">#${escapeHtml(String(fact.id))}</span>
                <time class="memories-fact__time" title="${escapeHtml(memoryTime(fact))}">
                    ${escapeHtml(formatTime(fact.updatedAt))}
                </time>
                <button type="button" class="memories-fact__delete btn-delete"
                        data-action="delete-semantic" data-id="${escapeHtml(String(fact.id))}"
                        title="${escapeHtml(t('common.delete'))}"
                        aria-label="${escapeHtml(t('common.delete'))}"></button>
            </div>
            <p class="memories-fact__content">${escapeHtml(fact.content || '')}</p>
        </article>`).join('');
}

function renderDetail() {
    const list = $('memories-list');
    if (!chats.id) {
        list.innerHTML = chats.emptyState(t('memories.selectChat'));
        return;
    }
    if (state.detailLoading) {
        list.innerHTML = chats.emptyState(t('common.loading'));
        return;
    }
    if (state.detailError) {
        list.innerHTML = chats.emptyState(state.detailError, true);
        return;
    }
    const detail = state.detail;
    if (!detail) {
        list.innerHTML = chats.emptyState(t('memories.selectChat'));
        return;
    }
    const chat = chats.current;
    const episodic = detail.episodic;
    const semantic = Array.isArray(detail.semantic) ? detail.semantic : [];
    const total = chat ? Number(chat.semantic) || 0 : semantic.length;
    const truncationHint = total > semantic.length
        ? `<p class="memories-hint">${escapeHtml(t('memories.truncated', {n: semantic.length}))}</p>`
        : '';

    const episodicHtml = episodic
        ? `<section class="memories-block memories-block--episodic">
               <header class="memories-block__head">
                   <h3>${escapeHtml(t('memories.episodic'))}</h3>
                   <time>${escapeHtml(memoryTime(episodic))}</time>
                   <button type="button" class="small danger btn-delete"
                           data-action="delete-episodic">${escapeHtml(t('common.delete'))}</button>
               </header>
               <div class="memories-episodic">${escapeHtml(episodic.content || '')}</div>
           </section>`
        : `<section class="memories-block memories-block--episodic is-empty">
               <header class="memories-block__head">
                   <h3>${escapeHtml(t('memories.episodic'))}</h3>
                   <button type="button" class="small danger btn-delete"
                           data-action="delete-episodic" disabled>${escapeHtml(t('common.delete'))}</button>
               </header>
               <div class="memories-empty">${escapeHtml(t('memories.episodicEmpty'))}</div>
           </section>`;

    const semanticHtml = `
        <section class="memories-block memories-block--semantic">
            <header class="memories-block__head">
                <h3>${escapeHtml(t('memories.semantic'))}
                    <span class="memories-count">${escapeHtml(String(total))}</span>
                </h3>
                <div class="memories-tools">
                    <input type="search" id="memories-search" class="memories-search"
                           value="${escapeHtml(state.search)}"
                           placeholder="${escapeHtml(t('memories.searchPlaceholder'))}"
                           aria-label="${escapeHtml(t('memories.searchPlaceholder'))}"
                           ${total ? '' : 'disabled'}>
                    <span class="memories-tools__divider" aria-hidden="true"></span>
                    <button type="button" class="small danger btn-delete"
                            data-action="clear-semantic" ${total ? '' : 'disabled'}>
                        ${escapeHtml(t('memories.clear'))}
                    </button>
                </div>
            </header>
            ${truncationHint}
            <div class="memories-facts" id="memories-facts"></div>
        </section>`;

    list.innerHTML = episodicHtml + semanticHtml;
    renderFacts();
}

async function loadDetail(chatId, changed = false) {
    // 切换会话后，先前请求的内容和错误都不再属于当前面板。
    const requestId = ++detailRequestId;
    if (changed) {
        state.search = '';
    }
    state.detailLoading = !!chatId;
    state.detailError = '';
    state.detail = null;
    renderDetail();
    if (!chatId) return;
    try {
        const params = new URLSearchParams({chatId});
        const detail = await api('/memories?' + params.toString());
        if (requestId !== detailRequestId) return;
        state.detail = detail;
        state.detailLoading = false;
        renderDetail();
    } catch (e) {
        if (requestId !== detailRequestId) return;
        state.detailLoading = false;
        state.detailError = t('memories.loadDetailFailed', {msg: e.message});
        renderDetail();
        toast(state.detailError, 'error');
    }
}

async function deleteMemory(action, id) {
    if (state.busy || !chats.id) return;
    const requestId = detailRequestId;
    const chatId = chats.id;
    const name = chats.current?.name || chatId;
    let path;
    let prompt;
    if (action === 'delete-episodic') {
        path = '/memories/episodic';
        prompt = t('memories.deleteEpisodicConfirm', {name});
    } else if (action === 'delete-semantic' && Number.isFinite(id)) {
        path = '/memories/semantic/' + id;
        prompt = t('memories.deleteSemanticConfirm', {id});
    } else if (action === 'clear-semantic') {
        path = '/memories/semantic';
        prompt = t('memories.clearConfirm', {name});
    } else {
        return;
    }
    if (!await confirmAction(prompt) || requestId !== detailRequestId) return;
    state.busy = true;
    try {
        await api(path + '?' + new URLSearchParams({chatId}), {method: 'DELETE'});
        if (requestId !== detailRequestId) return;
        toast(t(action === 'clear-semantic' ? 'memories.cleared' : 'memories.deleted'), 'ok');
        await loadMemories();
    } catch (e) {
        if (requestId !== detailRequestId) return;
        toast(t('memories.actionFailed', {msg: e.message}), 'error');
    } finally {
        state.busy = false;
    }
}

export function bind() {
    chats.bind();
    $('memories-list').addEventListener('click', event => {
        const button = event.target.closest('button[data-action]');
        if (!button) return;
        const action = button.dataset.action;
        if (action === 'retry') {
            if (chats.id) {
                loadDetail(chats.id);
            } else {
                loadMemories();
            }
        } else {
            deleteMemory(action, Number(button.dataset.id));
        }
    });
    $('memories-list').addEventListener('input', event => {
        if (event.target.id !== 'memories-search') return;
        state.search = event.target.value;
        renderFacts();
    });
}

export function onLocaleChange() {
    chats.render();
    renderDetail();
}
