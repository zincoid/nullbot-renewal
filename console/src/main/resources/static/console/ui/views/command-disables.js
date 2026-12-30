import {
    $, t, api, escapeHtml, formatTime, setStatus, emptyRow, confirmAction, toast
} from '../app-shared.js';

function renderTarget(rule) {
    return rule.userId === '*'
        ? `<span class="badge">${escapeHtml(t('cmdDisable.wholeGroup'))}</span>`
        : `<code>${escapeHtml(rule.userId)}</code>`;
}

function renderExpiry(rule) {
    return escapeHtml(rule.expiresAt ? formatTime(rule.expiresAt) : t('cmdDisable.permanent'));
}

function updateGroupTarget() {
    const specific = $('gcd-target').value === 'user';
    setStatus($('gcd-status'), '');
    $('gcd-user').hidden = !specific;
    if (specific) {
        $('gcd-user').focus();
    }
}

// 群聊和私聊各自维护弹窗状态，只有群聊需要指定禁用对象。
function createCommandPanel(scope) {
    const isGroup = scope === 'group';
    const prefix = isGroup ? 'gcd-' : 'ucd-';
    const field = name => $(prefix + name);
    let current = null;

    function open(id) {
        const base = isGroup ? '/groups/' : '/users/';
        const path = base + encodeURIComponent(id) + '/cmd-disables';
        current = {id, path, rules: []};
        if (isGroup) {
            $('gcd-target').value = '*';
            $('gcd-user').value = '';
            updateGroupTarget();
        }
        field('add').disabled = false;
        field('cmd').value = '';
        field('duration-unit').value = '';
        syncDurationInput();
        setStatus(field('status'), '');
        renderRules();
        loadRules(current);
    }

    function close() {
        current = null;
    }

    function syncDurationInput() {
        const amount = field('duration-value');
        amount.disabled = !field('duration-unit').value;
        if (amount.disabled) {
            amount.value = '';
        } else {
            amount.focus();
        }
    }

    function readDuration() {
        const unit = field('duration-unit').value;
        if (!unit) return '';
        const amount = field('duration-value').valueAsNumber;
        if (!Number.isSafeInteger(amount) || amount < 1) {
            setStatus(field('status'), t('cmdDisable.durationInvalid'), 'error');
            return null;
        }
        return amount + unit;
    }

    async function loadRules(account) {
        try {
            const rules = await api(account.path);
            if (current !== account) return;
            account.rules = rules;
            renderRules();
            setStatus(field('status'), '');
        } catch (e) {
            if (current !== account) return;
            setStatus(field('status'), t('cmdDisable.loadFailed', {msg: e.message}), 'error');
        }
    }

    function renderRules() {
        const body = field('body');
        if (!current.rules.length) {
            body.innerHTML = emptyRow(isGroup ? 4 : 3, t('cmdDisable.empty'));
            return;
        }
        const enable = escapeHtml(t('cmdDisable.enable'));
        body.innerHTML = current.rules.map(rule => `
            <tr data-id="${rule.id}">
                ${isGroup ? `<td>${renderTarget(rule)}</td>` : ''}
                <td><code>${escapeHtml(rule.cmd)}</code></td>
                <td>${renderExpiry(rule)}</td>
                <td class="actions">
                    <button class="small btn-toggle btn-enable" data-cmd-remove>${enable}</button>
                </td>
            </tr>`).join('');
    }

    async function addRule() {
        const account = current;
        if (!account) return;
        const specific = isGroup && $('gcd-target').value === 'user';
        const userId = specific ? $('gcd-user').value.trim() : '*';
        if (!userId) {
            setStatus(field('status'), t('cmdDisable.userRequired'), 'error');
            return;
        }
        if (specific && userId === '*') {
            setStatus(field('status'), t('cmdDisable.userWildcard'), 'error');
            return;
        }
        const cmd = field('cmd').value.trim();
        if (!cmd) {
            setStatus(field('status'), t('cmdDisable.cmdRequired'), 'error');
            return;
        }
        const duration = readDuration();
        if (duration === null) return;
        const button = field('add');
        button.disabled = true;
        try {
            const body = isGroup ? {userId, cmd, duration} : {cmd, duration};
            await api(account.path, {method: 'POST', body: JSON.stringify(body)});
            if (current !== account) return;
            field('cmd').value = '';
            toast(t('cmdDisable.added'), 'ok');
            await loadRules(account);
        } catch (e) {
            if (current !== account) return;
            setStatus(field('status'), t('cmdDisable.addFailed', {msg: e.message}), 'error');
        } finally {
            if (current === account) {
                button.disabled = false;
            }
        }
    }

    async function removeRule(button) {
        const account = current;
        if (!account) return;
        const id = Number(button.closest('tr').dataset.id);
        const rule = account.rules.find(item => item.id === id);
        if (!rule) return;
        const userId = isGroup ? rule.userId : account.id;
        const target = isGroup && userId === '*' ? t('cmdDisable.wholeGroup') : userId;
        if (!await confirmAction(t('cmdDisable.removeConfirm', {target, cmd: rule.cmd}))) return;
        if (current !== account) return;
        button.disabled = true;
        try {
            let url = account.path + '/' + encodeURIComponent(rule.cmd);
            if (isGroup) {
                url += '?' + new URLSearchParams({userId: rule.userId});
            }
            await api(url, {method: 'DELETE'});
            if (current !== account) return;
            toast(t('cmdDisable.removed'), 'ok');
            await loadRules(account);
        } catch (e) {
            if (current !== account) return;
            setStatus(field('status'), t('cmdDisable.removeFailed', {msg: e.message}), 'error');
            if (e.status === 404) {
                await loadRules(account);
            } else {
                button.disabled = false;
            }
        }
    }

    function bind() {
        if (isGroup) {
            $('gcd-target').addEventListener('change', updateGroupTarget);
        }
        field('duration-unit').addEventListener('change', syncDurationInput);
        field('add').onclick = addRule;
        field('cmd').addEventListener('keydown', event => {
            if (event.key === 'Enter') {
                event.preventDefault();
                addRule();
            }
        });
        field('body').addEventListener('click', event => {
            const button = event.target.closest('[data-cmd-remove]');
            if (button) {
                removeRule(button);
            }
        });
    }

    function onLocaleChange() {
        setStatus(field('status'), '');
        if (current && $(scope + '-dialog').open) {
            renderRules();
        }
    }

    return {bind, open, close, onLocaleChange};
}

export const groupCommands = createCommandPanel('group');
export const userCommands = createCommandPanel('user');
