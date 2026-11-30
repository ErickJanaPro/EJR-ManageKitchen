document.addEventListener('DOMContentLoaded', () => {
    EJR.initLayout('reserver');

    const $ = id => document.getElementById(id);

    const MIN_GUESTS = 1;
    const MAX_GUESTS = 6;
    const ZONES = [
        { name: 'Baie vitrée', icon: '☀️', desc: 'Vue sur la Rue des Archives' },
        { name: 'Salle centrale', icon: '🍽️', desc: 'Ambiance chaleureuse face à la cuisine' },
        { name: 'Terrasse', icon: '🌿', desc: 'Terrasse couverte et chauffée' }
    ];

    const params = new URLSearchParams(location.search);
    const initialGuests = Math.min(MAX_GUESTS, Math.max(MIN_GUESTS, Number(params.get('guests')) || 2));

    const state = {
        date: params.get('date') || todayIso(),
        guests: initialGuests,
        slots: [],
        selectedSlot: params.get('slot') || null,
        selectedTableCode: null,
        loadingSlots: false,
        submitting: false,
        animateWave: true
    };

    function todayIso() {
        const now = new Date();
        const y = now.getFullYear();
        const m = String(now.getMonth() + 1).padStart(2, '0');
        const d = String(now.getDate()).padStart(2, '0');
        return `${y}-${m}-${d}`;
    }

    function formatDateFr(iso) {
        const [y, m, d] = iso.split('-').map(Number);
        if (!y || !m || !d) return iso;
        return new Date(y, m - 1, d).toLocaleDateString('fr-FR', {
            weekday: 'long',
            day: 'numeric',
            month: 'long'
        });
    }

    function getCurrentSlot() {
        return state.slots.find(s => s.timeSlot === state.selectedSlot) || null;
    }

    function getFreeCompatibleTables(slot) {
        if (!slot || !slot.available || !Array.isArray(slot.tables)) return [];
        return slot.tables.filter(t => t.state === 'LIBRE' && t.capacity >= state.guests);
    }

    function isSlotSelectable(slot) {
        return getFreeCompatibleTables(slot).length > 0;
    }

    // ---------- Carte Leaflet ----------
    function initRestaurantMap() {
        if (typeof L === 'undefined') return;
        const map = L.map('restaurant-map').setView([EJR.RESTAURANT.lat, EJR.RESTAURANT.lng], 15);
        L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
            attribution: '&copy; OpenStreetMap'
        }).addTo(map);

        L.marker([EJR.RESTAURANT.lat, EJR.RESTAURANT.lng])
            .addTo(map)
            .bindPopup(`<strong>${EJR.esc(EJR.RESTAURANT.name)}</strong><br>${EJR.esc(EJR.RESTAURANT.address)}`)
            .openPopup();
    }

    // ---------- Couverts & Créneaux ----------
    function renderGuests() {
        $('guests-label').textContent = state.guests > 1
            ? `${state.guests} personnes`
            : '1 personne';
        $('guests-minus').disabled = state.guests <= MIN_GUESTS;
        $('guests-plus').disabled = state.guests >= MAX_GUESTS;
    }

    function syncSelection() {
        const current = getCurrentSlot();
        if (!isSlotSelectable(current)) {
            const firstValid = state.slots.find(isSlotSelectable);
            state.selectedSlot = firstValid ? firstValid.timeSlot : null;
        }

        const slot = getCurrentSlot();
        const validTables = getFreeCompatibleTables(slot);
        if (!validTables.some(t => t.code === state.selectedTableCode)) {
            state.selectedTableCode = null;
        }

        const pill = $('slot-live-pill');
        if (slot && pill) {
            const freeCount = (slot.tables || []).filter(t => t.state === 'LIBRE').length;
            pill.textContent = `${freeCount} table${freeCount > 1 ? 's' : ''} libre${freeCount > 1 ? 's' : ''} · ${slot.remainingSeats} pl.`;
        }

        updateSelectionBannerAndButton();
    }

    function updateSelectionBannerAndButton() {
        const banner = $('selected-table-banner');
        const btn = $('res-submit-btn');
        const slot = getCurrentSlot();
        const table = slot?.tables?.find(t => t.code === state.selectedTableCode);

        if (!slot) {
            banner.className = 'selected-table-banner empty';
            banner.innerHTML = '<span>Aucun créneau disponible pour ce nombre de couverts à cette date.</span>';
            btn.disabled = true;
            btn.textContent = 'Créneau complet';
            return;
        }

        if (!table) {
            banner.className = 'selected-table-banner empty';
            banner.innerHTML = '<span>4. Cliquez sur une table libre sur le plan de salle</span>';
            btn.disabled = true;
            btn.textContent = 'Sélectionnez une table sur le plan';
            return;
        }

        banner.className = 'selected-table-banner ready';
        banner.innerHTML = `
            <div>
                <strong>${EJR.esc(table.label)} (${EJR.esc(table.code)}) · ${EJR.esc(table.zone)}</strong>
                <span>${EJR.esc(formatDateFr(state.date))} à ${EJR.esc(slot.timeSlot)} · ${state.guests} / ${table.capacity} places</span>
            </div>
            <button type="button" id="clear-table-btn" class="btn-clear-table" title="Changer de table">Changer</button>
        `;
        btn.disabled = state.loadingSlots || state.submitting;
        btn.textContent = `Confirmer la ${table.label} (${slot.timeSlot})`;
    }

    function slotSubLabel(slot) {
        if (!slot.available) {
            return slot.remainingSeats === 0 ? 'Complet' : 'Passé';
        }
        const compat = getFreeCompatibleTables(slot).length;
        if (compat === 0) return 'Aucune table adaptée';
        return `${compat} table${compat > 1 ? 's' : ''}`;
    }

    function renderSlotGroup(containerId, service) {
        const list = state.slots.filter(s => s.service === service);
        if (list.length === 0) {
            $(containerId).innerHTML = '<span style="color:var(--muted); font-size:0.86rem;">Aucun créneau.</span>';
            return;
        }

        $(containerId).innerHTML = list.map(slot => {
            const selectable = isSlotSelectable(slot);
            const active = selectable && state.selectedSlot === slot.timeSlot;
            return `
                <button type="button"
                        class="slot-btn ${active ? 'active' : ''}"
                        data-slot="${EJR.esc(slot.timeSlot)}"
                        aria-pressed="${String(active)}"
                        ${selectable ? '' : 'disabled'}>
                    <strong>${EJR.esc(slot.timeSlot)}</strong>
                    <span>${EJR.esc(slotSubLabel(slot))}</span>
                </button>
            `;
        }).join('');
    }

    // ---------- Plan de Salle 2D animé ----------
    function buildChairsHtml(capacity, isSelected, guestsCount) {
        const topCount = Math.ceil(capacity / 2);
        const bottomCount = capacity - topCount;
        let seatIdx = 0;

        const makeRow = (count, pos) => {
            let html = `<div class="chair-row chair-${pos}">`;
            for (let i = 0; i < count; i++) {
                const activeSeat = isSelected && seatIdx < guestsCount;
                seatIdx++;
                html += `<span class="chair-dot ${activeSeat ? 'lit' : ''}" style="--seat-i:${seatIdx}"></span>`;
            }
            return `${html}</div>`;
        };

        return makeRow(topCount, 'top') + makeRow(bottomCount, 'bottom');
    }

    function renderFloorPlan() {
        const canvas = $('floorplan-canvas');
        const subtitle = $('floorplan-subtitle');
        const slot = getCurrentSlot();

        if (!slot || !Array.isArray(slot.tables) || slot.tables.length === 0) {
            subtitle.textContent = 'Choisissez une date et un créneau disponible';
            canvas.innerHTML = '<p style="color:var(--muted); text-align:center; padding:2rem 0;">Aucune table disponible sur cette date.</p>';
            return;
        }

        const freeCompat = getFreeCompatibleTables(slot).length;
        subtitle.textContent = `${formatDateFr(state.date)} · Service ${slot.timeSlot} — ${freeCompat} table${freeCompat > 1 ? 's' : ''} compatible${freeCompat > 1 ? 's' : ''} pour ${state.guests} pers.`;

        let animIdx = 0;
        canvas.innerHTML = ZONES.map(zone => {
            const zoneTables = slot.tables.filter(t => t.zone === zone.name);
            if (zoneTables.length === 0) return '';

            return `
                <div class="fp-zone">
                    <div class="fp-zone-head">
                        <strong>${EJR.esc(zone.icon || '')} ${EJR.esc(zone.name)}</strong>
                        <span>${EJR.esc(zone.desc)}</span>
                    </div>
                    <div class="fp-table-grid">
                        ${zoneTables.map(t => {
                            const isTaken = t.state !== 'LIBRE';
                            const isTooSmall = !isTaken && t.capacity < state.guests;
                            const isSelected = !isTaken && !isTooSmall && state.selectedTableCode === t.code;
                            const isIdeal = !isTaken && !isTooSmall && (t.capacity - state.guests <= 1);
                            const disabled = isTaken || isTooSmall || !slot.available;

                            const statusClass = isTaken
                                ? 'taken'
                                : isTooSmall
                                    ? 'too-small'
                                    : isSelected
                                        ? 'selected'
                                        : 'free';

                            const stateText = isTaken
                                ? (t.state === 'INSTALLEE' ? 'En salle' : 'Réservée')
                                : isTooSmall
                                    ? `Max ${t.capacity}p`
                                    : isSelected
                                        ? 'Vos places ✓'
                                        : `${t.capacity} places`;

                            const delayMs = state.animateWave ? (animIdx++ * 35) : 0;
                            const waveClass = state.animateWave ? 'wave-in' : '';

                            return `
                                <button type="button"
                                        class="fp-table-btn shape-${EJR.esc(t.shape.toLowerCase())} ${statusClass} ${waveClass}"
                                        style="--delay:${delayMs}ms"
                                        data-table-code="${EJR.esc(t.code)}"
                                        aria-pressed="${String(isSelected)}"
                                        title="${EJR.esc(t.label)} — ${t.capacity} places (${EJR.esc(stateText)})"
                                        ${disabled ? 'disabled' : ''}>
                                    ${buildChairsHtml(t.capacity, isSelected, state.guests)}
                                    <div class="table-surface">
                                        ${isIdeal && !isSelected ? '<span class="ideal-dot" title="Taille idéale">★</span>' : ''}
                                        <span class="table-code">${EJR.esc(t.code)}</span>
                                        <span class="table-meta">${EJR.esc(stateText)}</span>
                                    </div>
                                </button>
                            `;
                        }).join('')}
                    </div>
                </div>
            `;
        }).join('');

        state.animateWave = false;
    }

    function renderAll({ wave = false } = {}) {
        state.animateWave = wave;
        syncSelection();
        renderSlotGroup('slots-lunch', 'DEJEUNER');
        renderSlotGroup('slots-dinner', 'DINER');
        renderFloorPlan();
    }

    async function loadAvailability() {
        state.loadingSlots = true;
        $('res-submit-btn').disabled = true;
        $('slots-lunch').innerHTML = '<span style="color:var(--muted); font-size:0.86rem;">Chargement...</span>';
        $('slots-dinner').innerHTML = '<span style="color:var(--muted); font-size:0.86rem;">Chargement...</span>';

        try {
            state.slots = await EJR.api(`/api/customer/reservations/availability?date=${encodeURIComponent(state.date)}`);
        } catch (err) {
            state.slots = [];
            showFeedback(`Impossible de charger le plan de salle : ${err.message}`, 'error');
        } finally {
            state.loadingSlots = false;
            renderAll({ wave: true });
        }
    }

    function showFeedback(message, kind = 'error') {
        const el = $('res-feedback');
        el.className = `reserve-feedback ${kind}`;
        el.textContent = message;
        el.classList.remove('hidden');
    }

    function showCinemaTicket(created) {
        $('res-feedback').classList.add('hidden');
        const wrap = $('res-ticket-wrap');
        const guestText = created.guestsCount > 1 ? `${created.guestsCount} couverts` : '1 couvert';
        const code = `EJR-${String(created.id).padStart(4, '0')}`;

        wrap.innerHTML = `
            <div class="cinema-ticket">
                <div class="ticket-top">
                    <span class="ticket-badge">✓ Table confirmée</span>
                    <span class="ticket-ref">${EJR.esc(code)}</span>
                </div>
                <div class="ticket-main">
                    <div class="ticket-table-pill">${EJR.esc(created.tableCode || 'SALLE')}</div>
                    <div>
                        <strong>${EJR.esc(created.tableZone || 'Salle centrale')}</strong>
                        <p>${EJR.esc(formatDateFr(created.reservationDate))} à <strong>${EJR.esc(created.timeSlot)}</strong> · ${EJR.esc(guestText)}</p>
                    </div>
                </div>
                <div class="ticket-tear"></div>
                <div class="ticket-foot">
                    <span>12 Rue des Archives, Paris 4e</span>
                    <a href="profil.html" class="editorial-link">Mes réservations</a>
                </div>
            </div>
        `;
        wrap.classList.remove('hidden');
    }

    // ---------- Événements ----------
    const dateInput = $('res-date');
    dateInput.min = todayIso();
    dateInput.value = state.date;

    dateInput.addEventListener('change', () => {
        state.date = dateInput.value || todayIso();
        state.selectedTableCode = null;
        $('res-feedback').classList.add('hidden');
        $('res-ticket-wrap').classList.add('hidden');
        loadAvailability();
    });

    $('guests-minus').addEventListener('click', () => {
        if (state.guests > MIN_GUESTS) {
            state.guests -= 1;
            renderGuests();
            renderAll({ wave: false });
        }
    });

    $('guests-plus').addEventListener('click', () => {
        if (state.guests < MAX_GUESTS) {
            state.guests += 1;
            renderGuests();
            renderAll({ wave: false });
        }
    });

    document.addEventListener('click', e => {
        const slotBtn = e.target.closest('button[data-slot]');
        if (slotBtn && !slotBtn.disabled) {
            state.selectedSlot = slotBtn.dataset.slot;
            state.selectedTableCode = null;
            $('res-feedback').classList.add('hidden');
            renderAll({ wave: true });
            return;
        }

        const tableBtn = e.target.closest('button[data-table-code]');
        if (tableBtn && !tableBtn.disabled) {
            const code = tableBtn.dataset.tableCode;
            state.selectedTableCode = (state.selectedTableCode === code) ? null : code;
            $('res-feedback').classList.add('hidden');
            renderFloorPlan();
            updateSelectionBannerAndButton();
            return;
        }

        if (e.target.closest('#clear-table-btn')) {
            state.selectedTableCode = null;
            renderFloorPlan();
            updateSelectionBannerAndButton();
        }
    });

    $('reservation-form').addEventListener('submit', async e => {
        e.preventDefault();
        if (state.submitting) return;

        if (!EJR.getToken()) {
            EJR.toast('Connectez-vous pour confirmer votre table');
            setTimeout(() => {
                location.href = 'profil.html?redirect=reserver.html';
            }, 650);
            return;
        }

        if (!state.selectedSlot || !state.selectedTableCode) {
            showFeedback('Sélectionnez un créneau et une table sur le plan de salle.');
            return;
        }

        state.submitting = true;
        const btn = $('res-submit-btn');
        btn.disabled = true;
        btn.textContent = 'Réservation en cours...';

        const user = EJR.getUser();
        const payload = {
            reservationDate: state.date,
            timeSlot: state.selectedSlot,
            guestsCount: state.guests,
            tableCode: state.selectedTableCode,
            clientName: user?.fullName || null,
            notes: $('res-notes').value.trim() || null
        };

        try {
            const created = await EJR.api('/api/customer/reservations', {
                method: 'POST',
                body: JSON.stringify(payload)
            });

            showCinemaTicket(created);
            $('res-notes').value = '';
            state.selectedTableCode = null;
            EJR.toast(`Table ${created.tableCode} réservée !`);
            await loadAvailability();
        } catch (err) {
            if (err.status === 401) {
                EJR.clearSession();
                EJR.toast('Session expirée — reconnectez-vous');
                location.href = 'profil.html?redirect=reserver.html';
                return;
            }
            showFeedback(err.message || 'Impossible de finaliser la réservation.');
            await loadAvailability();
        } finally {
            state.submitting = false;
            syncSelection();
        }
    });

    // ---------- Initialisation ----------
    initRestaurantMap();
    renderGuests();
    loadAvailability();
});