import {
    $, t, api, escapeHtml, setStatus, emptyRow, confirmAction, toast, options
} from '../app-shared.js';

const ARG_PRESETS = {user: '{userId}', group: '{groupId}'};
const ARG_TYPES = [
    {value: 'text', labelKey: 'group.keywordArgText'},
    {value: 'user', labelKey: 'group.keywordArgUser'},
    {value: 'group', labelKey: 'group.keywordArgGroup'}
];

let currentGroup = null;
let editing = null;

export function open(groupId) {
    const path = '/groups/' + encodeURIComponent(groupId) + '/keywords';
    currentGroup = {path, rules: []};
    resetForm();
    renderKeywords();
    loadKeywords(currentGroup);
}

export function close() {
    currentGroup = null;
    resetForm();
}

async function loadKeywords(group) {
    try {
        const items = await api(group.path);
        if (currentGroup !== group) return;
        group.rules = items;
        renderKeywords();
        setStatus($('kw-status'), '');
    } catch (e) {
        if (currentGroup === group) {
            setStatus($('kw-status'), e.message, 'error');
        }
    }
}

function renderKeywords() {
    const {rules} = currentGroup;
    const body = $('kw-body');
    if (!rules.length) {
        body.innerHTML = emptyRow(6, t('group.keywordEmpty'));
        return;
    }
    body.innerHTML = rules.map(keywordRow).join('');
}

function keywordRow({id, keyword, cmd, args, enabled}) {
    const status = escapeHtml(t(enabled ? 'group.enabled' : 'group.disabled'));
    const toggle = escapeHtml(t(enabled ? 'group.disabled' : 'group.enabled'));
    const toggleClass = enabled ? 'btn-disable' : 'btn-enable';
    const edit = escapeHtml(t('common.edit'));
    const remove = escapeHtml(t('common.delete'));
    return `
        <tr data-id="${id}">
            <td>${id}</td>
            <td>${escapeHtml(keyword)}</td>
            <td><code>${escapeHtml(cmd)}</code></td>
            <td>${escapeHtml(args.join(' ')) || '<span class="muted">-</span>'}</td>
            <td><span class="badge${enabled ? '' : ' off'}">${status}</span></td>
            <td class="actions">
                <button class="small btn-edit" data-kw-action="edit" data-id="${id}">${edit}</button>
                <button class="small btn-toggle ${toggleClass}"
                        data-kw-action="toggle" data-id="${id}">${toggle}</button>
                <button class="small danger btn-delete" data-kw-action="delete" data-id="${id}">${remove}</button>
            </td>
        </tr>`;
}

function argType(value) {
    const text = String(value ?? '').trim();
    if (text === ARG_PRESETS.user) return 'user';
    if (text === ARG_PRESETS.group) return 'group';
    return 'text';
}

function argTypeOptions(selected) {
    return options(ARG_TYPES.map(item => ({value: item.value, label: t(item.labelKey)})), selected);
}

function createArgRow(value, type) {
    const preset = ARG_PRESETS[type] || '';
    const row = document.createElement('div');
    row.className = 'kw-arg-row';
    row.innerHTML = `
        <select class="kw-arg-type" aria-label="${escapeHtml(t('group.keywordArgType'))}">
            ${argTypeOptions(type)}
        </select>
        <input class="kw-arg-value" maxlength="255" value="${escapeHtml(value)}"
               ${preset ? 'disabled' : ''}
               placeholder="${escapeHtml(preset || t('group.keywordArgValue'))}"
               aria-label="${escapeHtml(t('group.keywordArgValue'))}">
        <div class="kw-arg-btns">
            <button type="button" class="small kw-arg-btn kw-arg-add"
                    title="${escapeHtml(t('group.keywordArgAdd'))}"
                    aria-label="${escapeHtml(t('group.keywordArgAdd'))}">+</button>
            <button type="button" class="small kw-arg-btn kw-arg-remove"
                    title="${escapeHtml(t('group.keywordArgRemove'))}"
                    aria-label="${escapeHtml(t('group.keywordArgRemove'))}">−</button>
        </div>`;
    return row;
}

function renderArgs(args) {
    const list = $('kw-args-list');
    list.innerHTML = '';
    const values = args.length ? args : [''];
    values.forEach(value => list.appendChild(createArgRow(value, argType(value))));
}

function applyArgType(row, type) {
    const select = row.querySelector('.kw-arg-type');
    const input = row.querySelector('.kw-arg-value');
    select.value = type;
    const preset = ARG_PRESETS[type];
    input.disabled = Boolean(preset);
    if (preset) {
        input.value = preset;
    } else if (Object.values(ARG_PRESETS).includes(input.value.trim())) {
        input.value = '';
    }
    input.placeholder = preset || t('group.keywordArgValue');
}

function addArgRow(after) {
    const row = createArgRow('', 'text');
    if (after) {
        after.after(row);
    } else {
        $('kw-args-list').appendChild(row);
    }
    row.querySelector('.kw-arg-value').focus();
}

function removeArgRow(row) {
    const list = $('kw-args-list');
    if (list.children.length <= 1) {
        applyArgType(row, 'text');
        const input = row.querySelector('.kw-arg-value');
        input.value = '';
        input.focus();
        return;
    }
    const index = Array.prototype.indexOf.call(list.children, row);
    row.remove();
    const next = list.children[Math.min(index, list.children.length - 1)];
    if (next) {
        next.querySelector('.kw-arg-value').focus();
    }
}

function collectArgs() {
    return Array.from(document.querySelectorAll('#kw-args-list .kw-arg-row'))
        .map(row => {
            const type = row.querySelector('.kw-arg-type').value;
            const value = row.querySelector('.kw-arg-value').value.trim();
            return value || ARG_PRESETS[type] || '';
        })
        .filter(value => value !== '');
}

function editKeyword(rule) {
    editing = rule;
    setStatus($('kw-status'), '');
    $('kw-keyword').value = rule.keyword;
    $('kw-cmd').value = rule.cmd;
    renderArgs(rule.args);
    $('kw-save').textContent = t('group.keywordSave');
    $('kw-cancel').hidden = false;
    $('kw-keyword').focus();
}

function resetForm() {
    editing = null;
    $('kw-keyword').value = '';
    $('kw-cmd').value = '';
    renderArgs([]);
    $('kw-save').textContent = t('group.keywordAdd');
    $('kw-cancel').hidden = true;
    setStatus($('kw-status'), '');
}

async function saveKeyword() {
    const group = currentGroup;
    if (!group) return;
    const rule = editing;
    const keyword = $('kw-keyword').value.trim();
    const cmd = $('kw-cmd').value.trim();
    if (!keyword || !cmd) {
        setStatus($('kw-status'), t('group.keywordRequired'), 'error');
        return;
    }
    const body = {
        keyword,
        cmd,
        args: collectArgs()
    };
    try {
        const url = rule ? group.path + '/' + rule.id : group.path;
        await api(url, {method: rule ? 'PUT' : 'POST', body: JSON.stringify(body)});
        if (currentGroup !== group) return;
        toast(t(rule ? 'group.keywordUpdated' : 'group.keywordAdded'), 'ok');
        if (editing === rule) {
            resetForm();
        }
        loadKeywords(group);
    } catch (e) {
        if (currentGroup === group && editing === rule) {
            const message = e.status === 409 ? t('group.keywordExists', {keyword}) : e.message;
            setStatus($('kw-status'), message, 'error');
        }
    }
}

async function toggleKeyword(rule) {
    const group = currentGroup;
    if (!group) return;
    const action = rule.enabled ? 'disable' : 'enable';
    try {
        await api(group.path + '/' + rule.id + '/' + action, {method: 'POST'});
        if (currentGroup === group) {
            loadKeywords(group);
        }
    } catch (e) {
        if (currentGroup === group) {
            setStatus($('kw-status'), e.message, 'error');
        }
    }
}

async function deleteKeyword(rule) {
    const group = currentGroup;
    if (!group) return;
    if (!await confirmAction(t('group.keywordDeleteConfirm', {keyword: rule.keyword}))) return;
    if (currentGroup !== group) return;
    try {
        await api(group.path + '/' + rule.id, {method: 'DELETE'});
        if (currentGroup !== group) return;
        if (editing && editing.id === rule.id) {
            resetForm();
        }
        toast(t('group.keywordDeleted'), 'ok');
        loadKeywords(group);
    } catch (e) {
        if (currentGroup === group) {
            setStatus($('kw-status'), e.message, 'error');
        }
    }
}

export function bind() {
    $('kw-save').onclick = saveKeyword;
    $('kw-cancel').onclick = resetForm;
    $('kw-args-list').addEventListener('click', event => {
        const add = event.target.closest('.kw-arg-add');
        if (add) {
            addArgRow(add.closest('.kw-arg-row'));
            return;
        }
        const remove = event.target.closest('.kw-arg-remove');
        if (remove) {
            removeArgRow(remove.closest('.kw-arg-row'));
        }
    });
    $('kw-args-list').addEventListener('change', event => {
        const select = event.target.closest('.kw-arg-type');
        if (select) {
            applyArgType(select.closest('.kw-arg-row'), select.value);
        }
    });
    $('kw-body').addEventListener('click', event => {
        const button = event.target.closest('button[data-kw-action]');
        if (!button) return;
        const rule = currentGroup?.rules.find(item => item.id === Number(button.dataset.id));
        if (!rule) return;
        if (button.dataset.kwAction === 'edit') {
            editKeyword(rule);
        } else if (button.dataset.kwAction === 'toggle') {
            toggleKeyword(rule);
        } else if (button.dataset.kwAction === 'delete') {
            deleteKeyword(rule);
        }
    });
}

export function onLocaleChange() {
    if (!currentGroup || !$('group-dialog').open) return;
    resetForm();
    renderKeywords();
}
