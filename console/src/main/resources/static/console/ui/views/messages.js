import {
    $, t, api, apiBlob, downloadBlob, escapeHtml, formatBytes, formatTime,
    setStatus, toast, confirmAction
} from '../app-shared.js';
import {createChatList} from '../chat-list.js';
import {invalidatePendingPreview, openPreview} from '../preview.js';
import {downloadIcon, paperclipIcon, previewIcon, sendIcon} from '../icons.js';

const state = {
    messages: [],
    messagesLoading: false,
    messagesError: '',
    sending: false,
    resetting: false
};
const chats = createChatList('messages', {renderSide, meta, onSelect: loadChatMessages});
export const loadMessages = chats.load;

let messagesRequestId = 0;

const AUTO_REFRESH_MS = 5000;
const AUTO_REFRESH_KEY = 'nullbot.console.messages.autoRefresh';
let autoRefreshTimer = 0;
let autoRefreshBusy = false;

const attachmentState = {
    messageId: null,
    items: [],
    urls: [],
    requestId: 0
};

function stamp(value) {
    if (!value) return '-';
    return String(value).replace('T', ' ').slice(0, 19);
}

function roleLabel(role) {
    return t('messages.role.' + (role === 'assistant' ? 'assistant' : 'user'));
}

// ════ Render ══════════════════

function renderSide(chat) {
    const count = t('messages.messagesCount', {n: chat.messages});
    return `
        <span class="messages-chat__side">
            <span class="messages-chat__time">${escapeHtml(formatTime(chat.lastAt))}</span>
            <span class="messages-chat__count" title="${escapeHtml(count)}">${escapeHtml(String(chat.messages))}</span>
        </span>`;
}

function meta(chat) {
    return t('messages.messagesCount', {n: chat.messages}) + ' · ' + formatTime(chat.lastAt);
}

function resizeInput() {
    const input = $('messages-input');
    input.style.height = 'auto';
    input.style.height = Math.min(Math.max(input.scrollHeight, 40), 140) + 'px';
}

function renderComposer() {
    const form = $('messages-compose');
    const input = $('messages-input');
    const button = $('messages-send');
    const hasChat = !!chats.current;
    const busy = state.sending || state.resetting;
    form.hidden = !hasChat;
    input.disabled = busy;
    button.disabled = busy || !hasChat || !input.value.trim();
    $('messages-send-label').textContent =
        state.sending ? t('messages.sending') : t('messages.send');
    $('messages-reset').disabled = busy || !hasChat;
}

function renderMessage(message) {
    const assistant = message.role === 'assistant';
    const nickname = message.nickname || message.userId || '-';
    const userId = escapeHtml(message.userId || '');
    const count = Number(message.attachmentCount) || 0;
    const reasoning = message.reasoning && message.reasoning.trim()
        ? `<details class="messages-message__reasoning">
               <summary>${escapeHtml(t('messages.reasoning'))}</summary>
               <div class="messages-message__reasoning-body">${escapeHtml(message.reasoning)}</div>
           </details>`
        : '';
    const attachments = count > 0
        ? `<button type="button" class="messages-message__attachments"
                   data-action="attachments" data-message-id="${escapeHtml(message.id)}"
                   title="${escapeHtml(t('messages.attachmentsCount', {n: count}))}"
                   aria-label="${escapeHtml(t('messages.viewAttachments'))}">
               ${paperclipIcon}
               <span>${escapeHtml(String(count))}</span>
           </button>`
        : '';
    return `
        <article class="messages-message messages-message--${assistant ? 'assistant' : 'user'}">
            <div class="messages-message__meta">
                <span class="messages-message__role">${escapeHtml(roleLabel(message.role))}</span>
                <span class="messages-message__speaker" title="${escapeHtml(nickname)}">${escapeHtml(nickname)}</span>
                ${message.userId ? `<code class="messages-message__user" title="${userId}">${userId}</code>` : ''}
                <time class="messages-message__time">${escapeHtml(stamp(message.createdAt))}</time>
            </div>
            <div class="messages-message__row">
                <div class="messages-message__bubble"
                     title="${escapeHtml(t('messages.messageId', {id: message.id}))}">
                    <div class="messages-message__content">${escapeHtml(message.content || '')}</div>
                    ${reasoning}
                </div>
                ${attachments}
            </div>
        </article>`;
}

function renderMessages() {
    const timeline = $('messages-timeline');
    if (!chats.id) {
        timeline.innerHTML = chats.emptyState(t('messages.selectChat'));
        return;
    }
    if (state.messagesLoading) {
        timeline.innerHTML = chats.emptyState(t('common.loading'));
        return;
    }
    if (state.messagesError) {
        timeline.innerHTML = chats.emptyState(state.messagesError, true);
        return;
    }
    if (!state.messages.length) {
        timeline.innerHTML = chats.emptyState(t('messages.emptyMessages'));
        return;
    }
    timeline.innerHTML = state.messages.map(renderMessage).join('');
    timeline.scrollTop = timeline.scrollHeight;
}

async function loadChatMessages(chatId) {
    const requestId = ++messagesRequestId;
    state.messagesLoading = !!chatId;
    state.messagesError = '';
    state.messages = [];
    renderComposer();
    renderMessages();
    if (!chatId) return;
    try {
        const params = new URLSearchParams({chatId});
        const messages = await api('/messages?' + params.toString());
        if (requestId !== messagesRequestId) return;
        state.messages = Array.isArray(messages) ? messages : [];
        state.messagesLoading = false;
        renderMessages();
    } catch (e) {
        if (requestId !== messagesRequestId) return;
        state.messagesLoading = false;
        state.messagesError = t('messages.loadMessagesFailed', {msg: e.message});
        renderMessages();
        toast(state.messagesError, 'error');
    }
}

async function resetChat() {
    if (!chats.id || state.sending || state.resetting) return;
    const chatId = chats.id;
    const chat = chats.current;
    const name = chat ? (chat.name || chat.chatId) : chatId;
    if (!await confirmAction(t('messages.resetConfirm', {name}))) return;
    state.resetting = true;
    renderComposer();
    try {
        await api('/messages?' + new URLSearchParams({chatId}), {method: 'DELETE'});
        toast(t('messages.resetDone'), 'ok');
        if (chatId === chats.id) {
            chats.id = null;
        }
        await loadMessages();
    } catch (e) {
        toast(t('messages.resetFailed', {msg: e.message}), 'error');
    } finally {
        state.resetting = false;
        renderComposer();
    }
}

async function sendMessage(event) {
    event.preventDefault();
    if (state.sending || !chats.id) return;
    const input = $('messages-input');
    const content = input.value.trim();
    if (!content) {
        input.focus();
        return;
    }
    const chatId = chats.id;
    state.sending = true;
    renderComposer();
    try {
        const result = await api('/messages', {
            method: 'POST',
            body: JSON.stringify({chatId, content})
        });
        const stored = result?.stored !== false;
        toast(t(stored ? 'messages.sent' : 'messages.sentNotStored'), stored ? 'ok' : 'error');
        input.value = '';
        resizeInput();
        if (chatId === chats.id) {
            await loadMessages();
        }
    } catch (e) {
        toast(t('messages.sendFailed', {msg: e.message}), 'error');
    } finally {
        state.sending = false;
        renderComposer();
        if (chatId === chats.id) {
            input.focus();
        }
    }
}

// ════ Attachments ═════════════

function attachmentCard(id) {
    return document.querySelector(`#message-attachments-list [data-attachment-id="${id}"]`);
}

function releaseAttachmentUrls() {
    attachmentState.urls.forEach(url => URL.revokeObjectURL(url));
    attachmentState.urls = [];
}

function resetAttachments() {
    invalidatePendingPreview();
    attachmentState.requestId++;
    attachmentState.messageId = null;
    attachmentState.items = [];
    releaseAttachmentUrls();
    $('message-attachments-list').innerHTML = '';
    $('message-attachments-subtitle').textContent = '';
    setStatus($('message-attachments-status'), '');
}

function markAttachmentPreview(item) {
    const card = attachmentCard(item.id);
    if (!card) return;
    const preview = card.querySelector('[data-role="preview"]');
    if (!preview) return;
    preview.textContent = '';
    const label = document.createElement('span');
    label.className = 'message-attachment__type';
    label.textContent = item.contentType || '-';
    preview.appendChild(label);
}

async function loadAttachmentPreview(item, requestId) {
    const messageId = attachmentState.messageId;
    if (!messageId) return;
    const card = attachmentCard(item.id);
    if (!card) return;
    try {
        const blob = await apiBlob('/messages/' + encodeURIComponent(messageId)
            + '/attachments/' + item.id + '/content');
        if (requestId !== attachmentState.requestId) return;
        const url = URL.createObjectURL(blob);
        const preview = card.querySelector('[data-role="preview"]');
        if (!preview) {
            URL.revokeObjectURL(url);
            return;
        }
        attachmentState.urls.push(url);
        preview.textContent = '';
        const image = document.createElement('img');
        image.className = 'message-attachment__image';
        image.alt = item.original || '';
        image.loading = 'lazy';
        image.src = url;
        image.addEventListener('error', () => {
            preview.textContent = '';
            const label = document.createElement('span');
            label.className = 'muted';
            label.textContent = t('messages.attachmentLoadFailed');
            preview.appendChild(label);
        }, {once: true});
        preview.appendChild(image);
    } catch {
        if (requestId !== attachmentState.requestId) return;
        const preview = card.querySelector('[data-role="preview"]');
        if (!preview) return;
        preview.textContent = '';
        const label = document.createElement('span');
        label.className = 'muted';
        label.textContent = t('messages.attachmentLoadFailed');
        preview.appendChild(label);
    }
}

function renderAttachments(requestId) {
    const list = $('message-attachments-list');
    const downloadLabel = escapeHtml(t('common.download'));
    list.innerHTML = attachmentState.items.map(item => `
        <figure class="message-attachment" data-attachment-id="${item.id}">
            <div class="message-attachment__preview" data-role="preview">
                <span class="muted">${escapeHtml(t('common.loading'))}</span>
            </div>
            <figcaption class="message-attachment__info">
                <span class="message-attachment__name"
                        title="${escapeHtml(item.original || '')}">${escapeHtml(item.original || '-')}</span>
                <span class="muted">${escapeHtml(formatBytes(item.size))} · ${
                    escapeHtml(item.contentType || '-')
                }</span>
                <span class="muted">${escapeHtml(formatTime(item.createdAt))}</span>
                <div class="message-attachment__actions">
                    <button type="button" class="small" data-action="preview-attachment"
                            data-id="${item.id}">${previewIcon}<span>${escapeHtml(t('files.preview'))}</span></button>
                    <button type="button" class="small" data-action="download-attachment"
                            data-id="${item.id}">${downloadIcon}<span>${downloadLabel}</span></button>
                </div>
            </figcaption>
        </figure>`).join('');
    attachmentState.items.forEach(item => {
        if ((item.contentType || '').toLowerCase().startsWith('image/')) {
            loadAttachmentPreview(item, requestId);
        } else {
            markAttachmentPreview(item);
        }
    });
}

async function openAttachments(message) {
    const requestId = ++attachmentState.requestId;
    attachmentState.messageId = message.id;
    attachmentState.items = [];
    releaseAttachmentUrls();
    const count = Number(message.attachmentCount) || 0;
    $('message-attachments-list').innerHTML = '';
    $('message-attachments-subtitle').textContent =
        t('messages.attachmentsSubtitle', {id: message.id, n: count});
    setStatus($('message-attachments-status'), t('messages.attachmentsLoading'));
    const dialog = $('message-attachments-dialog');
    if (!dialog.open) {
        dialog.showModal();
    }
    try {
        const items = await api('/messages/' + encodeURIComponent(message.id) + '/attachments');
        if (requestId !== attachmentState.requestId) return;
        attachmentState.items = Array.isArray(items) ? items : [];
        if (!attachmentState.items.length) {
            setStatus($('message-attachments-status'), t('messages.attachmentsEmpty'));
            return;
        }
        setStatus($('message-attachments-status'), '');
        renderAttachments(requestId);
    } catch (e) {
        if (requestId !== attachmentState.requestId) return;
        setStatus($('message-attachments-status'),
            t('messages.attachmentsLoadFailed', {msg: e.message}), 'error');
    }
}

async function downloadAttachment(messageId, item) {
    if (!messageId) return;
    try {
        const blob = await apiBlob('/messages/' + encodeURIComponent(messageId)
            + '/attachments/' + item.id + '/content');
        downloadBlob(blob, item.original || ('attachment-' + item.id));
    } catch (e) {
        toast(t('messages.attachmentDownloadFailed', {msg: e.message}), 'error');
    }
}

function openAttachmentPreview(item) {
    const messageId = attachmentState.messageId;
    if (!messageId) return;
    openPreview({
        title: item.original || ('attachment-' + item.id),
        contentType: item.contentType,
        load: () => apiBlob('/messages/' + encodeURIComponent(messageId)
            + '/attachments/' + item.id + '/content'),
        download: () => downloadAttachment(messageId, item)
    });
}

// ════ Auto refresh ════════════

function sameChatList(next, current) {
    if (next.length !== current.length) return false;
    for (let i = 0; i < next.length; i++) {
        const a = next[i];
        const b = current[i];
        if (a.chatId !== b.chatId || a.type !== b.type || a.name !== b.name
                || a.messages !== b.messages || a.lastAt !== b.lastAt) {
            return false;
        }
    }
    return true;
}

function sameMessageList(next, current) {
    if (next.length !== current.length) return false;
    return !next.length || next[next.length - 1].id === current[current.length - 1].id;
}

async function refreshSilently() {
    if (autoRefreshBusy || chats.loading || state.messagesLoading
            || state.sending || state.resetting) {
        return;
    }
    if (document.hidden || $('view-messages').hidden) return;
    autoRefreshBusy = true;
    // 自动刷新期间发生手动切换或重新加载时，丢弃这轮结果。
    const listRequestAtStart = chats.requestId;
    const messagesRequestAtStart = messagesRequestId;
    const chatId = chats.id;
    try {
        const response = await api('/messages/chats');
        if (listRequestAtStart !== chats.requestId || messagesRequestAtStart !== messagesRequestId
                || chats.id !== chatId || document.hidden || $('view-messages').hidden) {
            return;
        }
        const nextChats = Array.isArray(response) ? response : [];
        if (chats.error || !sameChatList(nextChats, chats.items)) {
            const chatList = $('messages-chat-list');
            const chatScroll = chatList.scrollTop;
            chats.replace(nextChats);
            chatList.scrollTop = chatScroll;
        }
        if (chats.id !== chatId) {
            await loadChatMessages(chats.id);
            return;
        }
        if (!chatId) return;
        const messages = await api('/messages?' + new URLSearchParams({chatId}).toString());
        if (listRequestAtStart !== chats.requestId || messagesRequestAtStart !== messagesRequestId
                || chats.id !== chatId || document.hidden || $('view-messages').hidden) {
            return;
        }
        const nextMessages = Array.isArray(messages) ? messages : [];
        if (!state.messagesError && sameMessageList(nextMessages, state.messages)) return;
        const timeline = $('messages-timeline');
        const scrollTop = timeline.scrollTop;
        const atBottom = timeline.scrollHeight - timeline.scrollTop - timeline.clientHeight < 8;
        state.messages = nextMessages;
        state.messagesError = '';
        renderMessages();
        if (!atBottom) {
            timeline.scrollTop = scrollTop;
        }
    } catch {
        // 保留当前内容，等待下一次定时刷新。
    } finally {
        autoRefreshBusy = false;
    }
}

function setAutoRefresh(enabled) {
    const toggle = $('messages-auto-refresh');
    toggle.checked = enabled;
    if (autoRefreshTimer) {
        clearInterval(autoRefreshTimer);
        autoRefreshTimer = 0;
    }
    if (enabled) {
        autoRefreshTimer = setInterval(refreshSilently, AUTO_REFRESH_MS);
        refreshSilently();
    }
    try {
        localStorage.setItem(AUTO_REFRESH_KEY, enabled ? '1' : '0');
    } catch {
        // 无法写入本地存储时，仅在当前页面保留状态。
    }
}

export function bind() {
    const compose = $('messages-compose');
    $('messages-send').insertAdjacentHTML('afterbegin', sendIcon);
    chats.bind();
    $('messages-reset').onclick = resetChat;

    const autoRefreshToggle = $('messages-auto-refresh');
    autoRefreshToggle.addEventListener('change',
        () => setAutoRefresh(autoRefreshToggle.checked));
    let autoRefreshSaved = false;
    try {
        autoRefreshSaved = localStorage.getItem(AUTO_REFRESH_KEY) === '1';
    } catch {
        autoRefreshSaved = false;
    }
    if (autoRefreshSaved) {
        setAutoRefresh(true);
    }
    compose.addEventListener('submit', sendMessage);
    $('messages-input').addEventListener('input', () => {
        resizeInput();
        renderComposer();
    });
    $('messages-input').addEventListener('keydown', event => {
        if (event.key === 'Enter' && !event.shiftKey && !event.isComposing) {
            event.preventDefault();
            if (!$('messages-send').disabled) {
                compose.requestSubmit();
            }
        }
    });
    $('messages-timeline').addEventListener('click', event => {
        const button = event.target.closest('button[data-action]');
        if (!button) return;
        if (button.dataset.action === 'attachments') {
            const message = state.messages.find(item => item.id === button.dataset.messageId);
            if (message) {
                openAttachments(message);
            }
        } else if (button.dataset.action === 'retry') {
            if (chats.id) {
                loadChatMessages(chats.id);
            }
        }
    });
    $('message-attachments-list').addEventListener('click', event => {
        const button = event.target.closest('button[data-action]');
        if (!button) return;
        const item = attachmentState.items.find(entry => entry.id === Number(button.dataset.id));
        if (!item) return;
        if (button.dataset.action === 'preview-attachment') {
            openAttachmentPreview(item);
        } else if (button.dataset.action === 'download-attachment') {
            downloadAttachment(attachmentState.messageId, item);
        }
    });
    $('message-attachments-dialog').addEventListener('close', resetAttachments);
}

export function onLocaleChange() {
    chats.render();
    renderComposer();
    renderMessages();
}
