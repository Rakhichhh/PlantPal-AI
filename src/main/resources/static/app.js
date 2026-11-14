const $ = (selector) => document.querySelector(selector);
const $$ = (selector) => document.querySelectorAll(selector);

const grid = $('#plantsGrid'), tasksEl = $('#taskList'), form = $('#plantForm'), dialog = $('#editor');
let plants = [], tasks = [], editingId = null;

const PAGE_META = {
    garden: {
        title: 'Your indoor herbarium.',
        subtitle: 'Catalog species, scan leaves with Gemini, and keep watering schedules honest.'
    },
    care: {
        title: 'Care and strategy.',
        subtitle: 'Complete scheduled checkups, adjust watering cadence, and review observer logs.'
    },
    analytics: {
        title: 'Greenhouse analytics.',
        subtitle: 'Track task completion rates, overdue checkups, and room light distribution.'
    },
    guide: {
        title: 'Botanical care almanac.',
        subtitle: 'Reference light zones, moisture rules, and your shelf cadence index.'
    }
};

function switchPage(pageName) {
    const target = PAGE_META[pageName] ? pageName : 'garden';
    $$('.page-view').forEach(view => {
        view.classList.toggle('active', view.id === `page-${target}`);
    });
    $$('[data-page-link]').forEach(link => {
        if (link.classList.contains('nav')) {
            link.classList.toggle('active', link.dataset.pageLink === target);
        }
    });
    $('#pageHeading').textContent = PAGE_META[target].title;
    $('#pageSubtitle').textContent = PAGE_META[target].subtitle;
    if (window.location.hash !== `#${target}`) {
        history.replaceState(null, '', `#${target}`);
    }
    window.scrollTo({top: 0, behavior: 'smooth'});
}

function initNavigation() {
    $$('[data-page-link]').forEach(el => {
        el.addEventListener('click', (e) => {
            e.preventDefault();
            switchPage(el.dataset.pageLink);
        });
    });
    const initialHash = window.location.hash.replace('#', '');
    if (PAGE_META[initialHash]) {
        switchPage(initialHash);
    }
    window.addEventListener('hashchange', () => {
        const hash = window.location.hash.replace('#', '');
        if (PAGE_META[hash]) switchPage(hash);
    });
}

async function api(path, options = {}) {
    const response = await fetch('/api' + path, {
        ...options,
        headers: {'Content-Type': 'application/json', ...options.headers}
    });
    if (response.status === 204) return null;
    const data = await response.json().catch(() => ({}));
    if (!response.ok) throw new Error(data.error || `Request failed (${response.status})`);
    return data;
}

function notify(message) {
    const el = $('#toast');
    el.textContent = message;
    el.style.display = 'block';
    clearTimeout(notify.timer);
    notify.timer = setTimeout(() => el.style.display = 'none', 3200);
}

function text(tag, value, className) {
    const element = document.createElement(tag);
    element.textContent = value ?? '';
    if (className) element.className = className;
    return element;
}

function createLeafSvg() {
    const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
    svg.setAttribute('width', '44');
    svg.setAttribute('height', '44');
    svg.setAttribute('viewBox', '0 0 24 24');
    svg.setAttribute('fill', 'none');
    svg.setAttribute('stroke', 'currentColor');
    svg.setAttribute('stroke-width', '1.6');
    svg.innerHTML = '<path d="M11 20A7 7 0 0 1 9.8 6.1C15.5 5 17 4.48 19 2c1 2 2 4.18 2 8 0 5.5-4.78 10-10 10Z"/><path d="M2 21c0-3 1.85-5.36 5.08-6C9.5 14.52 12 13 13 12"/>';
    return svg;
}

function photoIsSafe(url) {
    if (/^\/api\/plant-photos\/[a-f0-9-]{36}\.(jpg|png)$/i.test(url)) return true;
    try {
        const u = new URL(url);
        return ['https:', 'http:'].includes(u.protocol);
    } catch {
        return false;
    }
}

function createCard(plant) {
    const card = text('article', '', 'plant-card');
    const visual = text('div', '', 'plant-visual');
    visual.append(createLeafSvg());

    if (plant.photoUrl && photoIsSafe(plant.photoUrl)) {
        const img = document.createElement('img');
        img.src = plant.photoUrl;
        img.alt = plant.nickname;
        img.onerror = () => {
            visual.replaceChildren(createLeafSvg());
        };
        visual.replaceChildren(img);
    }
    card.append(visual);

    const info = text('div', '', 'plant-info');
    info.append(
        text('h3', plant.nickname),
        text('p', `${plant.species} · ${plant.room}`, 'plant-meta')
    );

    if (plant.notes) {
        info.append(text('p', plant.notes, 'plant-note-preview'));
    }

    const pills = text('div', '', 'pill-row');
    pills.append(
        text('span', `${plant.lightLevel.toLowerCase()} light`, 'pill'),
        text('span', `Every ${plant.wateringIntervalDays ?? 7}d`, 'pill interval')
    );
    info.append(pills);

    const actions = text('div', '', 'card-actions');
    const edit = text('button', 'Edit');
    edit.type = 'button';
    edit.onclick = () => openEditor(plant);

    const remove = text('button', 'Delete', 'danger');
    remove.type = 'button';
    remove.onclick = () => deletePlant(plant.id);

    actions.append(edit, remove);
    info.append(actions);
    card.append(info);
    return card;
}

function renderDerivedInsights() {
    const activeTasks = tasks.filter(t => !t.completed);
    $('#navPlantCount').textContent = plants.length;
    $('#navTaskCount').textContent = activeTasks.length;
    $('#pulsePending').textContent = activeTasks.length;

    if (plants.length) {
        const avgDays = Math.round(
            plants.reduce((sum, p) => sum + (Number(p.wateringIntervalDays) || 7), 0) / plants.length
        );
        $('#pulseAvgDays').textContent = `${avgDays} days`;

        const lightCounts = {};
        plants.forEach(p => {
            const key = p.lightLevel || 'INDIRECT';
            lightCounts[key] = (lightCounts[key] || 0) + 1;
        });
        const topLight = Object.entries(lightCounts).sort((a, b) => b[1] - a[1])[0][0];
        $('#pulseTopLight').textContent = topLight.charAt(0) + topLight.slice(1).toLowerCase();
    } else {
        $('#pulseAvgDays').textContent = '—';
        $('#pulseTopLight').textContent = '—';
    }

    // Populate Analytics Visual Bars
    const lightEl = $('#lightBreakdown');
    const roomEl = $('#roomBreakdown');
    if (lightEl && roomEl) {
        if (!plants.length) {
            lightEl.replaceChildren(text('div', 'Add plants to see light distribution.', 'empty'));
            roomEl.replaceChildren(text('div', 'Add plants to see room breakdown.', 'empty'));
        } else {
            const lights = ['BRIGHT', 'INDIRECT', 'LOW'];
            lightEl.replaceChildren(...lights.map(level => {
                const count = plants.filter(p => p.lightLevel === level).length;
                const pct = Math.round((count / plants.length) * 100);
                const row = text('div', '', 'bar-row');
                const label = text('div', '', 'bar-label');
                label.append(text('span', level.charAt(0) + level.slice(1).toLowerCase() + ' light'), text('span', `${count} (${pct}%)`));
                const track = text('div', '', 'bar-track');
                const fill = text('div', '', 'bar-fill');
                fill.style.width = `${pct}%`;
                track.append(fill);
                row.append(label, track);
                return row;
            }));

            const roomMap = {};
            plants.forEach(p => {
                const r = (p.room || 'Unassigned').trim();
                roomMap[r] = (roomMap[r] || 0) + 1;
            });
            roomEl.replaceChildren(...Object.entries(roomMap).map(([roomName, count]) => {
                const pct = Math.round((count / plants.length) * 100);
                const row = text('div', '', 'bar-row');
                const label = text('div', '', 'bar-label');
                label.append(text('span', roomName), text('span', `${count} plant${count === 1 ? '' : 's'}`));
                const track = text('div', '', 'bar-track');
                const fill = text('div', '', 'bar-fill tomato');
                fill.style.width = `${pct}%`;
                track.append(fill);
                row.append(label, track);
                return row;
            }));
        }
    }

    // Populate Almanac Roster
    const rosterEl = $('#guideRoster');
    if (rosterEl) {
        if (!plants.length) {
            rosterEl.replaceChildren(text('div', 'No plants cataloged yet. Your registered specimens will appear here.', 'empty'));
        } else {
            rosterEl.replaceChildren(...plants.map(p => {
                const row = text('div', '', 'roster-row');
                const left = text('div');
                left.append(
                    text('strong', p.nickname),
                    text('small', `${p.species} · ${p.room}`)
                );
                const badge = text('span', `${p.lightLevel} · ${p.wateringIntervalDays}d`, 'pill');
                row.append(left, badge);
                return row;
            }));
        }
    }
}

function render() {
    const query = $('#search').value.trim().toLowerCase();
    const filtered = plants.filter(p => [p.nickname, p.species, p.room].some(v => v.toLowerCase().includes(query)));
    grid.replaceChildren(...filtered.map(createCard));
    if (!filtered.length) grid.append(text('div', 'No plants found. Add one to get started!', 'empty'));
    $('#count').textContent = plants.length;

    const todayStr = new Date().toISOString().slice(0, 10);
    const activeTasks = tasks.filter(t => !t.completed);
    tasksEl.replaceChildren(...activeTasks.map(t => {
        const item = text('div', '', 'task');
        const checkbox = document.createElement('input');
        checkbox.type = 'checkbox';
        checkbox.checked = t.completed;
        checkbox.setAttribute('aria-label', `Complete ${t.title}`);
        checkbox.onchange = async () => {
            checkbox.disabled = true;
            try {
                if (checkbox.checked) {
                    await api(`/workflows/tasks/${t.id}/complete`, {method: 'PATCH'});
                } else {
                    await api(`/tasks/${t.id}/completion`, {
                        method: 'PATCH',
                        body: JSON.stringify({completed: false})
                    });
                }
                await load();
                notify('Care task updated');
            } catch (e) {
                checkbox.checked = !checkbox.checked;
                checkbox.disabled = false;
                notify(e.message);
            }
        };
        const plant = plants.find(p => p.id === t.plantId);
        const info = text('div', '', 'info');
        info.append(text('b', t.title), text('small', plant ? `${plant.nickname} · ${plant.room}` : 'Plant'));

        const isOverdue = t.dueDate && t.dueDate < todayStr;
        const dateBadge = text('span', t.dueDate, 'date' + (isOverdue ? ' overdue' : ''));
        item.append(checkbox, info, dateBadge);
        return item;
    }));
    if (!activeTasks.length) tasksEl.append(text('div', 'All caught up — no pending care tasks.', 'empty'));

    const selector = $('#planningPlant');
    const selected = selector.value;
    selector.replaceChildren(...plants.map(p => {
        let o = document.createElement('option');
        o.value = p.id;
        o.textContent = p.nickname;
        return o;
    }));
    if (plants.some(p => String(p.id) === selected)) selector.value = selected;
    if (selector.value) loadSettings().catch(e => notify(e.message));

    renderDerivedInsights();
}

async function load() {
    try {
        [plants, tasks] = await Promise.all([api('/plants'), api('/tasks')]);
        render();
        await loadNotifications().catch(e => console.warn(e));
        await loadAnalytics().catch(e => console.warn(e));
    } catch (e) {
        notify('Could not load data: ' + e.message);
    }
}

function openEditor(plant = null) {
    editingId = plant?.id ?? null;
    form.reset();
    $('#formError').textContent = '';
    $('#formTitle').textContent = plant ? 'Edit plant' : 'Add a new plant';
    if (plant) {
        for (const key of ['nickname', 'species', 'room', 'lightLevel', 'wateringIntervalDays', 'notes', 'photoUrl']) {
            form.elements[key].value = plant[key] ?? '';
        }
    }
    dialog.showModal();
}

async function deletePlant(id) {
    if (!confirm('Delete this plant and its care tasks?')) return;
    try {
        await api(`/plants/${id}`, {method: 'DELETE'});
        await load();
        notify('Plant deleted');
    } catch (e) {
        notify(e.message);
    }
}

form.addEventListener('submit', async event => {
    event.preventDefault();
    $('#formError').textContent = '';
    const values = Object.fromEntries(new FormData(form).entries());
    values.wateringIntervalDays = Number(values.wateringIntervalDays);
    if (values.photoUrl && !photoIsSafe(values.photoUrl)) {
        $('#formError').textContent = 'Photo URL must start with https:// or http://';
        return;
    }
    $('#saveBtn').disabled = true;
    try {
        await api(editingId ? `/plants/${editingId}` : '/workflows/plants', {
            method: editingId ? 'PUT' : 'POST',
            body: JSON.stringify(values)
        });
        dialog.close();
        await load();
        notify(editingId ? 'Plant updated' : 'Plant added with care tasks');
    } catch (e) {
        $('#formError').textContent = e.message;
    } finally {
        $('#saveBtn').disabled = false;
    }
});

$('#addBtn').onclick = () => openEditor();
$('#closeBtn').onclick = () => dialog.close();
$('#cancelBtn').onclick = () => dialog.close();
$('#search').oninput = render;

$('#plantPhoto').addEventListener('change', (e) => {
    const file = e.target.files[0];
    $('#fileNameLabel').textContent = file ? file.name : 'Choose JPG or PNG photo…';
});

// Live Strategy selection and Observer-generated events.
async function loadSettings() {
    const id = $('#planningPlant').value;
    if (!id) return;
    const settings = await api(`/plants/${id}/care-settings`);
    $('#careMode').value = settings.mode;
}

async function loadNotifications() {
    const entries = await api('/notifications');
    const unread = entries.filter(n => !n.read);
    const list = $('#notificationList');

    list.replaceChildren(...unread.map(n => {
        const row = text('div', '', 'task');
        const plant = plants.find(p => p.id === n.plantId);
        const info = text('div', '', 'info');
        info.append(
            text('b', n.message),
            text('small', `${plant?.nickname ?? 'Plant'} · ${new Date(n.createdAt).toLocaleString()}`)
        );

        const btn = text('button', 'Mark read', 'secondary sm-btn');
        btn.type = 'button';
        btn.onclick = async () => {
            btn.disabled = true;
            try {
                await api(`/notifications/${n.id}/read`, {method: 'PATCH'});
                await loadNotifications();
                if ($('#historyDialog').open) {
                    await openNotificationHistory();
                }
                notify('Moved to full notification log');
            } catch (e) {
                btn.disabled = false;
                notify(e.message);
            }
        };

        row.append(info, btn);
        return row;
    }));

    if (!unread.length) {
        list.append(text('div', 'All caught up — no unread notifications.', 'empty'));
    }
}

$('#planningPlant').onchange = () => loadSettings().catch(e => notify(e.message));
$('#applyMode').onclick = async () => {
    const id = $('#planningPlant').value;
    if (!id) return notify('Add a plant first');
    try {
        await api(`/workflows/plants/${id}/care-mode`, {
            method: 'PUT',
            body: JSON.stringify({mode: $('#careMode').value})
        });
        $('#planningStatus').textContent = 'Schedule recalculated. New event notification created.';
        await load();
        await loadNotifications();
        notify('Care strategy applied');
    } catch (e) {
        notify(e.message);
    }
};

$('#refreshAnalytics').onclick = () => loadAnalytics().catch(e => notify(e.message));

async function loadAnalytics() {
    try {
        const r = await api('/workflows/summary');
        if (!r) return;

        $('#statPlants').textContent = r.plants ?? r.totalPlants ?? 0;
        $('#statTasks').textContent = r.tasks ?? r.totalTasks ?? 0;
        $('#statCompleted').textContent = r.completedTasks ?? 0;
        $('#statOverdue').textContent = r.overdueTasks ?? 0;
        $('#statPercent').textContent = (r.completionRatePercent ?? r.completionRate ?? 0) + '%';
    } catch (e) {
        console.warn('Could not load analytics:', e);
    }
}

$('#refreshNotifications').onclick = () => loadNotifications().catch(e => notify(e.message));

// Multipart upload -> Spring controller -> GeminiPlantAdapter -> suggested Plant data.
$('#scanBtn').onclick = async () => {
    const file = $('#plantPhoto').files[0], output = $('#scanOutput');
    if (!file) return notify('Choose a JPG or PNG photo');
    if (file.size > 5 * 1024 * 1024) return notify('Photo exceeds 5 MB');
    if (!['image/jpeg', 'image/png'].includes(file.type)) return notify('Only JPG/PNG supported');
    $('#scanBtn').disabled = true;
    output.textContent = 'Analyzing specimen with Gemini…';
    try {
        const body = new FormData();
        body.append('photo', file);
        const res = await fetch('/api/plants/analyze', {method: 'POST', body});
        const data = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(data.error || data.detail || data.message || `AI request failed (${res.status})`);
        const a = data.analysis;
        output.replaceChildren();
        const description = text('div', `${a.commonName} · ${a.scientificName} · ${a.identificationStatus}`, 'ai-result');
        const notes = text('p', a.careSummary || 'No additional notes');
        const action = text('button', 'Review and add plant', 'primary');
        action.onclick = () => {
            openEditor();
            form.elements.nickname.value = a.commonName;
            form.elements.species.value = a.scientificName;
            form.elements.lightLevel.value = a.lightLevel;
            form.elements.wateringIntervalDays.value = a.soilCheckDays;
            form.elements.notes.value = a.careSummary;
            form.elements.photoUrl.value = data.photoUrl;
            notify('Check the AI suggestion and fill in a room before saving');
        };
        output.append(description, notes, action);
    } catch (error) {
        output.textContent = 'AI could not analyze this photo: ' + error.message + ' Manual plant creation is still available.';
    } finally {
        $('#scanBtn').disabled = false;
    }
};

// Open modal showing complete notification history
// Open modal showing read notifications with delete controls
async function openNotificationHistory() {
    try {
        const entries = await api('/notifications');
        const archived = entries.filter(n => n.read);
        const list = $('#historyNotificationList');

        list.replaceChildren(...archived.map(n => {
            const row = text('div', '', 'task');
            const plant = plants.find(p => p.id === n.plantId);
            const info = text('div', '', 'info');
            info.append(
                text('b', n.message),
                text('small', `${plant?.nickname ?? 'Plant'} · ${new Date(n.createdAt).toLocaleString()}`)
            );

            const delBtn = text('button', 'Delete', 'secondary sm-btn');
            delBtn.type = 'button';
            delBtn.onclick = async () => {
                delBtn.disabled = true;
                try {
                    await api(`/notifications/${n.id}`, {method: 'DELETE'});
                    await openNotificationHistory();
                    notify('Notification deleted');
                } catch (e) {
                    delBtn.disabled = false;
                    notify(e.message);
                }
            };

            row.append(info, delBtn);
            return row;
        }));

        if (!archived.length) {
            list.append(text('div', 'No read notifications in the log yet.', 'empty'));
        }

        if (!$('#historyDialog').open) {
            $('#historyDialog').showModal();
        }
    } catch (e) {
        notify('Could not load notification history: ' + e.message);
    }
}

$('#openHistoryBtn').onclick = () => openNotificationHistory();
$('#closeHistoryBtn').onclick = () => $('#historyDialog').close();

initNavigation();
load();