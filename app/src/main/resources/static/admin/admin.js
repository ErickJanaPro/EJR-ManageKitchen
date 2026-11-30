/* Interface d'administration ejr kitchen (Dev 1 : Supply Chain & Finances).
 * JavaScript sans dépendance. Toutes les données sont écrites dans le DOM par textContent
 * (jamais par innerHTML) : aucun contenu venant de l'API n'est interprété comme du HTML. */
(() => {
    'use strict';

    // ---------------------------------------------------------------- constantes
    const TOKEN_KEY = 'ejr_admin_token';
    const USER_KEY = 'ejr_admin_user';

    const ALLERGENS = {
        GLUTEN: 'Gluten', LACTOSE: 'Lactose', FRUITS_A_COQUE: 'Fruits à coque', ARACHIDES: 'Arachides',
        OEUFS: 'Œufs', SOJA: 'Soja', CRUSTACES: 'Crustacés', POISSON: 'Poisson'
    };
    const DIETS = { VEGETARIEN: 'Végétarien', VEGAN: 'Vegan', PESCETARIEN: 'Pescétarien', SANS_PORC: 'Sans porc' };
    const STATUS = {
        NOUVELLE: { label: 'Nouvelle', cls: 'badge-warn' },
        EN_PREPARATION: { label: 'En préparation', cls: 'badge-warn' },
        PRETE: { label: 'Prête', cls: '' },
        LIVREE: { label: 'Livrée', cls: 'badge-ok' },
        RECUPEREE: { label: 'Récupérée', cls: 'badge-ok' }
    };
    const IN_PROGRESS = ['NOUVELLE', 'EN_PREPARATION', 'PRETE'];
    const MOVE = { RECEPTION: 'Réception', CONSOMMATION: 'Commande', AJUSTEMENT: 'Ajustement' };

    // ---------------------------------------------------------------- utilitaires
    const $ = (sel, root = document) => root.querySelector(sel);

    /** Crée un élément ; les enfants texte sont ajoutés comme noeuds texte (donc échappés). */
    function el(tag, attrs, ...children) {
        const node = document.createElement(tag);
        for (const [key, value] of Object.entries(attrs || {})) {
            if (value === null || value === undefined || value === false) continue;
            if (key === 'class') node.className = value;
            else if (key.startsWith('on') && typeof value === 'function') node.addEventListener(key.slice(2), value);
            else node.setAttribute(key, value === true ? '' : String(value));
        }
        const add = (child) => {
            if (child === null || child === undefined || child === false) return;
            if (Array.isArray(child)) child.forEach(add);
            else node.append(child instanceof Node ? child : document.createTextNode(String(child)));
        };
        children.forEach(add);
        return node;
    }

    const fmtEur = new Intl.NumberFormat('fr-FR', { style: 'currency', currency: 'EUR' });
    const fmtQty = new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 3 });
    const fmtPct = new Intl.NumberFormat('fr-FR', { minimumFractionDigits: 1, maximumFractionDigits: 1 });
    const eur = (v) => (v === null || v === undefined ? '—' : fmtEur.format(v));
    const qty = (v) => (v === null || v === undefined ? '—' : fmtQty.format(v));
    const pct = (v) => (v === null || v === undefined ? '—' : fmtPct.format(v) + ' %');
    const when = (iso) => {
        const d = new Date(iso);
        return Number.isNaN(d.getTime()) ? '—' : d.toLocaleString('fr-FR', { dateStyle: 'short', timeStyle: 'short' });
    };
    const pad = (n) => String(n).padStart(2, '0');
    const isoDate = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
    const orNull = (s) => (s && s.trim() ? s.trim() : null);
    const byName = (key) => (a, b) => String(a[key]).localeCompare(String(b[key]), 'fr');
    const signed = (v) => (v > 0 ? '+' : '') + qty(v);

    // ---------------------------------------------------------------- session
    const mem = {};
    const store = {
        get(k) { try { return sessionStorage.getItem(k); } catch { return mem[k] ?? null; } },
        set(k, v) { try { sessionStorage.setItem(k, v); } catch { mem[k] = v; } },
        del(k) { try { sessionStorage.removeItem(k); } catch { delete mem[k]; } }
    };
    let token = store.get(TOKEN_KEY);
    let user = null;
    try { user = JSON.parse(store.get(USER_KEY) || 'null'); } catch { user = null; }

    // ---------------------------------------------------------------- appels API
    class ApiError extends Error {
        constructor(status, message, silent = false) {
            super(message);
            this.status = status;
            this.silent = silent;
        }
    }

    async function api(path, { method = 'GET', body, auth = true } = {}) {
        let res;
        try {
            res = await fetch(path, {
                method,
                headers: { 'Content-Type': 'application/json', ...(auth && token ? { Authorization: 'Bearer ' + token } : {}) },
                body: body === undefined ? undefined : JSON.stringify(body)
            });
        } catch {
            throw new ApiError(0, 'Impossible de joindre le serveur.');
        }
        if (res.status === 401 && auth) {
            logout('Votre session a expiré : reconnectez-vous.');
            throw new ApiError(401, 'Session expirée', true);
        }
        if (res.status === 204) return null;
        let data = null;
        try { data = await res.json(); } catch { /* corps vide ou non JSON */ }
        if (!res.ok) {
            const fallback = res.status === 403 ? 'Accès refusé.' : 'Erreur ' + res.status;
            throw new ApiError(res.status, (data && (data.detail || data.message)) || fallback);
        }
        return data;
    }

    /** Exécute une action déclenchée par un bouton : toute erreur devient une notification. */
    async function run(action) {
        try { await action(); } catch (e) { if (!e.silent) toast(e.message || 'Erreur inattendue', 'error'); }
    }

    // ---------------------------------------------------------------- notifications & modales
    function toast(message, kind = 'ok') {
        const node = el('div', { class: 'toast ' + kind, role: kind === 'error' ? 'alert' : 'status' }, message);
        $('#toasts').append(node);
        setTimeout(() => node.remove(), kind === 'error' ? 7000 : 3500);
    }

    const dialog = $('#modal');
    function openModal(content, { wide = false } = {}) {
        dialog.classList.toggle('wide', wide);
        dialog.replaceChildren(content);
        if (!dialog.open) dialog.showModal();
    }
    function closeModal() {
        if (dialog.open) dialog.close();
        dialog.replaceChildren();
    }
    dialog.addEventListener('click', (e) => { if (e.target === dialog) closeModal(); });
    // Échap ferme la modale sans passer par closeModal : on vide aussi son contenu dans ce cas.
    dialog.addEventListener('close', () => dialog.replaceChildren());

    function confirmDialog(title, message, confirmLabel = 'Confirmer') {
        return new Promise((resolve) => {
            let answer = false;
            const yes = el('button', { class: 'btn btn-danger', type: 'button', onclick: () => { answer = true; closeModal(); } }, confirmLabel);
            const no = el('button', { class: 'btn btn-outline', type: 'button', onclick: closeModal }, 'Annuler');
            dialog.addEventListener('close', () => resolve(answer), { once: true });
            openModal(el('div', { class: 'modal-box' }, el('h2', {}, title), el('p', { class: 'intro' }, message),
                el('div', { class: 'modal-actions' }, no, yes)));
            no.focus();
        });
    }

    function field({ name, label, type = 'text', value = '', required = false, min, max, step, maxlength, help, list, placeholder, rows }) {
        const id = 'f-' + name;
        const input = type === 'textarea'
            ? el('textarea', { id, name, rows: rows || 3, maxlength, placeholder }, value ?? '')
            : el('input', { id, name, type, value: value ?? '', required, min, max, step, maxlength, list, placeholder, autocomplete: 'off' });
        return el('div', { class: 'field' },
            el('label', { for: id }, label, required ? el('span', { class: 'req', 'aria-hidden': 'true' }, ' *') : null),
            input, help ? el('small', {}, help) : null);
    }

    /** Modale-formulaire : onSubmit(form) peut lever une erreur, affichée dans la modale. */
    function formDialog({ title, intro, wide, children, submitLabel = 'Enregistrer', onSubmit }) {
        const err = el('p', { class: 'form-error', role: 'alert' });
        const submit = el('button', { class: 'btn btn-primary', type: 'submit' }, submitLabel);
        const form = el('form', {}, children, err,
            el('div', { class: 'modal-actions' },
                el('button', { class: 'btn btn-outline', type: 'button', onclick: closeModal }, 'Annuler'), submit));
        form.addEventListener('submit', async (ev) => {
            ev.preventDefault();
            err.textContent = '';
            submit.disabled = true;
            try {
                await onSubmit(form);
                closeModal();
            } catch (e) {
                if (!e.silent) err.textContent = e.message;
            } finally {
                submit.disabled = false;
            }
        });
        openModal(el('div', { class: 'modal-box' }, el('h2', {}, title), intro ? el('p', { class: 'intro' }, intro) : null, form), { wide });
        const first = form.querySelector('input, textarea, select');
        if (first) first.focus();
    }

    const num = (form, name) => Number(new FormData(form).get(name));
    const txt = (form, name) => String(new FormData(form).get(name) ?? '');

    function badge(text, cls = '') { return el('span', { class: 'badge ' + cls }, text); }
    function pageHead(title, subtitle, actions) {
        return el('header', { class: 'page-head' }, el('div', {}, el('h1', {}, title), subtitle ? el('p', {}, subtitle) : null), actions);
    }
    function emptyRow(cols, text) { return el('tr', {}, el('td', { colspan: cols, class: 'empty' }, text)); }
    function table(headers, rows) {
        return el('div', { class: 'table-wrap' }, el('table', {},
            el('thead', {}, el('tr', {}, headers.map((h) => el('th', { class: h.num ? 'num' : '' }, h.label ?? h)))),
            el('tbody', {}, rows)));
    }

    // ================================================================ TABLEAU DE BORD
    const dash = { from: isoDate(new Date(new Date().getFullYear(), new Date().getMonth(), 1)), to: isoDate(new Date()) };

    function presets() {
        const now = new Date();
        const day = (offset) => { const d = new Date(now); d.setDate(d.getDate() + offset); return isoDate(d); };
        return [
            { label: 'Ce mois', from: isoDate(new Date(now.getFullYear(), now.getMonth(), 1)), to: isoDate(now) },
            { label: '7 jours', from: day(-6), to: isoDate(now) },
            { label: '30 jours', from: day(-29), to: isoDate(now) },
            { label: 'Mois dernier', from: isoDate(new Date(now.getFullYear(), now.getMonth() - 1, 1)), to: isoDate(new Date(now.getFullYear(), now.getMonth(), 0)) },
            { label: 'Cette année', from: isoDate(new Date(now.getFullYear(), 0, 1)), to: isoDate(now) }
        ];
    }

    function kpi({ label, value, hint, main, tone }) {
        return el('div', { class: 'card kpi' + (main ? ' is-main' : '') },
            el('div', { class: 'kpi-label' }, label),
            el('div', { class: 'kpi-value ' + (tone || '') }, value),
            hint ? el('div', { class: 'kpi-hint' }, hint) : null);
    }

    function rateCell(rate) {
        if (rate === null || rate === undefined) return el('span', { class: 'muted' }, '—');
        const bar = el('span', { class: 'bar' + (rate < 0 ? ' neg' : rate < 50 ? ' low' : '') });
        const fill = el('i');
        fill.style.width = Math.max(0, Math.min(100, rate)) + '%';
        bar.append(fill);
        return el('div', { class: 'rate' }, bar, el('span', { class: rate < 0 ? 'neg' : '' }, pct(rate)));
    }

    async function viewDashboard() {
        const query = new URLSearchParams({ from: dash.from, to: dash.to });
        const [s, margins, low, orders] = await Promise.all([
            api('/api/finance/summary?' + query), api('/api/finance/dishes'),
            api('/api/stock/low'), api('/api/orders')
        ]);

        const fromInput = el('input', { type: 'date', id: 'dash-from', value: dash.from, required: true, 'aria-label': 'Début de période' });
        const toInput = el('input', { type: 'date', id: 'dash-to', value: dash.to, required: true, 'aria-label': 'Fin de période' });
        const apply = (from, to) => { dash.from = from; dash.to = to; navigate(true); };
        const controls = el('form', { class: 'toolbar', onsubmit: (e) => { e.preventDefault(); apply(fromInput.value, toInput.value); } },
            fromInput, el('span', { class: 'muted' }, 'au'), toInput,
            el('button', { class: 'btn btn-primary btn-sm', type: 'submit' }, 'Afficher'),
            el('div', { class: 'presets' }, presets().map((p) =>
                el('button', { class: 'btn btn-outline btn-sm', type: 'button', onclick: () => apply(p.from, p.to) }, p.label))));

        const marginTone = s.grossMargin >= 0 ? 'pos' : 'neg';
        const kpis = el('section', { class: 'kpis', 'aria-label': 'Indicateurs de la période' },
            kpi({ label: "Chiffre d'affaires", value: eur(s.revenue), hint: 'Commandes livrées ou récupérées', main: true }),
            kpi({ label: 'Matière consommée', value: eur(s.consumedCost), hint: 'Ingrédients des plats commandés' }),
            kpi({ label: 'Marge brute', value: eur(s.grossMargin), hint: s.grossMarginRate === null ? 'Pas de chiffre d\'affaires' : pct(s.grossMarginRate) + ' du CA', tone: marginTone }),
            kpi({ label: "Pertes d'inventaire", value: eur(s.inventoryLosses), hint: 'Casse, péremption, écarts' }),
            kpi({ label: 'Marge nette', value: eur(s.netMargin), hint: 'Marge brute − pertes', tone: s.netMargin >= 0 ? 'pos' : 'neg' }),
            kpi({ label: 'Achats', value: eur(s.purchases), hint: 'Marchandises reçues' }),
            kpi({ label: 'Valeur du stock', value: eur(s.stockValue), hint: "À l'instant présent" }));

        const marginRows = margins.length
            ? margins.map((d) => el('tr', {},
                el('td', {}, d.name, d.category ? el('span', { class: 'sub' }, d.category) : null),
                el('td', { class: 'num' }, eur(d.price)), el('td', { class: 'num' }, eur(d.cost)),
                el('td', { class: 'num ' + (d.margin < 0 ? 'neg' : '') }, eur(d.margin)),
                el('td', {}, rateCell(d.marginRate))))
            : [emptyRow(5, 'Aucun plat actif.')];
        const marginCard = el('section', { class: 'card' },
            el('div', { class: 'card-head' }, el('h2', {}, 'Rentabilité des plats'), el('small', {}, 'Par portion, selon la fiche technique')),
            table(['Plat', { label: 'Prix', num: true }, { label: 'Coût', num: true }, { label: 'Marge', num: true }, 'Taux de marge'], marginRows));

        const lowCard = el('section', { class: 'card' },
            el('div', { class: 'card-head' }, el('h2', {}, 'Stock à réapprovisionner'), el('a', { href: '#/stock' }, 'Voir le stock')),
            low.length
                ? el('ul', { class: 'alert-list' }, low.slice(0, 8).map((i) => el('li', {},
                    el('div', {}, i.ingredientName, el('small', {}, 'Seuil : ' + qty(i.alertThreshold) + ' ' + i.unit)),
                    badge(qty(i.quantity) + ' ' + i.unit, i.quantity === 0 ? 'badge-danger' : 'badge-warn'))))
                : el('p', { class: 'empty' }, 'Aucun ingrédient sous son seuil d\'alerte.'));

        const counts = IN_PROGRESS.map((st) => ({ st, n: orders.filter((o) => o.status === st).length }));
        const ordersCard = el('section', { class: 'card' },
            el('div', { class: 'card-head' }, el('h2', {}, 'Commandes en cours'), el('a', { href: '#/orders' }, 'Voir les commandes')),
            el('ul', { class: 'alert-list' }, counts.map((c) => el('li', {}, el('span', {}, STATUS[c.st].label), badge(String(c.n), c.n ? 'badge-warn' : '')))));

        return el('div', {},
            pageHead('Tableau de bord', 'Période du ' + dash.from.split('-').reverse().join('/') + ' au ' + dash.to.split('-').reverse().join('/'), null),
            controls, kpis,
            el('div', { class: 'grid-2' }, marginCard, el('div', {}, lowCard, el('div', { style: 'height:1.4rem' }), ordersCard)),
            el('p', { class: 'muted', style: 'margin-top:1rem;font-size:.8rem' },
                'La matière est comptée à la commande et le chiffre d\'affaires à la remise au client : de petits écarts sont normaux sur une courte période.'));
    }

    // ================================================================ COMMANDES
    const ordersState = { filter: 'ALL' };

    function nextStatus(order) {
        if (order.status === 'NOUVELLE') return { to: 'EN_PREPARATION', label: 'Lancer la préparation' };
        if (order.status === 'EN_PREPARATION') return { to: 'PRETE', label: 'Marquer prête' };
        if (order.status === 'PRETE') {
            return order.fulfillmentType === 'LIVRAISON'
                ? { to: 'LIVREE', label: 'Marquer livrée' } : { to: 'RECUPEREE', label: 'Marquer récupérée' };
        }
        return null;
    }

    function statusBadge(status) {
        const s = STATUS[status] || { label: status, cls: '' };
        return badge(s.label, s.cls);
    }

    const itemsSummary = (o) => o.items.map((i) => `${i.quantity} × ${i.dishName}`).join(', ');

    async function advance(order) {
        const next = nextStatus(order);
        if (!next) return;
        await run(async () => {
            await api('/api/orders/' + order.id + '/status', { method: 'PATCH', body: { status: next.to } });
            toast('Commande n° ' + order.id + ' : ' + STATUS[next.to].label.toLowerCase());
            navigate(true);
        });
    }

    /** Ingrédients qu'une commande a décrémentés, d'après les recettes ACTUELLES. */
    async function openOrderDetail(order) {
        await run(async () => {
            const [dishes, stock] = await Promise.all([api('/api/dishes'), api('/api/stock')]);
            const dishById = new Map(dishes.map((d) => [d.id, d]));
            const stockById = new Map(stock.map((s) => [s.ingredientId, s]));
            const needed = new Map();
            const unknown = [];
            for (const item of order.items) {
                const dish = dishById.get(item.dishId);
                if (!dish) { unknown.push(item.dishName); continue; }
                for (const line of dish.lines) {
                    const cur = needed.get(line.ingredientId) || { name: line.ingredientName, unit: line.unit, total: 0 };
                    cur.total += line.quantity * item.quantity;
                    needed.set(line.ingredientId, cur);
                }
            }
            const itemRows = order.items.map((i) => el('tr', {}, el('td', {}, i.dishName), el('td', { class: 'num' }, String(i.quantity)),
                el('td', { class: 'num' }, eur(i.unitPrice)), el('td', { class: 'num' }, eur(i.lineTotal))));
            const ingRows = [...needed.entries()].sort((a, b) => a[1].name.localeCompare(b[1].name, 'fr')).map(([id, n]) => {
                const current = stockById.get(id);
                return el('tr', {}, el('td', {}, n.name), el('td', { class: 'num' }, qty(n.total) + ' ' + n.unit),
                    el('td', { class: 'num' }, current ? qty(current.quantity) + ' ' + current.unit : '—'));
            });
            const next = nextStatus(order);
            openModal(el('div', { class: 'modal-box' },
                el('h2', {}, 'Commande n° ' + order.id),
                el('p', { class: 'intro' }, when(order.createdAt) + ' · ' + (order.fulfillmentType === 'LIVRAISON' ? 'Livraison' : 'Retrait sur place') + ' · client n° ' + order.clientId),
                el('p', {}, statusBadge(order.status)),
                el('h3', {}, 'Plats commandés'),
                table(['Plat', { label: 'Qté', num: true }, { label: 'Prix unitaire', num: true }, { label: 'Total', num: true }], itemRows),
                el('p', { style: 'text-align:right;font-weight:700;margin-top:.5rem' }, 'Total : ' + eur(order.total)),
                el('h3', {}, 'Ingrédients décrémentés du stock'),
                el('p', { class: 'intro' }, "Estimation d'après les fiches techniques actuelles (déduits dès la validation de la commande)."),
                ingRows.length ? table(['Ingrédient', { label: 'Consommé', num: true }, { label: 'Stock actuel', num: true }], ingRows)
                    : el('p', { class: 'muted' }, 'Aucune recette trouvée pour les plats de cette commande.'),
                unknown.length ? el('p', { class: 'muted', style: 'margin-top:.6rem;font-size:.85rem' }, 'Recette introuvable pour : ' + unknown.join(', ') + '.') : null,
                el('div', { class: 'modal-actions' },
                    el('button', { class: 'btn btn-outline', type: 'button', onclick: closeModal }, 'Fermer'),
                    next ? el('button', { class: 'btn btn-primary', type: 'button', onclick: () => { closeModal(); advance(order); } }, next.label) : null)), { wide: true });
        });
    }

    async function viewOrders() {
        const orders = (await api('/api/orders')).sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)));
        const filters = [{ key: 'ALL', label: 'Toutes' }, { key: 'IN_PROGRESS', label: 'En cours' },
            ...Object.keys(STATUS).map((k) => ({ key: k, label: STATUS[k].label }))];
        const matches = (o, key) => key === 'ALL' || (key === 'IN_PROGRESS' ? IN_PROGRESS.includes(o.status) : o.status === key);

        const tableHost = el('div');
        const chipHost = el('div', { class: 'presets' });
        const draw = () => {
            chipHost.replaceChildren(...filters.map((f) => el('button', {
                class: 'btn btn-sm ' + (ordersState.filter === f.key ? 'btn-primary' : 'btn-outline'), type: 'button',
                'aria-pressed': String(ordersState.filter === f.key),
                onclick: () => { ordersState.filter = f.key; draw(); }
            }, `${f.label} (${orders.filter((o) => matches(o, f.key)).length})`)));
            const rows = orders.filter((o) => matches(o, ordersState.filter)).map((o) => {
                const next = nextStatus(o);
                return el('tr', {},
                    el('td', {}, '#' + o.id), el('td', {}, when(o.createdAt)), el('td', {}, statusBadge(o.status)),
                    el('td', {}, o.fulfillmentType === 'LIVRAISON' ? 'Livraison' : 'Retrait'),
                    el('td', {}, itemsSummary(o)), el('td', { class: 'num' }, eur(o.total)),
                    el('td', { class: 'actions' },
                        el('button', { class: 'btn btn-outline btn-sm', type: 'button', onclick: () => openOrderDetail(o) }, 'Détail'),
                        next ? el('button', { class: 'btn btn-primary btn-sm', type: 'button', onclick: () => advance(o) }, next.label) : null));
            });
            tableHost.replaceChildren(el('section', { class: 'card' },
                table(['N°', 'Date', 'Statut', 'Mode', 'Plats', { label: 'Total', num: true }, ''], rows.length ? rows : [emptyRow(7, 'Aucune commande.')])));
        };
        draw();
        return el('div', {},
            pageHead('Commandes', 'Chaque commande décrémente automatiquement le stock des ingrédients de ses plats.',
                el('button', { class: 'btn btn-outline', type: 'button', onclick: () => navigate(true) }, 'Actualiser')),
            el('div', { class: 'toolbar' }, chipHost), tableHost);
    }

    // ================================================================ STOCK
    const stockState = { q: '', lowOnly: false, type: 'ALL' };

    function stockBadge(i) {
        if (i.quantity === 0) return badge('Épuisé', 'badge-danger');
        return i.low ? badge('Stock bas', 'badge-warn') : badge('OK', 'badge-ok');
    }

    function stockAction(title, item, intro, fields, submit, successMessage) {
        formDialog({
            title, intro, children: fields,
            onSubmit: async (form) => {
                await api(submit.path, { method: submit.method, body: submit.body(form) });
                toast(successMessage);
                navigate(true);
            }
        });
    }

    const openReceive = (i) => stockAction('Réception de marchandise', i, i.ingredientName + ' (' + i.unit + ')',
        [field({ name: 'quantity', label: 'Quantité reçue (' + i.unit + ')', type: 'number', required: true, min: 0.001, step: 'any' }),
            field({ name: 'reason', label: 'Référence (facultatif)', maxlength: 255, placeholder: 'N° de bon de livraison' })],
        { path: '/api/stock/' + i.ingredientId + '/receive', method: 'POST', body: (f) => ({ quantity: num(f, 'quantity'), reason: orNull(txt(f, 'reason')) }) },
        'Réception enregistrée');

    const openAdjust = (i) => stockAction('Correction après inventaire', i,
        i.ingredientName + ' : le stock enregistré est de ' + qty(i.quantity) + ' ' + i.unit + '.',
        [field({ name: 'newQuantity', label: 'Quantité réelle constatée (' + i.unit + ')', type: 'number', required: true, min: 0, step: 'any', value: i.quantity }),
            field({ name: 'reason', label: 'Motif (facultatif)', maxlength: 255, placeholder: 'Casse, péremption, erreur de saisie…' })],
        { path: '/api/stock/' + i.ingredientId + '/adjust', method: 'POST', body: (f) => ({ newQuantity: num(f, 'newQuantity'), reason: orNull(txt(f, 'reason')) }) },
        'Stock corrigé');

    const openThreshold = (i) => stockAction("Seuil d'alerte", i, i.ingredientName + ' : une alerte apparaît quand le stock atteint ce seuil.',
        [field({ name: 'alertThreshold', label: "Seuil d'alerte (" + i.unit + ')', type: 'number', required: true, min: 0, step: 'any', value: i.alertThreshold })],
        { path: '/api/stock/' + i.ingredientId + '/threshold', method: 'PUT', body: (f) => ({ alertThreshold: num(f, 'alertThreshold') }) },
        "Seuil d'alerte mis à jour");

    async function openHistory(item) {
        await run(async () => {
            const list = await api('/api/stock/' + item.ingredientId + '/movements');
            const rows = list.map((m) => el('tr', {}, el('td', {}, when(m.createdAt)), el('td', {}, badge(MOVE[m.type] || m.type)),
                el('td', { class: 'num ' + (m.delta < 0 ? 'neg' : 'pos') }, signed(m.delta) + ' ' + item.unit), el('td', { class: 'muted' }, m.reason || '')));
            openModal(el('div', { class: 'modal-box' }, el('h2', {}, 'Historique : ' + item.ingredientName),
                el('p', { class: 'intro' }, 'Stock actuel : ' + qty(item.quantity) + ' ' + item.unit),
                table(['Date', 'Type', { label: 'Variation', num: true }, 'Détail'], rows.length ? rows : [emptyRow(4, 'Aucun mouvement.')]),
                el('div', { class: 'modal-actions' }, el('button', { class: 'btn btn-outline', type: 'button', onclick: closeModal }, 'Fermer'))), { wide: true });
        });
    }

    async function viewStock() {
        const [items, journal] = await Promise.all([api('/api/stock'), api('/api/stock/movements?limit=200')]);
        const tableHost = el('div');
        const journalHost = el('div');
        const countLabel = el('span', { class: 'muted' });

        const drawTable = () => {
            const q = stockState.q.trim().toLowerCase();
            const shown = items.filter((i) => (!q || i.ingredientName.toLowerCase().includes(q)) && (!stockState.lowOnly || i.low));
            countLabel.textContent = shown.length + ' ingrédient' + (shown.length > 1 ? 's' : '');
            const rows = shown.map((i) => el('tr', {},
                el('td', {}, i.ingredientName), el('td', { class: 'num' }, qty(i.quantity) + ' ' + i.unit),
                el('td', { class: 'num' }, qty(i.alertThreshold) + ' ' + i.unit), el('td', {}, stockBadge(i)),
                el('td', { class: 'actions' },
                    el('button', { class: 'btn btn-primary btn-sm', type: 'button', onclick: () => openReceive(i) }, 'Réception'),
                    el('button', { class: 'btn btn-outline btn-sm', type: 'button', onclick: () => openAdjust(i) }, 'Inventaire'),
                    el('button', { class: 'btn btn-outline btn-sm', type: 'button', onclick: () => openThreshold(i) }, 'Seuil'),
                    el('button', { class: 'btn btn-outline btn-sm', type: 'button', onclick: () => openHistory(i) }, 'Historique'))));
            tableHost.replaceChildren(el('section', { class: 'card' },
                table(['Ingrédient', { label: 'Quantité', num: true }, { label: "Seuil d'alerte", num: true }, 'État', ''],
                    rows.length ? rows : [emptyRow(5, items.length ? 'Aucun ingrédient ne correspond.' : "Aucun ingrédient : ajoutez-en depuis l'écran Fournisseurs.")])));
        };

        const typeSelect = el('select', { id: 'journal-type', 'aria-label': 'Filtrer le journal', onchange: (e) => { stockState.type = e.target.value; drawJournal(); } },
            el('option', { value: 'ALL' }, 'Tous les mouvements'),
            ...Object.entries(MOVE).map(([k, v]) => el('option', { value: k }, v + 's')));
        typeSelect.value = stockState.type;

        const drawJournal = () => {
            const rows = journal.filter((m) => stockState.type === 'ALL' || m.type === stockState.type).map((m) => el('tr', {},
                el('td', {}, when(m.createdAt)), el('td', {}, m.ingredientName),
                el('td', {}, badge(MOVE[m.type] || m.type, m.type === 'CONSOMMATION' ? 'badge-warn' : m.type === 'RECEPTION' ? 'badge-ok' : '')),
                el('td', { class: 'num ' + (m.delta < 0 ? 'neg' : 'pos') }, signed(m.delta) + ' ' + m.unit), el('td', { class: 'muted' }, m.reason || '')));
            journalHost.replaceChildren(table(['Date', 'Ingrédient', 'Type', { label: 'Variation', num: true }, 'Détail'], rows.length ? rows : [emptyRow(5, 'Aucun mouvement.')]));
        };

        drawTable();
        drawJournal();
        return el('div', {},
            pageHead('Stock', 'Niveaux, réceptions, inventaires et journal des mouvements (dont les sorties dues aux commandes).',
                el('button', { class: 'btn btn-outline', type: 'button', onclick: () => navigate(true) }, 'Actualiser')),
            el('div', { class: 'toolbar' },
                el('input', { type: 'search', placeholder: 'Rechercher un ingrédient', 'aria-label': 'Rechercher un ingrédient', value: stockState.q, oninput: (e) => { stockState.q = e.target.value; drawTable(); } }),
                el('label', { class: 'check' }, el('input', { type: 'checkbox', checked: stockState.lowOnly, onchange: (e) => { stockState.lowOnly = e.target.checked; drawTable(); } }), 'Stock bas uniquement'),
                el('span', { class: 'spacer' }), countLabel),
            tableHost,
            el('section', { class: 'card' },
                el('div', { class: 'card-head' }, el('h2', {}, 'Journal des mouvements'), typeSelect), journalHost));
    }

    // ================================================================ PLATS & RECETTES
    const dishState = { q: '' };

    function chips(values, labels, cls) {
        return values.length ? el('div', { class: 'chips' }, values.map((v) => el('span', { class: 'chip ' + (cls || '') }, labels[v] || v))) : el('span', { class: 'muted' }, '—');
    }

    function openDishForm(dish, catalog) {
        const sorted = [...catalog].sort(byName('ingredientName'));
        const rowsHost = el('div');
        const unitOf = (id) => (sorted.find((c) => String(c.ingredientId) === String(id)) || {}).unit || '';

        const addRow = (line) => {
            const select = el('select', { 'aria-label': 'Ingrédient', required: true },
                el('option', { value: '' }, 'Choisir un ingrédient…'),
                ...sorted.map((c) => el('option', { value: c.ingredientId }, c.ingredientName)));
            if (line) select.value = String(line.ingredientId);
            const unit = el('span', { class: 'recipe-unit' }, unitOf(select.value));
            select.addEventListener('change', () => { unit.textContent = unitOf(select.value); });
            const amount = el('input', { type: 'number', 'aria-label': 'Quantité par portion', min: 0.001, step: 'any', required: true, placeholder: 'Qté', value: line ? line.quantity : '' });
            const row = el('div', { class: 'recipe-row' }, select, amount, unit,
                el('button', { class: 'icon-btn', type: 'button', 'aria-label': 'Retirer cette ligne', onclick: () => row.remove() }, '×'));
            row.dataset.row = '1';
            rowsHost.append(row);
        };
        (dish ? dish.lines : []).forEach(addRow);

        const checkGroup = (name, labels, selected) => el('div', { class: 'checks' }, Object.entries(labels).map(([key, label]) =>
            el('label', { class: 'check' }, el('input', { type: 'checkbox', name, value: key, checked: selected.includes(key) }), label)));

        formDialog({
            title: dish ? 'Modifier « ' + dish.name + ' »' : 'Nouveau plat', wide: true,
            intro: 'Les quantités de la recette sont celles d\'UNE portion. Elles servent à décrémenter le stock et à calculer le coût.',
            children: [
                el('div', { class: 'field-row' },
                    field({ name: 'name', label: 'Nom', required: true, maxlength: 150, value: dish ? dish.name : '' }),
                    field({ name: 'price', label: 'Prix de vente (€)', type: 'number', required: true, min: 0, step: '0.01', value: dish ? dish.price : '' })),
                el('div', { class: 'field-row' },
                    field({ name: 'category', label: 'Catégorie', maxlength: 50, list: 'categories', value: dish && dish.category ? dish.category : '' }),
                    field({ name: 'imageUrl', label: "Adresse de l'image", maxlength: 255, value: dish && dish.imageUrl ? dish.imageUrl : '' })),
                field({ name: 'description', label: 'Description', type: 'textarea', maxlength: 500, value: dish && dish.description ? dish.description : '' }),
                el('div', { class: 'field' }, el('label', { class: 'check' },
                    el('input', { type: 'checkbox', name: 'active', checked: dish ? dish.active : true }), 'Plat actif (proposé au menu quand le stock le permet)')),
                el('h3', {}, 'Allergènes présents'), checkGroup('allergens', ALLERGENS, dish ? dish.allergens : []),
                el('h3', {}, 'Régimes compatibles'), checkGroup('diets', DIETS, dish ? dish.diets : []),
                el('h3', {}, 'Recette (par portion)'), rowsHost,
                el('button', { class: 'btn btn-outline btn-sm', type: 'button', onclick: () => addRow(null) }, '+ Ajouter un ingrédient')
            ],
            onSubmit: async (form) => {
                const lines = [...rowsHost.querySelectorAll('[data-row]')].map((row) => ({
                    ingredientId: Number(row.querySelector('select').value), quantity: Number(row.querySelector('input').value)
                }));
                const body = {
                    name: txt(form, 'name').trim(), description: orNull(txt(form, 'description')), price: num(form, 'price'),
                    imageUrl: orNull(txt(form, 'imageUrl')), category: orNull(txt(form, 'category')),
                    active: form.elements.active.checked,
                    allergens: new FormData(form).getAll('allergens'), diets: new FormData(form).getAll('diets'), lines
                };
                await api(dish ? '/api/dishes/' + dish.id : '/api/dishes', { method: dish ? 'PUT' : 'POST', body });
                toast(dish ? 'Plat mis à jour' : 'Plat créé');
                navigate(true);
            }
        });
    }

    async function deleteDish(dish) {
        if (!(await confirmDialog('Supprimer ce plat ?', '« ' + dish.name + ' » et sa recette seront supprimés. Les commandes passées ne sont pas modifiées.', 'Supprimer'))) return;
        await run(async () => {
            await api('/api/dishes/' + dish.id, { method: 'DELETE' });
            toast('Plat supprimé');
            navigate(true);
        });
    }

    async function viewDishes() {
        const [dishes, catalog] = await Promise.all([api('/api/dishes'), api('/api/stock')]);
        const host = el('div');
        const draw = () => {
            const q = dishState.q.trim().toLowerCase();
            const rows = dishes.filter((d) => !q || d.name.toLowerCase().includes(q)).map((d) => {
                const margin = d.price - d.cost;
                return el('tr', {},
                    el('td', {}, d.name, d.category ? el('span', { class: 'sub' }, d.category) : null),
                    el('td', { class: 'num' }, eur(d.price)), el('td', { class: 'num' }, eur(d.cost)),
                    el('td', { class: 'num ' + (margin < 0 ? 'neg' : '') }, eur(margin)),
                    el('td', {}, chips(d.allergens, ALLERGENS, 'chip-allergen')), el('td', {}, chips(d.diets, DIETS)),
                    el('td', {}, !d.active ? badge('Inactif') : d.available ? badge('Disponible', 'badge-ok') : badge('Stock insuffisant', 'badge-warn')),
                    el('td', { class: 'actions' },
                        el('button', { class: 'btn btn-outline btn-sm', type: 'button', onclick: () => openDishForm(d, catalog) }, 'Modifier'),
                        el('button', { class: 'btn btn-danger btn-sm', type: 'button', onclick: () => deleteDish(d) }, 'Supprimer')));
            });
            host.replaceChildren(el('section', { class: 'card' },
                table(['Plat', { label: 'Prix', num: true }, { label: 'Coût', num: true }, { label: 'Marge', num: true }, 'Allergènes', 'Régimes', 'État', ''],
                    rows.length ? rows : [emptyRow(8, dishes.length ? 'Aucun plat ne correspond.' : 'Aucun plat : créez le premier.')])));
        };
        draw();
        return el('div', {},
            pageHead('Plats & recettes', 'Fiches techniques, allergènes et disponibilité selon le stock.',
                el('button', { class: 'btn btn-primary', type: 'button', onclick: () => openDishForm(null, catalog) }, 'Nouveau plat')),
            el('div', { class: 'toolbar' },
                el('input', { type: 'search', placeholder: 'Rechercher un plat', 'aria-label': 'Rechercher un plat', value: dishState.q, oninput: (e) => { dishState.q = e.target.value; draw(); } })),
            host);
    }

    // ================================================================ FOURNISSEURS
    function openSupplierForm(supplier) {
        formDialog({
            title: supplier ? 'Modifier le fournisseur' : 'Nouveau fournisseur',
            children: [
                field({ name: 'name', label: 'Nom', required: true, maxlength: 150, value: supplier ? supplier.name : '' }),
                field({ name: 'email', label: 'E-mail', type: 'email', maxlength: 150, value: supplier && supplier.email ? supplier.email : '' }),
                el('div', { class: 'field-row' },
                    field({ name: 'phone', label: 'Téléphone', type: 'tel', maxlength: 30, value: supplier && supplier.phone ? supplier.phone : '' }),
                    field({ name: 'address', label: 'Adresse', maxlength: 255, value: supplier && supplier.address ? supplier.address : '' }))
            ],
            onSubmit: async (form) => {
                const body = { name: txt(form, 'name').trim(), email: orNull(txt(form, 'email')), phone: orNull(txt(form, 'phone')), address: orNull(txt(form, 'address')) };
                await api(supplier ? '/api/suppliers/' + supplier.id : '/api/suppliers', { method: supplier ? 'PUT' : 'POST', body });
                toast(supplier ? 'Fournisseur mis à jour' : 'Fournisseur créé');
                navigate(true);
            }
        });
    }

    async function deleteSupplier(supplier) {
        if (!(await confirmDialog('Supprimer ce fournisseur ?', '« ' + supplier.name + ' » sera supprimé. Impossible s\'il a encore des ingrédients.', 'Supprimer'))) return;
        await run(async () => {
            await api('/api/suppliers/' + supplier.id, { method: 'DELETE' });
            toast('Fournisseur supprimé');
            navigate(true);
        });
    }

    async function openIngredients(supplier) {
        const listHost = el('div');
        const load = async () => {
            const list = await api('/api/suppliers/' + supplier.id + '/ingredients');
            const rows = list.sort(byName('name')).map((i) => el('tr', {}, el('td', {}, i.name), el('td', {}, i.unit), el('td', { class: 'num' }, eur(i.unitPrice))));
            listHost.replaceChildren(table(['Ingrédient', 'Unité', { label: 'Prix unitaire', num: true }], rows.length ? rows : [emptyRow(3, 'Aucun ingrédient pour ce fournisseur.')]));
        };
        const err = el('p', { class: 'form-error', role: 'alert' });
        const form = el('form', { onsubmit: async (e) => {
            e.preventDefault();
            err.textContent = '';
            try {
                await api('/api/suppliers/' + supplier.id + '/ingredients', { method: 'POST', body: { name: txt(form, 'name').trim(), unit: txt(form, 'unit').trim(), unitPrice: num(form, 'unitPrice') } });
                toast('Ingrédient ajouté');
                form.reset();
                await load();
            } catch (e2) { if (!e2.silent) err.textContent = e2.message; }
        } },
            el('h3', {}, 'Ajouter un ingrédient'),
            el('div', { class: 'field-row' }, field({ name: 'name', label: 'Nom', required: true, maxlength: 150 }),
                field({ name: 'unit', label: 'Unité', required: true, maxlength: 20, list: 'units', placeholder: 'kg, L, pièce…' })),
            field({ name: 'unitPrice', label: 'Prix unitaire (€)', type: 'number', required: true, min: 0, step: '0.01' }),
            err, el('button', { class: 'btn btn-primary', type: 'submit' }, 'Ajouter'));
        await run(async () => {
            await load();
            openModal(el('div', { class: 'modal-box' }, el('h2', {}, 'Ingrédients : ' + supplier.name), listHost, form,
                el('div', { class: 'modal-actions' }, el('button', { class: 'btn btn-outline', type: 'button', onclick: () => { closeModal(); navigate(true); } }, 'Fermer'))), { wide: true });
        });
    }

    async function viewSuppliers() {
        const list = (await api('/api/suppliers')).sort(byName('name'));
        const rows = list.map((s) => el('tr', {},
            el('td', {}, s.name), el('td', {}, s.email || '—'), el('td', {}, s.phone || '—'), el('td', {}, s.address || '—'),
            el('td', { class: 'actions' },
                el('button', { class: 'btn btn-primary btn-sm', type: 'button', onclick: () => openIngredients(s) }, 'Ingrédients'),
                el('button', { class: 'btn btn-outline btn-sm', type: 'button', onclick: () => openSupplierForm(s) }, 'Modifier'),
                el('button', { class: 'btn btn-danger btn-sm', type: 'button', onclick: () => deleteSupplier(s) }, 'Supprimer'))));
        return el('div', {},
            pageHead('Fournisseurs', 'Fournisseurs et ingrédients rattachés, avec leur prix unitaire.',
                el('button', { class: 'btn btn-primary', type: 'button', onclick: () => openSupplierForm(null) }, 'Nouveau fournisseur')),
            el('section', { class: 'card' }, table(['Nom', 'E-mail', 'Téléphone', 'Adresse', ''], rows.length ? rows : [emptyRow(5, 'Aucun fournisseur : créez le premier.')])));
    }


    // ================================================================ UTILISATEURS (Dev 2 : F5)
    const ROLES = { ADMIN: 'Administrateur', CUISINIER: 'Cuisinier', CLIENT: 'Client' };

    function roleSelect(value) {
        return el('div', { class: 'field' },
            el('label', { for: 'f-role' }, 'Rôle', el('span', { class: 'req', 'aria-hidden': 'true' }, ' *')),
            el('select', { id: 'f-role', name: 'role', required: true },
                Object.entries(ROLES).map(([k, label]) => el('option', { value: k, selected: k === value }, label))));
    }

    function openUserForm(account) {
        formDialog({
            title: account ? 'Modifier le compte' : 'Nouveau compte',
            intro: account ? account.email : 'Créer un compte cuisinier ou administrateur.',
            children: account
                ? [field({ name: 'fullName', label: 'Nom complet', required: true, maxlength: 150, value: account.fullName }), roleSelect(account.role)]
                : [field({ name: 'fullName', label: 'Nom complet', required: true, maxlength: 150 }),
                    field({ name: 'email', label: 'E-mail', type: 'email', required: true, maxlength: 150 }),
                    field({ name: 'password', label: 'Mot de passe provisoire', type: 'password', required: true, help: '8 caractères minimum.' }),
                    roleSelect('CUISINIER')],
            onSubmit: async (form) => {
                const body = account
                    ? { fullName: txt(form, 'fullName').trim(), role: txt(form, 'role') }
                    : { fullName: txt(form, 'fullName').trim(), email: txt(form, 'email').trim(), password: txt(form, 'password'), role: txt(form, 'role') };
                await api(account ? '/api/users/' + account.id : '/api/users', { method: account ? 'PUT' : 'POST', body });
                toast(account ? 'Compte mis à jour' : 'Compte créé');
                navigate(true);
            }
        });
    }

    async function toggleUser(account) {
        if (account.enabled) {
            if (!(await confirmDialog('Désactiver ce compte ?', account.email + ' ne pourra plus se connecter. Ses commandes sont conservées.', 'Désactiver'))) return;
        }
        await run(async () => {
            if (account.enabled) await api('/api/users/' + account.id, { method: 'DELETE' });
            else await api('/api/users/' + account.id, { method: 'PUT', body: { enabled: true } });
            toast(account.enabled ? 'Compte désactivé' : 'Compte réactivé');
            navigate(true);
        });
    }

    async function viewUsers() {
        const list = (await api('/api/users')).sort(byName('fullName'));
        const rows = list.map((u) => {
            const self = user && user.id === u.id;
            return el('tr', {},
                el('td', {}, u.fullName, el('span', { class: 'sub' }, u.email)),
                el('td', {}, ROLES[u.role] || u.role),
                el('td', {}, u.enabled ? badge('Actif', 'badge-ok') : badge('Désactivé', 'badge-danger')),
                el('td', {}, when(u.createdAt)),
                el('td', { class: 'actions' },
                    el('button', { class: 'btn btn-outline btn-sm', type: 'button', onclick: () => openUserForm(u) }, 'Modifier'),
                    self ? null : el('button', { class: 'btn btn-sm ' + (u.enabled ? 'btn-danger' : 'btn-primary'), type: 'button', onclick: () => toggleUser(u) },
                        u.enabled ? 'Désactiver' : 'Réactiver')));
        });
        return el('div', {},
            pageHead('Utilisateurs', 'Comptes du personnel et des clients, avec leur rôle.',
                el('button', { class: 'btn btn-primary', type: 'button', onclick: () => openUserForm(null) }, 'Nouveau compte')),
            el('section', { class: 'card' }, table(['Nom', 'Rôle', 'État', 'Créé le', ''], rows.length ? rows : [emptyRow(5, 'Aucun utilisateur.')])));
    }

    // ================================================================ routeur
    const routes = {
        dashboard: { title: 'Tableau de bord', render: viewDashboard },
        orders: { title: 'Commandes', render: viewOrders },
        stock: { title: 'Stock', render: viewStock },
        dishes: { title: 'Plats & recettes', render: viewDishes },
        suppliers: { title: 'Fournisseurs', render: viewSuppliers },
        users: { title: 'Utilisateurs', render: viewUsers }
    };
    let navRun = 0;
    const currentRoute = () => { const key = location.hash.replace(/^#\/?/, ''); return routes[key] ? key : 'dashboard'; };

    async function navigate(soft = false) {
        const key = currentRoute();
        document.querySelectorAll('#nav a').forEach((a) => {
            if (a.dataset.route === key) a.setAttribute('aria-current', 'page'); else a.removeAttribute('aria-current');
        });
        document.title = routes[key].title + ' · ejr kitchen administration';
        const view = $('#view');
        const run_ = ++navRun;
        if (!soft) view.replaceChildren(el('p', { class: 'loading' }, 'Chargement…'));
        try {
            const node = await routes[key].render();
            if (run_ === navRun) view.replaceChildren(node);
        } catch (e) {
            if (run_ !== navRun || e.silent) return;
            view.replaceChildren(el('div', { class: 'error-box', role: 'alert' }, el('span', {}, e.message),
                el('button', { class: 'btn btn-outline', type: 'button', onclick: () => navigate() }, 'Réessayer')));
        }
    }
    window.addEventListener('hashchange', () => navigate());

    // ================================================================ connexion
    function showLogin(message = '') {
        $('#app').hidden = true;
        $('#login-screen').hidden = false;
        $('#login-error').textContent = message;
        $('#login-email').focus();
    }
    function showApp() {
        $('#login-screen').hidden = true;
        $('#app').hidden = false;
        $('#user-name').textContent = (user && (user.fullName || user.email)) || '';
        navigate();
    }
    function logout(message) {
        token = null;
        user = null;
        store.del(TOKEN_KEY);
        store.del(USER_KEY);
        closeModal();
        showLogin(message || '');
    }

    $('#login-form').addEventListener('submit', async (e) => {
        e.preventDefault();
        const error = $('#login-error');
        const button = $('#login-submit');
        error.textContent = '';
        const email = $('#login-email').value.trim();
        const password = $('#login-password').value;
        if (!email || !password) { error.textContent = 'Saisissez votre e-mail et votre mot de passe.'; return; }
        button.disabled = true;
        try {
            const auth = await api('/api/auth/login', { method: 'POST', body: { email, password }, auth: false });
            if (!auth.user || auth.user.role !== 'ADMIN') throw new ApiError(403, 'Ce compte n\'est pas administrateur.');
            token = auth.accessToken;
            user = auth.user;
            store.set(TOKEN_KEY, token);
            store.set(USER_KEY, JSON.stringify(user));
            $('#login-password').value = '';
            showApp();
        } catch (err) {
            error.textContent = err.status === 401 || err.status === 400 ? 'E-mail ou mot de passe incorrect.' : err.message;
        } finally {
            button.disabled = false;
        }
    });
    $('#logout').addEventListener('click', () => logout());

    // suggestions de saisie
    document.body.append(
        el('datalist', { id: 'units' }, ['kg', 'g', 'L', 'cL', 'pièce', 'boîte'].map((u) => el('option', { value: u }))),
        el('datalist', { id: 'categories' }, ['Entrée', 'Plat', 'Dessert', 'Boisson'].map((c) => el('option', { value: c }))));

    if (token && user && user.role === 'ADMIN') showApp(); else showLogin();
})();
