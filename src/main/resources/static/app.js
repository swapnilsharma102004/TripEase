"use strict";

const byId = (id) => document.getElementById(id);
const percent = encodeURIComponent;
const amount = new Intl.NumberFormat(undefined, { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const views = [...document.querySelectorAll(".view")];
const nav = [...document.querySelectorAll(".main-nav a")];
const historyForm = byId("history-form");
const historyResults = byId("history-results");
const adminStorageKey = "tripease-admin-basic";
let adminPrompt;
const state = {
    cabs: null,
    cabError: "",
    cabRequest: 0,
    receipt: null,
    lookup: null,
    historyMode: "lookup",
    history: null,
    historyRequest: 0,
    customer: null,
    driver: null,
    tripUpdates: new Set()
};

// Escape API content before inserting it into HTML templates.
function escapeHtml(value) {
    return String(value ?? "").replace(/[&<>"']/g, (char) => ({
        "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
    })[char]);
}

function icon(name) {
    return `<svg class="icon" aria-hidden="true"><use href="#i-${name}"></use></svg>`;
}

function setApiStatus(status) {
    byId("api-status").dataset.state = status;
    byId("api-label").textContent = { checking: "Checking API", live: "API Live", offline: "API unavailable" }[status];
}

function needsAdmin(url, method) {
    const target = new URL(url, window.location.href);
    if (target.origin !== window.location.origin) return false;
    if (method === "PUT" && /^\/booking\/[^/]+\/cancel$/.test(target.pathname)) return false;
    const prefix = { DELETE: "/customer", PUT: "/booking", PATCH: "/cab", POST: "/driver" }[method];
    return Boolean(prefix && (target.pathname === prefix || target.pathname.startsWith(`${prefix}/`)));
}

function savedAdminHeader() {
    try { return sessionStorage.getItem(adminStorageKey); } catch { return null; }
}

function saveAdminHeader(header) {
    try {
        if (header) sessionStorage.setItem(adminStorageKey, header);
        else sessionStorage.removeItem(adminStorageKey);
    } catch { /* Private browsing may limit session storage. */ }
}

// Concurrent admin actions share one prompt. Only accepted credentials are saved.
function promptForAdmin() {
    if (adminPrompt) return adminPrompt;
    const dialog = byId("admin-dialog");
    const form = byId("admin-form");
    const cancel = byId("admin-cancel");
    adminPrompt = new Promise((resolve) => {
        let header = null;
        const submit = (event) => {
            event.preventDefault();
            const fields = new FormData(form);
            const bytes = new TextEncoder().encode(`${fields.get("username")}:${fields.get("password")}`);
            const encoded = btoa(Array.from(bytes, (byte) => String.fromCharCode(byte)).join(""));
            header = `Basic ${encoded}`;
            dialog.close();
        };
        const close = () => dialog.close();
        form.reset();
        dialog.showModal();
        form.addEventListener("submit", submit);
        cancel.addEventListener("click", close);
        dialog.addEventListener("close", () => {
            form.removeEventListener("submit", submit);
            cancel.removeEventListener("click", close);
            form.reset();
            resolve(header);
        }, { once: true });
    }).finally(() => { adminPrompt = undefined; });
    return adminPrompt;
}

// Normalizes backend errors, network failures, and empty success responses.
async function apiRequest(url, { method = "GET", body } = {}) {
    const headers = { Accept: "application/json" };
    if (body !== undefined) headers["Content-Type"] = "application/json";
    if (needsAdmin(url, method)) {
        const authorization = savedAdminHeader() || await promptForAdmin();
        if (!authorization) throw new Error("Admin sign-in cancelled.");
        headers.Authorization = authorization;
        // Spring Security omits the browser Basic Auth challenge for XHR-style requests.
        headers["X-Requested-With"] = "XMLHttpRequest";
    }
    let response;
    let raw;
    try {
        response = await fetch(url, {
            method,
            cache: "no-store",
            headers,
            body: body === undefined ? undefined : JSON.stringify(body)
        });
        raw = response.status === 204 ? "" : await response.text();
    } catch {
        setApiStatus("offline");
        throw new Error("Could not reach TripEase. Check that the server is running and try again.");
    }

    let data = null;
    if (raw.trim()) {
        try {
            data = JSON.parse(raw);
        } catch {
            if (response.ok) {
                setApiStatus("offline");
                throw new Error("TripEase returned an unexpected response.");
            }
        }
    }

    // A normal 4xx response still confirms the API is reachable.
    setApiStatus(response.status >= 500 ? "offline" : "live");
    if (response.status === 401 || response.status === 403) {
        if (headers.Authorization === savedAdminHeader()) saveAdminHeader(null);
        throw new Error(response.status === 401
            ? "Admin sign-in failed. Check your username and password, then try again."
            : "Access denied. Sign in with an admin account and try again.");
    }
    if (headers.Authorization && response.status < 500) saveAdminHeader(headers.Authorization);
    if (!response.ok) {
        const error = new Error(data?.message || data?.detail || data?.error ||
            `Request failed (HTTP ${response.status}).`);
        error.fields = data?.validationErrors || {};
        throw error;
    }
    return data;
}

function toast(message, kind = "success") {
    const host = byId("toasts");
    const item = document.createElement("div");
    item.className = "toast";
    item.dataset.kind = kind;
    item.innerHTML = `${icon(kind === "error" ? "alert" : "check")}
        <span>${escapeHtml(message)}</span>
        <button type="button" aria-label="Dismiss notification">${icon("close")}</button>`;
    item.querySelector("button").addEventListener("click", () => item.remove());
    host.append(item);
    while (host.childElementCount > 4) host.firstElementChild.remove();
    window.setTimeout(() => item.remove(), 6500);
}

function showFormError(form, error) {
    const target = form.querySelector(".form-error");
    form.querySelectorAll("[aria-invalid]").forEach((input) => input.removeAttribute("aria-invalid"));
    target.hidden = !error;
    target.textContent = error ? [error.message, ...Object.values(error.fields || {})].join("\n") : "";
    if (error) {
        Object.keys(error.fields || {}).forEach((field) => {
            form.elements.namedItem(field)?.setAttribute("aria-invalid", "true");
        });
    }
}

async function withButton(button, handler) {
    if (!button || button.disabled || button.dataset.busy) return;
    const spinner = document.createElement("span");
    spinner.className = "spinner";
    spinner.setAttribute("aria-hidden", "true");
    button.prepend(spinner);
    button.dataset.busy = "true";
    button.disabled = true;
    button.setAttribute("aria-busy", "true");
    try {
        await handler();
    } finally {
        spinner.remove();
        button.disabled = false;
        delete button.dataset.busy;
        button.removeAttribute("aria-busy");
    }
}

// Form submission keeps native constraints and shows server errors next to the fields.
function bindForm(id, handler) {
    const form = byId(id);
    form.addEventListener("submit", (event) => {
        event.preventDefault();
        if (form.dataset.busy) return;
        const button = event.submitter || form.querySelector('button[type="submit"]');
        void withButton(button, async () => {
            form.dataset.busy = "true";
            const dialog = form.closest("dialog");
            if (dialog) dialog.dataset.busy = "true";
            showFormError(form, null);
            try {
                const data = Object.fromEntries(new FormData(form).entries());
                await handler(data, form);
            } catch (error) {
                showFormError(form, error);
                toast(error.message, "error");
            } finally {
                delete form.dataset.busy;
                if (dialog) delete dialog.dataset.busy;
            }
        });
    });
}

function emptyState(symbol, title, detail = "") {
    return `<div class="empty">${icon(symbol)}<strong>${escapeHtml(title)}</strong>
        ${detail ? `<span>${escapeHtml(detail)}</span>` : ""}</div>`;
}

function setView({ focus = false } = {}) {
    const id = window.location.hash.slice(1);
    const active = views.find((view) => view.id === id) || views[0];
    views.forEach((view) => { view.hidden = view !== active; });
    nav.forEach((link) => {
        if (link.hash === `#${active.id}`) link.setAttribute("aria-current", "page");
        else link.removeAttribute("aria-current");
    });
    if (focus) {
        byId("main").focus({ preventScroll: true });
        window.scrollTo(0, 0);
    }
    if (["overview", "book", "cabs"].includes(active.id)) void refreshCabs();
}

function setTheme(theme) {
    document.documentElement.dataset.theme = theme;
    const button = byId("theme-toggle");
    const dark = theme === "dark";
    button.innerHTML = icon(dark ? "sun" : "moon");
    button.setAttribute("aria-label", `Switch to ${dark ? "light" : "dark"} theme`);
    button.title = button.getAttribute("aria-label");
}

function initializeTheme() {
    let saved;
    try { saved = localStorage.getItem("tripease-theme"); } catch { /* Storage may be disabled. */ }
    setTheme(saved === "light" ? "light" : "dark");
    byId("theme-toggle").addEventListener("click", () => {
        const theme = document.documentElement.dataset.theme === "dark" ? "light" : "dark";
        setTheme(theme);
        try { localStorage.setItem("tripease-theme", theme); } catch { /* Keep the in-page choice. */ }
    });
}

function statusBadge(status) {
    const label = {
        COMPLETED: "Completed", CANCELLED: "Cancelled", IN_PROGRESS: "In progress",
        online: "Online", offline: "Offline"
    }[status] || "Unknown";
    return `<span class="badge" data-status="${escapeHtml(status)}">${label}</span>`;
}

function formatAmount(value) {
    return value == null || !Number.isFinite(Number(value)) ? "—" : amount.format(Number(value));
}

function cabCard(cab, withToggle = false) {
    return `<article class="panel cab-card">
        <header><span class="tile-icon mint">${icon("cab")}</span><div>
            <h3>${escapeHtml(cab.cabModel)}</h3><p>${escapeHtml(cab.cabNumber)} · Cab #${escapeHtml(cab.cabId)}</p>
        </div>${statusBadge(cab.available ? "online" : "offline")}</header>
        <dl class="detail-grid"><div><dt>Rate per km</dt><dd>${formatAmount(cab.perKmRate)}</dd></div>
        <div><dt>Driver</dt><dd>${escapeHtml(cab.driver?.name || "Unassigned")}</dd></div></dl>
        ${withToggle ? `<button type="button" class="button secondary" data-cab-toggle="${escapeHtml(cab.cabId)}"
            data-available="${!cab.available}">${cab.available ? "Take offline" : "Bring online"}</button>` : ""}
    </article>`;
}

function renderCabs() {
    const preview = byId("cab-preview");
    const list = byId("cab-list");
    byId("cab-count").textContent = state.cabs?.length ?? "—";
    if (state.cabError || !state.cabs) {
        const markup = state.cabError
            ? emptyState("alert", "Could not load cabs", state.cabError)
            : emptyState("cab", "Loading available cabs");
        preview.innerHTML = list.innerHTML = markup;
        return;
    }
    if (state.cabs.length === 0) {
        const markup = emptyState("cab", "No cabs available", "Refresh the list to check again.");
        preview.innerHTML = list.innerHTML = markup;
        return;
    }
    preview.innerHTML = state.cabs.slice(0, 4).map((cab) => `<div class="cab-compact">
        <span class="tile-icon">${icon("cab")}</span><div><strong>${escapeHtml(cab.cabModel)}</strong>
        <p>${escapeHtml(cab.cabNumber)} · ${escapeHtml(cab.driver?.name || "Unassigned")}</p></div>
        <strong>${formatAmount(cab.perKmRate)} / km</strong></div>`).join("");
    const query = byId("cab-search").value.trim().toLowerCase();
    const matching = state.cabs.filter((cab) => [cab.cabId, cab.cabNumber, cab.cabModel, cab.driver?.name]
        .some((part) => String(part ?? "").toLowerCase().includes(query)));
    list.innerHTML = matching.length ? matching.map((cab) => cabCard(cab, true)).join("")
        : emptyState("search", "No matching cabs", "Try a different model, cab number, or driver name.");
}

// Only the latest fleet request can update the list, including after a mutation.
async function refreshCabs(notify = false) {
    const request = ++state.cabRequest;
    try {
        const cabs = await apiRequest("/cab/available");
        if (request !== state.cabRequest) return;
        state.cabs = cabs;
        state.cabError = "";
        if (notify) toast("Cab list refreshed.");
    } catch (error) {
        if (request !== state.cabRequest) return;
        state.cabError = error.message;
        state.cabs = null;
        if (notify) toast(error.message, "error");
    }
    renderCabs();
}

function receipt(booking) {
    if (!booking) return "";
    const cab = booking.cabResponse;
    const driver = cab?.driver;
    const id = escapeHtml(booking.bookingId);
    const actions = booking.tripStatus === "IN_PROGRESS" ? `<div class="actions">
        <button class="button primary" type="button" data-trip-action="complete" data-id="${id}">Complete trip</button>
        <button class="button danger" type="button" data-trip-action="cancel" data-id="${id}">Cancel trip</button>
    </div>` : "";
    return `<article class="receipt panel">
        <div class="receipt-head"><h2>Ride receipt · #${id}</h2>${statusBadge(booking.tripStatus)}</div>
        <div class="receipt-body">
            <div class="route-title">${escapeHtml(booking.pickup)} ${icon("arrow")} ${escapeHtml(booking.destination)}</div>
            <dl class="detail-grid">
                <div><dt>Distance</dt><dd>${escapeHtml(booking.tripDistanceInKm)} km</dd></div>
                <div><dt>Assigned cab</dt><dd>${escapeHtml([cab?.cabModel, cab?.cabNumber].filter(Boolean).join(" · ") || "—")}</dd></div>
                <div><dt>Driver</dt><dd>${escapeHtml(driver?.name || "—")}${driver?.driverId ? ` · #${escapeHtml(driver.driverId)}` : ""}
                    ${driver?.emailId ? `<span class="detail-note">${escapeHtml(driver.emailId)}</span>` : ""}</dd></div>
                <div><dt>Customer</dt><dd>${escapeHtml(booking.customerResponse?.name || "—")}</dd></div>
            </dl>
            <p class="form-error receipt-error" role="alert" hidden></p>
        </div>
        <div class="receipt-foot"><div><div class="muted">Fare</div><strong class="fare">${formatAmount(booking.billAmount)}</strong></div>${actions}</div>
    </article>`;
}

function renderHistory() {
    if (state.historyMode === "lookup") {
        historyResults.innerHTML = state.lookup ? receipt(state.lookup)
            : emptyState("search", "Look up a booking", "Enter a booking ID to see its receipt.");
        return;
    }
    const result = state.history;
    if (!result) {
        const person = state.historyMode;
        historyResults.innerHTML = emptyState("history", `Find ${person} trips`, `Enter a ${person} ID to view their ride history.`);
        return;
    }
    const { content, page } = result;
    const rows = content.map((booking) => `<tr>
        <td><button class="table-link" type="button" data-lookup-id="${escapeHtml(booking.bookingId)}">#${escapeHtml(booking.bookingId)}</button></td>
        <td>${escapeHtml(booking.pickup)} → ${escapeHtml(booking.destination)}</td>
        <td>${escapeHtml(booking.tripDistanceInKm)} km</td><td>${formatAmount(booking.billAmount)}</td>
        <td>${statusBadge(booking.tripStatus)}</td></tr>`).join("");
    const table = content.length
        ? `<div class="table-wrap" tabindex="0" role="region" aria-label="Booking history table"><table>
            <thead><tr><th scope="col">Booking</th><th scope="col">Route</th><th scope="col">Distance</th>
            <th scope="col">Fare</th><th scope="col">Status</th></tr></thead><tbody>${rows}</tbody>
        </table></div>`
        : emptyState("history", "No rides on this page", "Bookings will appear here when they are available.");
    historyResults.innerHTML = `${table}<div class="pagination">
        <span>${page.totalPages ? `Page ${escapeHtml(page.number + 1)} of ${escapeHtml(page.totalPages)} · ` : ""}${escapeHtml(page.totalElements)} total</span>
        <div class="actions">
            <button class="button secondary" type="button" data-page="${page.number - 1}" ${page.number <= 0 ? "disabled" : ""}>Previous</button>
            <button class="button secondary" type="button" data-page="${page.number + 1}" ${page.number + 1 >= page.totalPages ? "disabled" : ""}>Next</button>
        </div></div>`;
}

function switchHistoryMode(mode) {
    if (state.historyMode === mode) return;
    ++state.historyRequest;
    state.historyMode = mode;
    state.history = null;
    state.lookup = null;
    historyForm.reset();
    showFormError(historyForm, null);
    document.querySelectorAll("[data-booking-mode]").forEach((button) => {
        button.setAttribute("aria-pressed", String(button.dataset.bookingMode === mode));
    });
    byId("history-label").textContent = { lookup: "Booking ID", customer: "Customer ID", driver: "Driver ID" }[mode];
    renderHistory();
}

async function loadHistory(id, pageNumber = 0) {
    const mode = state.historyMode;
    const request = ++state.historyRequest;
    try {
        const lookup = mode === "lookup";
        const path = lookup ? `/booking/${percent(id)}` : `/booking/${mode}/${percent(id)}?page=${pageNumber}&size=10`;
        const result = await apiRequest(path);
        if (request !== state.historyRequest) return;
        if (lookup) state.lookup = result;
        else state.history = { ...result, id };
        renderHistory();
    } catch (error) {
        if (request !== state.historyRequest) return;
        if (pageNumber === 0) {
            state.lookup = null;
            state.history = null;
            renderHistory();
        }
        throw error;
    }
}

async function updateTrip(button) {
    const { id, tripAction } = button.dataset;
    if (state.tripUpdates.has(id)) return;
    state.tripUpdates.add(id);
    const errorElement = button.closest(".receipt").querySelector(".receipt-error");
    errorElement.hidden = true;
    try {
        await withButton(button, async () => {
            try {
                const booking = await apiRequest(`/booking/${percent(id)}/${tripAction}`, { method: "PUT" });
                if (String(state.receipt?.bookingId) === id) {
                    state.receipt = booking;
                    byId("book-receipt").innerHTML = receipt(booking);
                }
                if (String(state.lookup?.bookingId) === id) {
                    state.lookup = booking;
                    renderHistory();
                }
                if (state.history) {
                    state.history.content = state.history.content.map((ride) => String(ride.bookingId) === id ? booking : ride);
                    renderHistory();
                }
                toast(tripAction === "complete" ? "Trip completed. The cab is available again." : "Trip cancelled. The cab is available again.");
                void refreshCabs();
            } catch (error) {
                errorElement.textContent = error.message;
                errorElement.hidden = false;
                toast(error.message, "error");
            }
        });
    } finally {
        state.tripUpdates.delete(id);
    }
}

async function updateAvailability(id, available) {
    const cab = await apiRequest(`/cab/${percent(id)}/availability?available=${available}`, { method: "PATCH" });
    byId("availability-form").elements.cabId.value = cab.cabId;
    byId("availability-form").elements.available.value = String(!cab.available);
    byId("availability-result").innerHTML = cabCard(cab, true);
    if (state.driver?.cabResponse?.cabId === cab.cabId) renderDriver({ ...state.driver, cabResponse: cab });
    toast(`Cab #${cab.cabId} is now ${cab.available ? "online" : "offline"}.`);
    void refreshCabs();
}

function profile(person, type) {
    const id = person[`${type}Id`];
    return `<div class="profile-result"><strong>${escapeHtml(person.name)}</strong>
        <span> · #${escapeHtml(id)} · ${escapeHtml(person.emailId)} · Age ${escapeHtml(person.age)}</span></div>`;
}

function renderDriver(driver) {
    state.driver = driver;
    byId("driver-result").innerHTML = profile(driver, "driver") +
        (driver.cabResponse ? cabCard(driver.cabResponse) : emptyState("cab", "No cab assigned"));
}

function customerPayload(data) {
    return { name: data.name.trim(), emailId: data.emailId.trim(), age: Number(data.age), gender: data.gender };
}

function editCustomer(customer, gender = "") {
    state.customer = customer;
    const form = byId("customer-edit");
    for (const key of ["name", "age", "emailId"]) form.elements[key].value = customer[key] ?? "";
    form.elements.gender.value = gender;
    showFormError(form, null);
    form.hidden = false;
}

function openDialog(id) {
    const dialog = byId(id);
    if (dialog.open) return;
    showFormError(dialog.querySelector("form"), null);
    dialog.showModal();
    const toasts = byId("toasts");
    toasts.classList.add("in-dialog");
    dialog.append(toasts);
}

function wireForms() {
    bindForm("book-form", async (data) => {
        state.receipt = await apiRequest(`/booking/book/customer/${percent(data.customerId)}`, {
            method: "POST",
            body: { pickup: data.pickup.trim(), destination: data.destination.trim(), tripDistanceInKm: Number(data.tripDistanceInKm) }
        });
        byId("book-receipt").innerHTML = receipt(state.receipt);
        toast(`Ride #${state.receipt.bookingId} booked.`);
        void refreshCabs();
    });
    bindForm("history-form", async (data) => loadHistory(data.id));
    bindForm("availability-form", async (data) => updateAvailability(data.cabId, data.available === "true"));
    bindForm("cab-form", async (data, form) => {
        const cab = await apiRequest(`/cab/register-cab/driver/${percent(data.driverId)}`, {
            method: "POST",
            body: { cabNumber: data.cabNumber.trim(), cabModel: data.cabModel.trim(), perKmRate: Number(data.perKmRate) }
        });
        form.reset();
        byId("cab-dialog").close();
        byId("availability-form").elements.cabId.value = cab.cabId;
        if (String(state.driver?.driverId) === data.driverId) renderDriver({ ...state.driver, cabResponse: cab });
        toast(`Cab #${cab.cabId} registered.`);
        void refreshCabs();
    });
    bindForm("customer-form", async (data, form) => {
        const customer = await apiRequest("/customer/add-customer", { method: "POST", body: customerPayload(data) });
        form.reset();
        const result = byId("customer-created");
        result.dataset.customerId = customer.customerId;
        result.innerHTML = profile(customer, "customer");
        byId("customer-find").elements.id.value = customer.customerId;
        byId("book-form").elements.customerId.value = customer.customerId;
        toast(`Customer #${customer.customerId} added.`);
    });
    bindForm("customer-find", async (data) => {
        state.customer = null;
        byId("customer-edit").hidden = true;
        editCustomer(await apiRequest(`/customer/${percent(data.id)}`));
    });
    bindForm("customer-edit", async (data) => {
        const id = state.customer.customerId;
        const customer = await apiRequest(`/customer/${percent(id)}`, { method: "PUT", body: customerPayload(data) });
        if (state.customer?.customerId === id) editCustomer(customer, data.gender);
        const result = byId("customer-created");
        if (String(id) === result.dataset.customerId) result.innerHTML = profile(customer, "customer");
        toast(`Customer #${id} updated.`);
    });
    bindForm("delete-form", async () => {
        const id = byId("delete-dialog").dataset.customerId;
        await apiRequest(`/customer/${percent(id)}`, { method: "DELETE" });
        byId("delete-dialog").close();
        if (String(state.customer?.customerId) === id) {
            byId("customer-edit").hidden = true;
            byId("customer-find").reset();
            state.customer = null;
        }
        if (byId("book-form").elements.customerId.value === id) byId("book-form").elements.customerId.value = "";
        if (byId("customer-created").dataset.customerId === id) byId("customer-created").replaceChildren();
        toast(`Customer #${id} deleted.`);
    });
    bindForm("driver-form", async (data, form) => {
        const driver = await apiRequest("/driver/add-driver", {
            method: "POST",
            body: { name: data.name.trim(), age: Number(data.age), emailId: data.emailId.trim() }
        });
        form.reset();
        byId("driver-created").innerHTML = profile(driver, "driver");
        byId("driver-find").elements.id.value = driver.driverId;
        byId("cab-form").elements.driverId.value = driver.driverId;
        toast(`Driver #${driver.driverId} added.`);
    });
    bindForm("driver-find", async (data) => {
        state.driver = null;
        byId("driver-result").replaceChildren();
        renderDriver(await apiRequest(`/driver/${percent(data.id)}`));
    });
}

function wireActions() {
    window.addEventListener("hashchange", () => setView({ focus: true }));
    byId("cab-search").addEventListener("input", renderCabs);
    document.querySelectorAll(".refresh-cabs").forEach((button) => {
        button.addEventListener("click", () => void withButton(button, () => refreshCabs(true)));
    });
    document.querySelectorAll("[data-booking-mode]").forEach((button) => {
        button.addEventListener("click", () => switchHistoryMode(button.dataset.bookingMode));
    });
    document.querySelectorAll("[data-open-dialog]").forEach((button) => {
        button.addEventListener("click", () => openDialog(button.dataset.openDialog));
    });
    document.querySelectorAll("dialog").forEach((dialog) => {
        dialog.querySelectorAll("[data-close-dialog]").forEach((button) => {
            button.addEventListener("click", () => { if (!dialog.dataset.busy) dialog.close(); });
        });
        dialog.addEventListener("cancel", (event) => { if (dialog.dataset.busy) event.preventDefault(); });
        dialog.addEventListener("close", () => {
            const host = byId("toasts");
            if (host.parentElement !== dialog) return;
            host.classList.remove("in-dialog");
            document.body.append(host);
        });
    });
    byId("delete-customer").addEventListener("click", () => {
        const customer = state.customer;
        if (!customer) return;
        byId("delete-dialog").dataset.customerId = customer.customerId;
        byId("delete-description").textContent = `Delete ${customer.name} (customer #${customer.customerId})? This cannot be undone.`;
        openDialog("delete-dialog");
    });

    // Delegate actions on cards and table rows that are replaced during rendering.
    byId("main").addEventListener("click", (event) => {
        const button = event.target.closest("button");
        if (!button || button.disabled) return;
        const { tripAction, cabToggle, available, page, lookupId } = button.dataset;
        if (tripAction) void updateTrip(button);
        if (cabToggle) {
            void withButton(button, async () => {
                try { await updateAvailability(cabToggle, available === "true"); }
                catch (error) { toast(error.message, "error"); }
            });
        }
        if (page !== undefined && state.history) {
            void withButton(button, async () => {
                showFormError(historyForm, null);
                try { await loadHistory(state.history.id, Number(page)); }
                catch (error) { showFormError(historyForm, error); toast(error.message, "error"); }
            });
        }
        if (lookupId) {
            switchHistoryMode("lookup");
            historyForm.elements.id.value = lookupId;
            historyForm.requestSubmit();
        }
    });
}

initializeTheme();
wireForms();
wireActions();
renderCabs();
renderHistory();
setView();
if (!["", "#overview", "#book", "#cabs"].includes(window.location.hash)) void refreshCabs();
window.setInterval(() => { if (!document.hidden) void refreshCabs(); }, 45000);
