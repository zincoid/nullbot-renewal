import {
    $, t, api, escapeHtml, setStatus, emptyRow, renderPager,
    confirmAction, toast, PAGE_SIZE, accessOptions
} from '../app-shared.js';
import * as groupKeywords from './group-keywords.js';
import {groupCommands, userCommands} from './command-disables.js';

const userState = {page: 1, size: PAGE_SIZE, keyword: '', items: []};
const groupState = {page: 1, size: PAGE_SIZE, keyword: '', items: []};
let accountsTab = 'groups';
let currentGroup = null;
let currentUser = null;

function loadAccounts() {
    if (accountsTab === 'users') {
        loadUsers();
    } else {
        loadGroups();
    }
}

function showAccountsTab(tab) {
    accountsTab = tab;
    document.querySelectorAll('[data-tab]').forEach(button =>
        button.classList.toggle('active', button.dataset.tab === tab));
    $('tab-users').hidden = tab !== 'users';
    $('tab-groups').hidden = tab !== 'groups';
}

function switchAccountsTab(tab) {
    showAccountsTab(tab);
    loadAccounts();
}

async function loadUsers() {
    const params = new URLSearchParams({
        page: String(userState.page),
        size: String(userState.size)
    });
    if (userState.keyword) {
        params.set('keyword', userState.keyword);
    }
    try {
        const data = await api('/users?' + params.toString());
        userState.items = data.items;
        renderUsers(data);
    } catch (e) {
        $('users-body').innerHTML = emptyRow(6, t('common.loadError', {msg: e.message}));
        $('users-total').textContent = '';
        $('users-pager').innerHTML = '';
        toast(t('accounts.loadUsersFailed', {msg: e.message}), 'error');
    }
}

function renderUsers(data) {
    $('users-total').textContent = t('accounts.usersTotal', {n: data.total});
    const body = $('users-body');
    if (!data.items.length) {
        body.innerHTML = emptyRow(6, t('accounts.usersEmpty'));
    } else {
        body.innerHTML = data.items.map(user => `
            <tr data-id="${escapeHtml(user.id)}">
                <td><code title="${escapeHtml(user.id)}">${escapeHtml(user.id)}</code></td>
                <td><span class="name-text">${escapeHtml(user.name || '-')}</span></td>
                <td><select class="access-select">${accessOptions(user.access)}</select></td>
                <td class="flag-cell">
                    <div class="checks"><label><input type="checkbox" class="private-cmd-toggle"
                        aria-label="${escapeHtml(t('accounts.privateCmd'))}"
                        ${user.privateCmdEnabled ? 'checked' : ''}></label></div>
                </td>
                <td class="flag-cell">
                    <div class="checks"><label><input type="checkbox" class="private-ai-toggle"
                        aria-label="${escapeHtml(t('accounts.privateAiChat'))}"
                        ${user.privateAiChatEnabled ? 'checked' : ''}></label></div>
                </td>
                <td class="actions">
                    <button class="small primary btn-save" data-save-user>${escapeHtml(t('common.save'))}</button>
                    <button class="small danger btn-delete" data-delete-user>${escapeHtml(t('common.delete'))}</button>
                    <span class="actions-divider" aria-hidden="true"></span>
                    <button class="small btn-settings" data-user-settings>${escapeHtml(t('accounts.settings'))}</button>
                </td>
            </tr>`).join('');
    }
    renderPager($('users-pager'), data, page => {
        userState.page = page;
        loadUsers();
    }, size => {
        userState.size = size;
        userState.page = 1;
        loadUsers();
    });
}

async function loadGroups() {
    const params = new URLSearchParams({
        page: String(groupState.page),
        size: String(groupState.size)
    });
    if (groupState.keyword) {
        params.set('keyword', groupState.keyword);
    }
    try {
        const data = await api('/groups?' + params.toString());
        groupState.items = data.items;
        renderGroups(data);
    } catch (e) {
        $('groups-body').innerHTML = emptyRow(6, t('common.loadError', {msg: e.message}));
        $('groups-total').textContent = '';
        $('groups-pager').innerHTML = '';
        toast(t('accounts.loadGroupsFailed', {msg: e.message}), 'error');
    }
}

function renderGroups(data) {
    $('groups-total').textContent = t('accounts.groupsTotal', {n: data.total});
    const body = $('groups-body');
    if (!data.items.length) {
        body.innerHTML = emptyRow(6, t('accounts.groupsEmpty'));
    } else {
        body.innerHTML = data.items.map(group => `
            <tr data-id="${escapeHtml(group.id)}">
                <td><code title="${escapeHtml(group.id)}">${escapeHtml(group.id)}</code></td>
                <td><span class="name-text">${escapeHtml(group.name || '-')}</span></td>
                <td><select class="access-select">${accessOptions(group.access)}</select></td>
                <td class="flag-cell">
                    <div class="checks"><label><input type="checkbox" class="cmd-enabled-toggle"
                        aria-label="${escapeHtml(t('accounts.groupCmd'))}"
                        ${group.cmdEnabled ? 'checked' : ''}></label></div>
                </td>
                <td class="flag-cell">
                    <div class="checks"><label><input type="checkbox" class="ai-chat-toggle"
                        aria-label="${escapeHtml(t('accounts.groupAiChat'))}"
                        ${group.aiChatEnabled ? 'checked' : ''}></label></div>
                </td>
                <td class="actions">
                    <button class="small primary btn-save" data-save-group>${escapeHtml(t('common.save'))}</button>
                    <button class="small danger btn-delete" data-delete-group>${escapeHtml(t('common.delete'))}</button>
                    <span class="actions-divider" aria-hidden="true"></span>
                    <button class="small btn-settings"
                            data-group-settings>${escapeHtml(t('accounts.settings'))}</button>
                </td>
            </tr>`).join('');
    }
    renderPager($('groups-pager'), data, page => {
        groupState.page = page;
        loadGroups();
    }, size => {
        groupState.size = size;
        groupState.page = 1;
        loadGroups();
    });
}

async function saveUser(button) {
    const row = button.closest('tr');
    const id = row.dataset.id;
    const access = Number(row.querySelector('.access-select').value);
    const privateCmdEnabled = row.querySelector('.private-cmd-toggle').checked;
    const privateAiChatEnabled = row.querySelector('.private-ai-toggle').checked;
    button.disabled = true;
    try {
        await api('/users/' + encodeURIComponent(id), {
            method: 'PUT',
            body: JSON.stringify({access, privateCmdEnabled, privateAiChatEnabled})
        });
        toast(t('accounts.userSaved'), 'ok');
    } catch (e) {
        toast(t('accounts.saveFailed', {msg: e.message}), 'error');
    } finally {
        button.disabled = false;
    }
}

async function saveGroup(button) {
    const row = button.closest('tr');
    const id = row.dataset.id;
    const access = Number(row.querySelector('.access-select').value);
    const cmdEnabled = row.querySelector('.cmd-enabled-toggle').checked;
    const aiChatEnabled = row.querySelector('.ai-chat-toggle').checked;
    button.disabled = true;
    try {
        await api('/groups/' + encodeURIComponent(id), {
            method: 'PUT',
            body: JSON.stringify({access, cmdEnabled, aiChatEnabled})
        });
        toast(t('accounts.groupSaved'), 'ok');
    } catch (e) {
        toast(t('accounts.saveFailed', {msg: e.message}), 'error');
    } finally {
        button.disabled = false;
    }
}

async function deleteUser(button) {
    const id = button.closest('tr').dataset.id;
    const user = userState.items.find(item => item.id === id);
    const name = user?.name || id;
    if (!await confirmAction(t('accounts.userDeleteConfirm', {name}))) return;
    button.disabled = true;
    try {
        await api('/users/' + encodeURIComponent(id), {method: 'DELETE'});
        toast(t('accounts.userDeleted'), 'ok');
        if (userState.page > 1 && userState.items.length === 1) {
            userState.page--;
        }
        loadUsers();
    } catch (e) {
        toast(t('accounts.deleteFailed', {msg: e.message}), 'error');
        button.disabled = false;
    }
}

async function deleteGroup(button) {
    const id = button.closest('tr').dataset.id;
    const group = groupState.items.find(item => item.id === id);
    const name = group?.name || id;
    if (!await confirmAction(t('accounts.groupDeleteConfirm', {name}))) return;
    button.disabled = true;
    try {
        await api('/groups/' + encodeURIComponent(id), {method: 'DELETE'});
        toast(t('accounts.groupDeleted'), 'ok');
        if (groupState.page > 1 && groupState.items.length === 1) {
            groupState.page--;
        }
        loadGroups();
    } catch (e) {
        toast(t('accounts.deleteFailed', {msg: e.message}), 'error');
        button.disabled = false;
    }
}

function beginSettings(type, id) {
    const form = $(type + '-setting-form');
    form.reset();
    const account = {id, form, path: '/' + type + 's/' + encodeURIComponent(id) + '/setting'};
    setSettingsEnabled(account, false);
    return account;
}

function setSettingsEnabled(account, enabled) {
    account.enabled = enabled;
    for (const field of account.form.elements) {
        field.disabled = !enabled;
    }
}

function openUserDialog(user) {
    currentUser = beginSettings('user', user.id);
    $('user-dialog-subtitle').textContent = user.name ? user.name + ' · ' + user.id : user.id;
    setStatus($('us-status'), '');
    switchUserTab('setting');
    $('user-dialog').showModal();
    loadUserSetting(currentUser);
    userCommands.open(user.id);
}

async function loadUserSetting(user) {
    try {
        const setting = await api(user.path);
        if (currentUser !== user) return;
        $('us-effort').value = String(setting.privateAiEffort);
        $('us-guard').checked = setting.privateAiInjectionGuardEnabled;
        $('us-episodic-memory').checked = setting.privateAiEpisodicMemoryEnabled;
        $('us-semantic-memory').checked = setting.privateAiSemanticMemoryEnabled;
        $('us-prompt').value = setting.privateAiPrompt || '';
        setSettingsEnabled(user, true);
        setStatus($('us-status'), '');
    } catch (e) {
        if (currentUser !== user) return;
        setStatus($('us-status'), e.message, 'error');
    }
}

async function saveUserSetting(event) {
    event.preventDefault();
    const user = currentUser;
    if (!user?.enabled) return;
    setStatus($('us-status'), t('accounts.saving'));
    setSettingsEnabled(user, false);
    try {
        await api(user.path, {
            method: 'PUT',
            body: JSON.stringify({
                privateAiEffort: Number($('us-effort').value),
                privateAiPrompt: $('us-prompt').value,
                privateAiInjectionGuardEnabled: $('us-guard').checked,
                privateAiEpisodicMemoryEnabled: $('us-episodic-memory').checked,
                privateAiSemanticMemoryEnabled: $('us-semantic-memory').checked
            })
        });
        if (currentUser !== user) return;
        $('user-dialog').close();
        toast(t('accounts.userSettingSaved'), 'ok');
    } catch (e) {
        if (currentUser !== user) return;
        setSettingsEnabled(user, true);
        setStatus($('us-status'), e.message, 'error');
    }
}

function openGroupDialog(group) {
    currentGroup = beginSettings('group', group.id);
    $('group-dialog-title').textContent = group.name || group.id;
    $('group-dialog-subtitle').textContent = t('group.id', {id: group.id});
    setStatus($('gs-status'), '');
    switchGroupTab('setting');
    $('group-dialog').showModal();
    loadGroupSetting(currentGroup);
    groupKeywords.open(group.id);
    groupCommands.open(group.id);
}

function switchGroupTab(tab) {
    document.querySelectorAll('[data-group-tab]').forEach(button =>
        button.classList.toggle('active', button.dataset.groupTab === tab));
    $('group-tab-setting').hidden = tab !== 'setting';
    $('group-tab-keywords').hidden = tab !== 'keywords';
    $('group-tab-commands').hidden = tab !== 'commands';
}

function switchUserTab(tab) {
    document.querySelectorAll('[data-user-tab]').forEach(button =>
        button.classList.toggle('active', button.dataset.userTab === tab));
    $('user-tab-setting').hidden = tab !== 'setting';
    $('user-tab-commands').hidden = tab !== 'commands';
}

async function loadGroupSetting(group) {
    try {
        const setting = await api(group.path);
        if (currentGroup !== group) return;
        $('gs-language').value = String(setting.language);
        $('gs-join-notice').checked = setting.joinNoticeEnabled;
        $('gs-leave-notice').checked = setting.leaveNoticeEnabled;
        $('gs-anti-recall').checked = setting.antiRecallEnabled;
        $('gs-effort').value = String(setting.aiEffort);
        $('gs-scope').value = String(setting.limitScope);
        $('gs-capacity').value = setting.limitCapacity;
        $('gs-refill').value = setting.limitRefill;
        $('gs-interval').value = setting.limitInterval;
        $('gs-chat-frequency').value = setting.aiChatFrequency;
        $('gs-limit-enabled').checked = setting.limitEnabled;
        $('gs-auto-chat').checked = setting.aiAutoChatEnabled;
        $('gs-guard').checked = setting.aiInjectionGuardEnabled;
        $('gs-episodic-memory').checked = setting.aiEpisodicMemoryEnabled;
        $('gs-semantic-memory').checked = setting.aiSemanticMemoryEnabled;
        $('gs-prompt').value = setting.aiPrompt || '';
        setSettingsEnabled(group, true);
        setStatus($('gs-status'), '');
    } catch (e) {
        if (currentGroup !== group) return;
        setStatus($('gs-status'), e.message, 'error');
    }
}

async function saveGroupSetting(event) {
    event.preventDefault();
    const group = currentGroup;
    if (!group?.enabled) return;
    const capacity = Number($('gs-capacity').value);
    const refill = Number($('gs-refill').value);
    const interval = Number($('gs-interval').value);
    const frequencyText = $('gs-chat-frequency').value.trim();
    const frequency = Number(frequencyText);
    if (!Number.isInteger(capacity) || capacity < 1
        || !Number.isInteger(refill) || refill < 1
        || !Number.isInteger(interval) || interval < 1) {
        setStatus($('gs-status'), t('group.positiveInts'), 'error');
        return;
    }
    if (!frequencyText || !Number.isFinite(frequency) || frequency < 0 || frequency > 1) {
        setStatus($('gs-status'), t('group.frequencyRange'), 'error');
        return;
    }
    setStatus($('gs-status'), t('group.saving'));
    setSettingsEnabled(group, false);
    try {
        await api(group.path, {
            method: 'PUT',
            body: JSON.stringify({
                language: Number($('gs-language').value),
                joinNoticeEnabled: $('gs-join-notice').checked,
                leaveNoticeEnabled: $('gs-leave-notice').checked,
                antiRecallEnabled: $('gs-anti-recall').checked,
                aiEffort: Number($('gs-effort').value),
                limitScope: Number($('gs-scope').value),
                limitCapacity: capacity,
                limitRefill: refill,
                limitInterval: interval,
                limitEnabled: $('gs-limit-enabled').checked,
                aiInjectionGuardEnabled: $('gs-guard').checked,
                aiAutoChatEnabled: $('gs-auto-chat').checked,
                aiEpisodicMemoryEnabled: $('gs-episodic-memory').checked,
                aiSemanticMemoryEnabled: $('gs-semantic-memory').checked,
                aiChatFrequency: frequency,
                aiPrompt: $('gs-prompt').value
            })
        });
        if (currentGroup !== group) return;
        toast(t('group.saved'), 'ok');
        loadGroupSetting(group);
    } catch (e) {
        if (currentGroup !== group) return;
        setSettingsEnabled(group, true);
        setStatus($('gs-status'), e.message, 'error');
    }
}

export function bind() {
    $('accounts-refresh').onclick = loadAccounts;
    document.querySelectorAll('[data-tab]').forEach(button =>
        button.addEventListener('click', () => switchAccountsTab(button.dataset.tab)));
    $('user-search').onclick = () => {
        userState.keyword = $('user-keyword').value.trim();
        userState.page = 1;
        loadUsers();
    };
    $('user-reset').onclick = () => {
        userState.keyword = '';
        userState.page = 1;
        $('user-keyword').value = '';
        loadUsers();
    };
    $('user-keyword').addEventListener('keydown', event => {
        if (event.key === 'Enter') {
            $('user-search').click();
        }
    });
    $('group-search').onclick = () => {
        groupState.keyword = $('group-keyword').value.trim();
        groupState.page = 1;
        loadGroups();
    };
    $('group-reset').onclick = () => {
        groupState.keyword = '';
        groupState.page = 1;
        $('group-keyword').value = '';
        loadGroups();
    };
    $('group-keyword').addEventListener('keydown', event => {
        if (event.key === 'Enter') {
            $('group-search').click();
        }
    });

    $('users-body').addEventListener('click', event => {
        const save = event.target.closest('[data-save-user]');
        if (save) {
            saveUser(save);
            return;
        }
        const settings = event.target.closest('[data-user-settings]');
        if (settings) {
            const row = settings.closest('tr');
            const user = userState.items.find(item => item.id === row.dataset.id);
            if (user) {
                openUserDialog(user);
            }
            return;
        }
        const deleteButton = event.target.closest('[data-delete-user]');
        if (deleteButton) {
            deleteUser(deleteButton);
        }
    });
    $('groups-body').addEventListener('click', event => {
        const save = event.target.closest('[data-save-group]');
        if (save) {
            saveGroup(save);
            return;
        }
        const settings = event.target.closest('[data-group-settings]');
        if (settings) {
            const row = settings.closest('tr');
            const group = groupState.items.find(item => item.id === row.dataset.id);
            if (group) {
                openGroupDialog(group);
            }
            return;
        }
        const deleteButton = event.target.closest('[data-delete-group]');
        if (deleteButton) {
            deleteGroup(deleteButton);
        }
    });

    document.querySelectorAll('[data-group-tab]').forEach(button =>
        button.addEventListener('click', () => switchGroupTab(button.dataset.groupTab)));
    document.querySelectorAll('[data-user-tab]').forEach(button =>
        button.addEventListener('click', () => switchUserTab(button.dataset.userTab)));
    $('group-setting-form').addEventListener('submit', saveGroupSetting);
    $('user-setting-form').addEventListener('submit', saveUserSetting);

    groupKeywords.bind();
    groupCommands.bind();
    userCommands.bind();

    $('user-dialog').addEventListener('close', () => {
        if ($('user-dialog').open) return;
        currentUser = null;
        userCommands.close();
    });
    $('group-dialog').addEventListener('close', () => {
        if ($('group-dialog').open) return;
        currentGroup = null;
        groupKeywords.close();
        groupCommands.close();
    });
}

export function onLocaleChange() {
    setStatus($('gs-status'), '');
    if (currentGroup && $('group-dialog').open) {
        $('group-dialog-subtitle').textContent = t('group.id', {id: currentGroup.id});
    }
    groupKeywords.onLocaleChange();
    groupCommands.onLocaleChange();
    userCommands.onLocaleChange();
}

export {loadAccounts, showAccountsTab};
