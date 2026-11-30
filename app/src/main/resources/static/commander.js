document.addEventListener('DOMContentLoaded', async () => {
    EJR.initLayout('commander');

    const MAX_RADIUS_KM = EJR.RESTAURANT.radiusMeters / 1000;

    const DIET_LABELS = {
        VEGETARIEN: 'Végétarien',
        VEGAN: 'Vegan',
        PESCETARIEN: 'Pescétarien',
        SANS_PORC: 'Sans porc'
    };

    const ALLERGEN_LABELS = {
        GLUTEN: 'Gluten',
        LACTOSE: 'Lactose',
        FRUITS_A_COQUE: 'Fruits à coque',
        ARACHIDES: 'Arachides',
        OEUFS: 'Œufs',
        SOJA: 'Soja',
        CRUSTACES: 'Crustacés',
        POISSON: 'Poisson'
    };

    const state = {
        dishes: [],
        activeCategory: 'ALL',
        selectedDietFilter: null,
        excludedAllergens: new Set(),
        recommendationsData: null,
        excludedByProfile: new Map(),
        hideIncompatible: true,
        prefs: EJR.getDeliveryPrefs(),
        draftMode: 'RETRAIT',
        draftLocation: null,
        draftValid: true,
        miniMap: null,
        pinMarker: null,
        routeLine: null,
        submitting: false
    };

    const $ = id => document.getElementById(id);

    // ---------- Utilitaires ----------
    function inferCategory(dish) {
        if (dish.categorie) return dish.categorie;
        const name = String(dish.nom || '').toLowerCase();
        if (name.includes('salade') || name.includes('soupe') || name.includes('entrée')) return 'Entrées & Salades';
        if (name.includes('tiramisu') || name.includes('gâteau') || name.includes('tarte') || name.includes('mousse') || name.includes('dessert')) return 'Desserts';
        return 'Plats';
    }

    function computeDistanceKm(lat1, lon1, lat2, lon2) {
        const R = 6371;
        const dLat = (lat2 - lat1) * Math.PI / 180;
        const dLon = (lon2 - lon1) * Math.PI / 180;
        const a = Math.sin(dLat / 2) ** 2
            + Math.cos(lat1 * Math.PI / 180) * Math.cos(lat2 * Math.PI / 180) * Math.sin(dLon / 2) ** 2;
        return Math.round(R * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a)) * 10) / 10;
    }

    function estimateMinutes(km) {
        return Math.max(15, Math.round(10 + km * 3.5));
    }

    function matchesActiveFilters(dish) {
        if (state.hideIncompatible && state.excludedByProfile.has(dish.id)) {
            return false;
        }
        if (state.selectedDietFilter) {
            const diets = Array.isArray(dish.regimes) ? dish.regimes : [];
            if (!diets.includes(state.selectedDietFilter)) return false;
        }
        if (state.excludedAllergens.size > 0) {
            const allergens = Array.isArray(dish.allergenes) ? dish.allergenes : [];
            for (const blocked of state.excludedAllergens) {
                if (allergens.includes(blocked)) return false;
            }
        }
        return true;
    }

    // ---------- Rendu F9b (Recommandations personnalisées) ----------
    function renderRecommendationsSlot() {
        const slot = $('f9-recommendations-slot');
        const data = state.recommendationsData;

        if (!EJR.getToken() || !data) {
            slot.className = 'f9-banner';
            slot.innerHTML = `
                <div>
                    <strong>Suggestions personnalisées &amp; filtres allergènes</strong>
                    <p>Connectez-vous et renseignez votre profil alimentaire pour filtrer automatiquement la carte.</p>
                </div>
                <a href="profil.html?redirect=commander.html" class="btn btn-outline" style="padding:0.5rem 1.1rem; font-size:0.84rem;">
                    Mon profil
                </a>
            `;
            return;
        }

        if (!data.profileConfigured) {
            slot.className = 'f9-banner';
            slot.innerHTML = `
                <div>
                    <strong>Personnalisez votre carte selon vos allergies</strong>
                    <p>Aucun régime ou allergène enregistré pour le moment. Configurez votre profil F9 en 10 secondes.</p>
                </div>
                <a href="profil.html" class="btn btn-primary" style="padding:0.5rem 1.1rem; font-size:0.84rem;">
                    Configurer mon profil
                </a>
            `;
            return;
        }

        const profileParts = [];
        if (data.dietType && data.dietType !== 'AUCUN') {
            profileParts.push(DIET_LABELS[data.dietType] || data.dietType);
        }
        if (data.excludedAllergens?.length) {
            const labels = data.excludedAllergens.map(a => ALLERGEN_LABELS[a] || a);
            profileParts.push(`Sans ${labels.join(', ')}`);
        }
        if (data.dislikedIngredients) {
            profileParts.push(`Évité : ${data.dislikedIngredients}`);
        }

        const excludedCount = data.excludedDishes?.length || 0;
        const topRecos = (data.recommendations || []).slice(0, 3);

        slot.className = 'f9-section';
        slot.innerHTML = `
            <div class="f9-section-head">
                <div>
                    <h2>Sélectionné pour vous (${Number(data.compatibleCount)}/${Number(data.totalAvailableDishes)} plats compatibles)</h2>
                    <p class="f9-section-sub">
                        ${profileParts.length ? `Profil actif : ${EJR.esc(profileParts.join(' · '))}` : 'Profil alimentaire actif'}
                    </p>
                </div>
                <div class="f9-head-actions">
                    ${excludedCount > 0 ? `
                        <button type="button"
                                id="toggle-hide-incompatible-btn"
                                class="f9-toggle-btn ${state.hideIncompatible ? 'active' : ''}">
                            ${state.hideIncompatible
                                ? `Plats incompatibles masqués (${excludedCount})`
                                : `Masquer les incompatibles (${excludedCount})`}
                        </button>
                    ` : ''}
                    <a href="profil.html" class="btn btn-outline btn-sm">Modifier mon profil</a>
                </div>
            </div>
            ${topRecos.length > 0 ? `
                <div class="reco-grid">
                    ${topRecos.map(item => `
                        <article class="reco-card">
                            <div class="reco-card-top">
                                <img class="reco-card-thumb"
                                     src="${EJR.esc(EJR.getDishPhoto(item.dish))}"
                                     alt="${EJR.esc(item.dish.nom)}"
                                     loading="lazy">
                                <div>
                                    <h3 class="reco-card-title">${EJR.esc(item.dish.nom)}</h3>
                                    <div class="reco-reasons">
                                        ${(item.reasons || []).map(r => `<span class="reco-reason-pill">${EJR.esc(r)}</span>`).join('')}
                                    </div>
                                </div>
                            </div>
                            <div class="reco-card-foot">
                                <strong>${EJR.formatPrice(item.dish.prix)}</strong>
                                <button type="button" class="btn-add-mini" data-add-dish="${Number(item.dish.id)}">
                                    + Ajouter
                                </button>
                            </div>
                        </article>
                    `).join('')}
                </div>
            ` : `
                <p style="margin:0; color:var(--muted); font-size:0.9rem;">
                    Aucun plat disponible ne correspond exactement à tous vos critères aujourd'hui.
                </p>
            `}
        `;
    }

    function syncFilterBarUi() {
        document.querySelectorAll('#diet-filter-bar button[data-filter-diet]').forEach(btn => {
            btn.classList.toggle('active', state.selectedDietFilter === btn.dataset.filterDiet);
        });
        document.querySelectorAll('#diet-filter-bar button[data-exclude-allergen]').forEach(btn => {
            btn.classList.toggle('active', state.excludedAllergens.has(btn.dataset.excludeAllergen));
        });
        const hasManualFilter = Boolean(state.selectedDietFilter || state.excludedAllergens.size > 0);
        $('reset-diet-filters-btn')?.classList.toggle('hidden', !hasManualFilter);
    }

    // ---------- Rendu du menu & des catégories ----------
    function renderCategoryTabs() {
        const categories = [...new Set(state.dishes.map(inferCategory))];
        const tabs = [
            { id: 'ALL', label: 'Toute la carte' },
            ...categories.map(c => ({ id: c, label: c }))
        ];

        if (state.activeCategory !== 'ALL' && !categories.includes(state.activeCategory)) {
            state.activeCategory = 'ALL';
        }

        $('category-tabs').innerHTML = tabs.map(t => `
            <button type="button"
                    class="cat-tab ${state.activeCategory === t.id ? 'active' : ''}"
                    data-category="${EJR.esc(t.id)}">
                ${EJR.esc(t.label)}
            </button>
        `).join('');
    }

    function renderDishTags(plat) {
        const tags = [];
        const exclusionReasons = state.excludedByProfile.get(plat.id);

        if (exclusionReasons?.length) {
            tags.push(`<span class="tag-warning">⚠ ${EJR.esc(exclusionReasons[0])}</span>`);
        }

        (plat.regimes || []).slice(0, 2).forEach(code => {
            if (DIET_LABELS[code]) {
                tags.push(`<span class="tag-diet">${EJR.esc(DIET_LABELS[code])}</span>`);
            }
        });

        if (plat.allergenes?.length) {
            const labels = plat.allergenes.map(a => ALLERGEN_LABELS[a] || a);
            tags.push(`<span class="tag-allergen">Allergènes : ${EJR.esc(labels.join(', '))}</span>`);
        }

        return tags.length ? `<div class="bao-card-tags">${tags.join('')}</div>` : '';
    }

    function renderMenu() {
        const container = $('menu-sections');
        if (state.dishes.length === 0) {
            container.innerHTML = '<p style="color:var(--muted); padding:2rem 0;">Aucun plat disponible en stock pour le moment.</p>';
            return;
        }

        const visibleDishes = state.dishes.filter(matchesActiveFilters);
        const groups = new Map();
        for (const dish of visibleDishes) {
            const cat = inferCategory(dish);
            if (state.activeCategory !== 'ALL' && cat !== state.activeCategory) continue;
            if (!groups.has(cat)) groups.set(cat, []);
            groups.get(cat).push(dish);
        }

        if (groups.size === 0) {
            container.innerHTML = `
                <div style="padding:2.5rem 0; text-align:center;">
                    <p style="color:var(--muted); margin:0 0 1rem;">Aucun plat ne correspond aux filtres sélectionnés.</p>
                    <button type="button" id="clear-all-filters-inline" class="btn btn-outline btn-sm">
                        Afficher toute la carte
                    </button>
                </div>
            `;
            return;
        }

        container.innerHTML = [...groups.entries()].map(([cat, list]) => `
            <section class="menu-section">
                <h2 class="menu-section-title">${EJR.esc(cat)}</h2>
                <div class="bao-grid">
                    ${list.map(plat => {
                        const incompatible = state.excludedByProfile.has(plat.id);
                        return `
                            <article class="bao-card ${plat.disponible ? '' : 'unavailable'} ${incompatible ? 'incompatible-profile' : ''}">
                                <div class="bao-card-info">
                                    <h3 class="bao-card-title">${EJR.esc(plat.nom)}</h3>
                                    <p class="bao-card-desc">${EJR.esc(plat.description)}</p>
                                    ${renderDishTags(plat)}
                                    <div class="bao-card-bottom">
                                        <span class="bao-card-price">${EJR.formatPrice(plat.prix)}</span>
                                        <button type="button"
                                                class="btn-add-mini"
                                                data-add-dish="${Number(plat.id)}"
                                                ${plat.disponible ? '' : 'disabled'}>
                                            ${plat.disponible ? '+ Ajouter' : 'Indisponible'}
                                        </button>
                                    </div>
                                </div>
                                <img class="bao-card-img"
                                     src="${EJR.esc(EJR.getDishPhoto(plat))}"
                                     alt="${EJR.esc(plat.nom)}"
                                     loading="lazy">
                            </article>
                        `;
                    }).join('')}
                </div>
            </section>
        `).join('');
    }

    // ---------- Barre inférieure réductible & indicateurs de mode ----------
    function setBottomBarCollapsed(collapsed) {
        $('order-bottom-bar')?.classList.toggle('hidden', collapsed);
        $('expand-bottom-bar-btn')?.classList.toggle('hidden', !collapsed);
        document.body.classList.toggle('bar-collapsed', collapsed);
        sessionStorage.setItem('ejr_bar_collapsed', collapsed ? '1' : '0');
    }

    function syncModeIndicators() {
        const isDelivery = state.prefs.fulfillmentType === 'LIVRAISON';
        const km = computeDistanceKm(EJR.RESTAURANT.lat, EJR.RESTAURANT.lng, state.prefs.lat, state.prefs.lng);
        const icon = isDelivery ? '🛵' : '🛍';
        const fullLabel = isDelivery
            ? `Livraison — ${state.prefs.address}`
            : 'À emporter — Paris Marais';

        $('change-mode-top-btn').textContent = isDelivery
            ? 'Livraison · Modifier'
            : 'À emporter · Modifier';

        $('bottom-mode-icon').textContent = icon;
        $('fab-mode-icon').textContent = icon;

        const labelEl = $('bottom-mode-label');
        labelEl.textContent = fullLabel;
        labelEl.title = fullLabel;

        $('expand-bottom-bar-btn').title = `${fullLabel} — Cliquer pour afficher le bandeau`;

        $('bottom-eta-label').textContent = isDelivery
            ? `~${estimateMinutes(km)} min · ${km.toFixed(1)} km`
            : 'Dès que possible (~15 min)';
    }

    function syncBottomCart() {
        const items = EJR.loadCart();
        const count = items.reduce((s, i) => s + i.quantity, 0);
        const total = items.reduce((s, i) => s + i.prix * i.quantity, 0);
        $('bottom-cart-count').textContent = String(count);
        $('bottom-cart-total').textContent = EJR.formatPrice(total);

        const fabBadge = $('fab-cart-badge');
        if (fabBadge) {
            fabBadge.textContent = String(count);
            fabBadge.classList.toggle('hidden', count === 0);
        }
    }

    // ---------- Modale Bao Family + Mini-carte Leaflet ----------
    function ensureMiniMap() {
        if (state.miniMap || typeof L === 'undefined') return;
        state.miniMap = L.map('modal-mini-map').setView([EJR.RESTAURANT.lat, EJR.RESTAURANT.lng], 12);
        L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
            attribution: '&copy; OpenStreetMap'
        }).addTo(state.miniMap);

        L.marker([EJR.RESTAURANT.lat, EJR.RESTAURANT.lng])
            .addTo(state.miniMap)
            .bindPopup(`<strong>${EJR.esc(EJR.RESTAURANT.name)}</strong>`);

        L.circle([EJR.RESTAURANT.lat, EJR.RESTAURANT.lng], {
            radius: EJR.RESTAURANT.radiusMeters,
            color: '#c84b31',
            fillOpacity: 0.07
        }).addTo(state.miniMap);

        state.miniMap.on('click', e => {
            const label = `Point sélectionné (${e.latlng.lat.toFixed(4)}, ${e.latlng.lng.toFixed(4)})`;
            $('modal-address').value = label;
            setDraftLocation(e.latlng.lat, e.latlng.lng, label, true);
        });
    }

    function setDraftLocation(lat, lng, address, fromMapClick = false) {
        state.draftLocation = { lat, lng, address };
        const km = computeDistanceKm(EJR.RESTAURANT.lat, EJR.RESTAURANT.lng, lat, lng);
        const inZone = km <= MAX_RADIUS_KM;
        state.draftValid = inZone;

        if (state.miniMap) {
            if (state.pinMarker) state.pinMarker.setLatLng([lat, lng]);
            else state.pinMarker = L.marker([lat, lng]).addTo(state.miniMap);
            state.pinMarker.bindPopup(EJR.esc(address));

            const pts = [[EJR.RESTAURANT.lat, EJR.RESTAURANT.lng], [lat, lng]];
            if (state.routeLine) state.routeLine.setLatLngs(pts);
            else state.routeLine = L.polyline(pts, { color: '#c84b31', dashArray: '6, 6' }).addTo(state.miniMap);
        }

        const statusEl = $('modal-zone-status');
        const note = fromMapClick ? 'Point enregistré sur la carte · ' : '';
        if (inZone) {
            statusEl.textContent = `${note}Zone OK : ${km.toFixed(1)} km (~${estimateMinutes(km)} min)`;
            statusEl.className = 'zone-status valid';
        } else {
            statusEl.textContent = `Hors zone (${km.toFixed(1)} km > ${MAX_RADIUS_KM} km max) — rapprochez votre adresse.`;
            statusEl.className = 'zone-status invalid';
        }
        updateModalValidateBtn();
    }

    function updateModalValidateBtn() {
        $('modal-validate-btn').disabled = state.draftMode === 'LIVRAISON' && !state.draftValid;
    }

    function switchModalMode(mode) {
        state.draftMode = mode;
        $('tab-retrait').classList.toggle('active', mode === 'RETRAIT');
        $('tab-livraison').classList.toggle('active', mode === 'LIVRAISON');
        $('modal-retrait-box').classList.toggle('hidden', mode !== 'RETRAIT');
        $('modal-livraison-box').classList.toggle('hidden', mode !== 'LIVRAISON');

        if (mode === 'LIVRAISON') {
            ensureMiniMap();
            setTimeout(() => {
                state.miniMap?.invalidateSize();
                if (state.draftLocation) {
                    setDraftLocation(state.draftLocation.lat, state.draftLocation.lng, state.draftLocation.address);
                    state.miniMap?.setView([state.draftLocation.lat, state.draftLocation.lng], 13);
                }
            }, 60);
        }
        updateModalValidateBtn();
    }

    function openModeModal() {
        state.draftMode = state.prefs.fulfillmentType;
        state.draftLocation = {
            lat: state.prefs.lat,
            lng: state.prefs.lng,
            address: state.prefs.address
        };
        $('modal-address').value = state.prefs.address || '';
        $('modal-instructions').value = state.prefs.instructions || '';
        $('order-mode-modal').classList.remove('hidden');
        switchModalMode(state.draftMode);
    }

    function closeModeModal() {
        $('order-mode-modal').classList.add('hidden');
    }

    async function geocodeInputAddress() {
        const query = $('modal-address').value.trim();
        if (!query) return;
        const statusEl = $('modal-zone-status');
        statusEl.className = 'zone-status';
        statusEl.textContent = 'Recherche de votre adresse...';
        try {
            const res = await fetch(`https://nominatim.openstreetmap.org/search?format=json&limit=1&q=${encodeURIComponent(query)}`);
            const data = await res.json();
            if (!data.length) {
                statusEl.textContent = 'Adresse introuvable — cliquez directement sur la carte.';
                return;
            }
            const lat = Number(data[0].lat);
            const lng = Number(data[0].lon);
            $('modal-address').value = data[0].display_name;
            setDraftLocation(lat, lng, data[0].display_name);
            state.miniMap?.setView([lat, lng], 14);
        } catch {
            statusEl.textContent = 'Géocodage indisponible — cliquez directement sur la carte.';
        }
    }

    function geolocateBrowser() {
        const statusEl = $('modal-zone-status');
        if (!navigator.geolocation) {
            statusEl.className = 'zone-status invalid';
            statusEl.textContent = 'Géolocalisation non prise en charge par ce navigateur.';
            return;
        }
        const btn = $('modal-geolocate-btn');
        btn.disabled = true;
        btn.textContent = 'Localisation en cours...';
        statusEl.className = 'zone-status';
        statusEl.textContent = 'Récupération de votre position GPS...';

        navigator.geolocation.getCurrentPosition(async pos => {
            const lat = pos.coords.latitude;
            const lng = pos.coords.longitude;
            let label = `Ma position (${lat.toFixed(4)}, ${lng.toFixed(4)})`;
            try {
                const res = await fetch(`https://nominatim.openstreetmap.org/reverse?format=json&lat=${lat}&lon=${lng}`);
                const data = await res.json();
                if (data?.display_name) label = data.display_name;
            } catch {
                // On garde les coordonnées si le géocodage inverse échoue
            }
            $('modal-address').value = label;
            setDraftLocation(lat, lng, label);
            state.miniMap?.setView([lat, lng], 14);
            btn.disabled = false;
            btn.textContent = '⌖ Me géolocaliser';
        }, () => {
            statusEl.className = 'zone-status invalid';
            statusEl.textContent = 'Autorisation refusée — saisissez votre adresse ou cliquez sur la carte.';
            btn.disabled = false;
            btn.textContent = '⌖ Me géolocaliser';
        }, { enableHighAccuracy: true, timeout: 8000 });
    }

    // ---------- Chargement & rafraîchissement menu + recommandations ----------
    async function loadMenuAndRecommendations() {
        try {
            const menuPromise = EJR.api('/api/customer/menu');
            const recoPromise = EJR.getToken()
                ? EJR.api('/api/customer/recommendations').catch(err => {
                    if (err.status === 401) EJR.clearSession();
                    return null;
                })
                : Promise.resolve(null);

            const [dishes, recos] = await Promise.all([menuPromise, recoPromise]);
            state.dishes = dishes;
            state.recommendationsData = recos;
            state.excludedByProfile = new Map(
                (recos?.excludedDishes || []).map(e => [e.dishId, e.exclusionReasons || []])
            );

            renderRecommendationsSlot();
            syncFilterBarUi();
            renderCategoryTabs();
            renderMenu();
        } catch (err) {
            $('menu-sections').innerHTML = `<p style="color:var(--danger); padding:2rem 0;">Impossible de charger la carte : ${EJR.esc(err.message)}</p>`;
        }
    }

    // ---------- Validation de commande ----------
    async function submitCheckout() {
        if (state.submitting) return;
        const items = EJR.loadCart();
        if (items.length === 0) return;

        if (!EJR.getToken()) {
            EJR.closeCart();
            EJR.toast('Connectez-vous pour valider votre commande');
            setTimeout(() => {
                location.href = 'profil.html?redirect=commander.html%3Fcheckout%3D1';
            }, 700);
            return;
        }

        const isDelivery = state.prefs.fulfillmentType === 'LIVRAISON';
        if (isDelivery) {
            const km = computeDistanceKm(EJR.RESTAURANT.lat, EJR.RESTAURANT.lng, state.prefs.lat, state.prefs.lng);
            if (km > MAX_RADIUS_KM) {
                EJR.closeCart();
                openModeModal();
                EJR.toast('Adresse hors zone de livraison (15 km max)');
                return;
            }
        }

        state.submitting = true;
        const btn = $('drawer-checkout-btn');
        if (btn) {
            btn.disabled = true;
            btn.textContent = 'Envoi en cuisine...';
        }

        try {
            const order = await EJR.api('/api/orders', {
                method: 'POST',
                body: JSON.stringify({
                    fulfillmentType: state.prefs.fulfillmentType,
                    items: items.map(i => ({ dishId: i.id, quantity: i.quantity }))
                })
            });

            if (isDelivery) {
                const fullAddress = state.prefs.instructions
                    ? `${state.prefs.address} — ${state.prefs.instructions}`.slice(0, 255)
                    : state.prefs.address.slice(0, 255);

                await EJR.api('/api/customer/deliveries', {
                    method: 'POST',
                    body: JSON.stringify({
                        orderId: order.id,
                        address: fullAddress,
                        latitude: state.prefs.lat,
                        longitude: state.prefs.lng
                    })
                });
            }

            EJR.clearCart();
            EJR.closeCart();
            $('order-confirm-title').textContent = `Commande #${order.id} envoyée en cuisine !`;
            $('order-confirm-sub').textContent = isDelivery
                ? `Livraison prévue vers ${state.prefs.address} (${EJR.formatPrice(order.total)}).`
                : `Retrait sur place au 12 Rue des Archives (${EJR.formatPrice(order.total)}).`;
            $('order-confirm-link').href = `suivi.html?orderId=${order.id}`;
            $('order-confirm-banner').classList.remove('hidden');
            window.scrollTo({ top: 0, behavior: 'smooth' });

            // Rafraîchit immédiatement le menu pour refléter le stock mis à jour
            await loadMenuAndRecommendations();
        } catch (err) {
            if (err.status === 401) {
                EJR.clearSession();
                EJR.toast('Session expirée — reconnectez-vous');
                location.href = 'profil.html?redirect=commander.html%3Fcheckout%3D1';
            } else {
                EJR.toast(`Erreur : ${err.message}`);
                await loadMenuAndRecommendations();
            }
        } finally {
            state.submitting = false;
            if (btn) {
                btn.textContent = 'Valider la commande';
                btn.disabled = EJR.loadCart().length === 0;
            }
        }
    }

    // ---------- Événements ----------
    $('category-tabs').addEventListener('click', e => {
        const tab = e.target.closest('button[data-category]');
        if (!tab) return;
        state.activeCategory = tab.dataset.category;
        renderCategoryTabs();
        renderMenu();
    });

    $('diet-filter-bar').addEventListener('click', e => {
        const dietBtn = e.target.closest('button[data-filter-diet]');
        if (dietBtn) {
            const code = dietBtn.dataset.filterDiet;
            state.selectedDietFilter = state.selectedDietFilter === code ? null : code;
            syncFilterBarUi();
            renderMenu();
            return;
        }
        const allergenBtn = e.target.closest('button[data-exclude-allergen]');
        if (allergenBtn) {
            const code = allergenBtn.dataset.excludeAllergen;
            if (state.excludedAllergens.has(code)) state.excludedAllergens.delete(code);
            else state.excludedAllergens.add(code);
            syncFilterBarUi();
            renderMenu();
            return;
        }
        if (e.target.closest('#reset-diet-filters-btn')) {
            state.selectedDietFilter = null;
            state.excludedAllergens.clear();
            syncFilterBarUi();
            renderMenu();
        }
    });

    document.addEventListener('click', e => {
        const addBtn = e.target.closest('button[data-add-dish]');
        if (addBtn) {
            const dish = state.dishes.find(p => p.id === Number(addBtn.dataset.addDish));
            if (dish) EJR.addToCart(dish);
            return;
        }
        if (e.target.closest('#toggle-hide-incompatible-btn')) {
            state.hideIncompatible = !state.hideIncompatible;
            renderRecommendationsSlot();
            renderMenu();
            return;
        }
        if (e.target.closest('#clear-all-filters-inline')) {
            state.selectedDietFilter = null;
            state.excludedAllergens.clear();
            state.hideIncompatible = false;
            state.activeCategory = 'ALL';
            syncFilterBarUi();
            renderRecommendationsSlot();
            renderCategoryTabs();
            renderMenu();
        }
    });

    $('collapse-bottom-bar-btn').addEventListener('click', () => setBottomBarCollapsed(true));
    $('expand-bottom-bar-btn').addEventListener('click', () => setBottomBarCollapsed(false));

    $('change-mode-top-btn').addEventListener('click', openModeModal);
    $('bottom-mode-btn').addEventListener('click', openModeModal);
    $('bottom-cart-btn').addEventListener('click', () => EJR.openCart());
    $('close-modal-btn').addEventListener('click', closeModeModal);
    $('order-mode-modal').addEventListener('click', e => {
        if (e.target === $('order-mode-modal')) closeModeModal();
    });

    $('tab-retrait').addEventListener('click', () => switchModalMode('RETRAIT'));
    $('tab-livraison').addEventListener('click', () => switchModalMode('LIVRAISON'));
    $('modal-search-btn').addEventListener('click', geocodeInputAddress);
    $('modal-address').addEventListener('keydown', e => {
        if (e.key === 'Enter') {
            e.preventDefault();
            geocodeInputAddress();
        }
    });
    $('modal-geolocate-btn').addEventListener('click', geolocateBrowser);

    $('modal-validate-btn').addEventListener('click', () => {
        const nextPrefs = {
            fulfillmentType: state.draftMode,
            address: ($('modal-address').value.trim() || state.draftLocation?.address || state.prefs.address),
            lat: state.draftLocation?.lat ?? state.prefs.lat,
            lng: state.draftLocation?.lng ?? state.prefs.lng,
            instructions: $('modal-instructions').value.trim()
        };
        state.prefs = nextPrefs;
        EJR.saveDeliveryPrefs(nextPrefs);
        syncModeIndicators();
        closeModeModal();
        EJR.toast(nextPrefs.fulfillmentType === 'LIVRAISON'
            ? 'Mode Livraison enregistré'
            : 'Mode À emporter enregistré');
    });

    window.addEventListener('ejr:cart-changed', syncBottomCart);
    window.addEventListener('ejr:checkout-requested', submitCheckout);

    // Recharge automatiquement le menu si l'admin a modifié le stock pendant que l'onglet était en arrière-plan
    document.addEventListener('visibilitychange', () => {
        if (!document.hidden) {
            loadMenuAndRecommendations();
        }
    });

    // ---------- Chargement initial ----------
    syncModeIndicators();
    syncBottomCart();
    setBottomBarCollapsed(sessionStorage.getItem('ejr_bar_collapsed') === '1');
    await loadMenuAndRecommendations();

    const params = new URLSearchParams(location.search);
    if (params.get('checkout') === '1') {
        EJR.openCart();
    } else if (!sessionStorage.getItem('ejr_mode_prompted')) {
        sessionStorage.setItem('ejr_mode_prompted', '1');
        openModeModal();
    }
});