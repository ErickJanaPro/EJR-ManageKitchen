document.addEventListener('DOMContentLoaded', () => {
    EJR.initLayout('salle');

    const $ = id => document.getElementById(id);
    const ZONES = [
        { name: 'Baie vitrée', icon: '☀️' },
        { name: 'Salle centrale', icon: '🍽️' },
        { name: 'Terrasse', icon: '🌿' }
    ];
    const STATUS_LABELS = {
        CONFIRMEE: 'Confirmée (attendu)',
        INSTALLEE: 'Installée en salle',
        TERMINEE: 'Terminée (libérée)',
        NO_SHOW: 'Absent (No-show)',
        ANNULEE: 'Annulée'
    };

    const state = {
        date: todayIso(),
        slots: [],
        reservations: [],
        selectedSlot: '12:00',
        selectedReservationId: null
    };

    function todayIso() {
        const now = new Date();
        return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
    }

    function hasStaffRole() {
        const user = EJR.getUser();
        return Boolean(EJR.getToken() && user && (user.role === 'ADMIN' || user.role === 'CUISINIER'));
    }

    function showAuthGate() {
        $('staff-login-card').classList.remove('hidden');
        $('staff-console').classList.add('hidden');
    }

    function showConsole() {
        $('staff-login-card').classList.add('hidden');
        $('staff-console').classList.remove('hidden');
    }

    async function loadData() {
        if (!hasStaffRole()) {
            showAuthGate();
            return;
        }
        showConsole();

        try {
            const [slots, reservations] = await Promise.all([
                EJR.api(`/api/customer/reservations/availability?date=${encodeURIComponent(state.date)}`),
                EJR.api(`/api/customer/reservations/staff?date=${encodeURIComponent(state.date)}`)
            ]);
            state.slots = slots;
            state.reservations = reservations;

            if (!state.slots.some(s => s.timeSlot === state.selectedSlot) && state.slots.length > 0) {
                state.selectedSlot = state.slots[0].timeSlot;
            }
            renderAll();
        } catch (err) {
            if (err.status === 401 || err.status === 403) {
                showAuthGate();
                EJR.toast('Connectez-vous avec un compte ADMIN ou CUISINIER');
            } else {
                EJR.toast(err.message || 'Erreur de chargement du plan de salle');
            }
        }
    }

    function renderSlotTabs() {
        $('staff-slot-tabs').innerHTML = state.slots.map(s => {
            const count = state.reservations.filter(
                r => r.timeSlot === s.timeSlot && (r.status === 'CONFIRMEE' || r.status === 'INSTALLEE')
            ).length;
            const active = s.timeSlot === state.selectedSlot;
            return `
                <button type="button"
                        class="slot-btn staff-slot-pill ${active ? 'active' : ''}"
                        data-staff-slot="${EJR.esc(s.timeSlot)}">
                    <strong>${EJR.esc(s.timeSlot)}</strong>
                    <span>${count} rés. · ${s.reservedSeats} pl.</span>
                </button>
            `;
        }).join('');
    }

    function renderKpis() {
        const activeOnSlot = state.reservations.filter(
            r => r.timeSlot === state.selectedSlot && (r.status === 'CONFIRMEE' || r.status === 'INSTALLEE')
        );
        const guests = activeOnSlot.reduce((s, r) => s + Number(r.guestsCount || 0), 0);
        const seated = activeOnSlot.filter(r => r.status === 'INSTALLEE').length;
        const slot = state.slots.find(s => s.timeSlot === state.selectedSlot);
        const freeTables = slot ? slot.tables.filter(t => t.state === 'LIBRE').length : 11;

        $('kpi-bookings').textContent = String(activeOnSlot.length);
        $('kpi-guests').textContent = `${guests} / 40`;
        $('kpi-seated').textContent = String(seated);
        $('kpi-free').textContent = String(freeTables);
    }

    function renderFloorPlan() {
        const slot = state.slots.find(s => s.timeSlot === state.selectedSlot);
        $('staff-plan-title').textContent = `Plan de salle — Service ${state.selectedSlot}`;
        if (!slot) return;

        const resByTable = new Map();
        state.reservations
            .filter(r => r.timeSlot === state.selectedSlot && (r.status === 'CONFIRMEE' || r.status === 'INSTALLEE'))
            .forEach(r => { if (r.tableCode) resByTable.set(r.tableCode, r); });

        $('staff-floorplan').innerHTML = ZONES.map(zone => {
            const tables = slot.tables.filter(t => t.zone === zone.name);
            return `
                <div class="fp-zone">
                    <div class="fp-zone-head"><strong>${zone.icon} ${EJR.esc(zone.name)}</strong></div>
                    <div class="fp-table-grid">
                        ${tables.map(t => {
                            const res = resByTable.get(t.code);
                            const cls = !res
                                ? 'free'
                                : (res.status === 'INSTALLEE' ? 'staff-seated' : 'staff-reserved');
                            const isPicked = res && res.id === state.selectedReservationId;
                            return `
                                <button type="button"
                                        class="fp-table-btn shape-${EJR.esc(t.shape.toLowerCase())} ${cls} ${isPicked ? 'staff-focus' : ''}"
                                        data-staff-res-id="${res ? Number(res.id) : ''}"
                                        ${res ? '' : 'disabled'}>
                                    <div class="table-surface">
                                        <span class="table-code">${EJR.esc(t.code)}</span>
                                        <span class="table-meta">
                                            ${res ? `${EJR.esc(res.clientName.split(' ')[0])} (${Number(res.guestsCount)}p)` : `Libre · ${t.capacity}p`}
                                        </span>
                                    </div>
                                </button>
                            `;
                        }).join('')}
                    </div>
                </div>
            `;
        }).join('');
    }

    function renderDetailPanel() {
        const container = $('staff-table-detail');
        const res = state.reservations.find(r => r.id === state.selectedReservationId);
        if (!res) {
            container.innerHTML = '<p style="color:var(--muted);">Cliquez sur une table occupée ou sur une ligne ci-dessous pour gérer son statut.</p>';
            return;
        }

        const isFinal = res.status === 'ANNULEE';
        container.innerHTML = `
            <div class="staff-detail-card">
                <div class="staff-detail-head">
                    <span class="ticket-table-pill">${EJR.esc(res.tableCode || 'SALLE')}</span>
                    <div>
                        <strong>${EJR.esc(res.clientName)}</strong>
                        <span>${EJR.esc(res.tableZone || 'Salle')} · ${EJR.esc(res.timeSlot)} · ${Number(res.guestsCount)} couvert${res.guestsCount > 1 ? 's' : ''}</span>
                    </div>
                </div>

                <div class="staff-status-line">
                    Statut : <strong class="status-badge ${EJR.esc(res.status)}">${EJR.esc(STATUS_LABELS[res.status] || res.status)}</strong>
                </div>

                ${res.notes ? `<div class="staff-note-box">📝 ${EJR.esc(res.notes)}</div>` : ''}

                <div class="staff-actions-stack">
                    <button type="button" class="btn btn-primary" data-set-status="INSTALLEE" ${isFinal || res.status === 'INSTALLEE' ? 'disabled' : ''}>
                        ✓ Installer les clients
                    </button>
                    <button type="button" class="btn btn-dark" data-set-status="TERMINEE" ${isFinal || res.status === 'TERMINEE' ? 'disabled' : ''}>
                        Libérer la table (Terminée)
                    </button>
                    <div style="display:grid; grid-template-columns:1fr 1fr; gap:0.5rem;">
                        <button type="button" class="btn btn-outline btn-sm" data-set-status="NO_SHOW" ${isFinal || res.status === 'NO_SHOW' ? 'disabled' : ''}>
                            Absent (No-show)
                        </button>
                        <button type="button" class="btn btn-outline btn-sm" data-set-status="ANNULEE" ${isFinal ? 'disabled' : ''}>
                            Annuler
                        </button>
                    </div>
                </div>
            </div>
        `;
    }

    function renderDayList() {
        $('staff-day-count').textContent = `${state.reservations.length} réservation${state.reservations.length > 1 ? 's' : ''}`;
        if (state.reservations.length === 0) {
            $('staff-list').innerHTML = '<p style="color:var(--muted); margin:0;">Aucune réservation enregistrée pour cette date.</p>';
            return;
        }

        $('staff-list').innerHTML = state.reservations.map(r => `
            <div class="staff-res-row ${r.id === state.selectedReservationId ? 'selected' : ''}" data-staff-res-id="${Number(r.id)}">
                <div>
                    <strong>${EJR.esc(r.timeSlot)} · Table ${EJR.esc(r.tableCode || 'SALLE')}</strong>
                    <span>${EJR.esc(r.clientName)} (${Number(r.guestsCount)} pers.)${r.notes ? ` · 📝 ${EJR.esc(r.notes)}` : ''}</span>
                </div>
                <span class="status-badge ${EJR.esc(r.status)}">${EJR.esc(STATUS_LABELS[r.status] || r.status)}</span>
            </div>
        `).join('');
    }

    function renderAll() {
        renderSlotTabs();
        renderKpis();
        renderFloorPlan();
        renderDetailPanel();
        renderDayList();
    }

    // ---------- Événements ----------
    const dateInput = $('staff-date');
    dateInput.value = state.date;
    dateInput.addEventListener('change', () => {
        state.date = dateInput.value || todayIso();
        state.selectedReservationId = null;
        loadData();
    });

    $('staff-refresh-btn').addEventListener('click', loadData);

    $('staff-login-form').addEventListener('submit', async e => {
        e.preventDefault();
        const errBox = $('staff-login-error');
        errBox.classList.add('hidden');
        try {
            const res = await EJR.api('/api/auth/login', {
                method: 'POST',
                body: JSON.stringify({
                    email: $('staff-email').value.trim(),
                    password: $('staff-password').value
                })
            });
            EJR.setSession(res.token, res.user);
            if (res.user?.role !== 'ADMIN' && res.user?.role !== 'CUISINIER') {
                errBox.textContent = 'Ce compte est un compte CLIENT. Utilisez un compte ADMIN ou CUISINIER.';
                errBox.classList.remove('hidden');
                return;
            }
            loadData();
        } catch (err) {
            errBox.textContent = err.message || 'Identifiants invalides';
            errBox.classList.remove('hidden');
        }
    });

    document.addEventListener('click', async e => {
        const slotBtn = e.target.closest('button[data-staff-slot]');
        if (slotBtn) {
            state.selectedSlot = slotBtn.dataset.staffSlot;
            renderAll();
            return;
        }

        const resTrigger = e.target.closest('[data-staff-res-id]');
        if (resTrigger && resTrigger.dataset.staffResId) {
            const id = Number(resTrigger.dataset.staffResId);
            const found = state.reservations.find(r => r.id === id);
            if (found) {
                state.selectedReservationId = id;
                state.selectedSlot = found.timeSlot;
                renderAll();
            }
            return;
        }

        const statusBtn = e.target.closest('button[data-set-status]');
        if (statusBtn && state.selectedReservationId) {
            const newStatus = statusBtn.dataset.setStatus;
            try {
                await EJR.api(`/api/customer/reservations/${state.selectedReservationId}/status`, {
                    method: 'PATCH',
                    body: JSON.stringify({ status: newStatus })
                });
                EJR.toast(`Statut mis à jour : ${STATUS_LABELS[newStatus] || newStatus}`);
                await loadData();
            } catch (err) {
                EJR.toast(err.message || 'Impossible de modifier le statut');
            }
        }
    });

    loadData();
    setInterval(() => {
        if (hasStaffRole()) loadData();
    }, 15000);
});