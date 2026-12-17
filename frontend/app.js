const API_BASE = (window.STAYFINDER_CONFIG?.apiBaseUrl || "http://localhost:8084").replace(/\/$/, "");
const TOKEN_KEY = "stayfinder.session";
const BOOKING_RELOAD_VIEW_KEY = "stayfinder.bookingReloadView";
const BOOKING_REFRESH_PARAM = "_bookingRefresh";
const PAGE_SIZE = 12;

class ApiError extends Error {
  constructor(message, status) {
    super(message);
    this.name = "ApiError";
    this.status = status;
  }
}

async function updateRoomUnitStatus(roomId, status) {
  try {
    await request(`/hotels/physical-rooms/${encodeURIComponent(roomId)}/status`, {
      method: "PUT",
      body: JSON.stringify({ status })
    });
    showNotice(`Room status updated to ${status.toLowerCase()}.`, "success");
    await loadAdminTab("occupancy");
  } catch (error) {
    showNotice(error.message, "error");
  }
}

async function assignBookingRooms(bookingId) {
  try {
    await request(`/hotels/bookings/${encodeURIComponent(bookingId)}/assign-rooms`, { method: "POST" });
    showNotice("Physical rooms assigned.", "success");
    await loadAdminTab(state.adminTab);
  } catch (error) {
    showNotice(error.message, "error");
  }
}

async function updateBookingStay(bookingId, action) {
  const label = action === "check-in" ? "checked in" : "checked out";
  try {
    await request(`/hotels/bookings/${encodeURIComponent(bookingId)}/${action}`, { method: "POST" });
    showNotice(`Guest ${label}.`, "success");
    await loadAdminTab(state.adminTab);
  } catch (error) {
    showNotice(error.message, "error");
  }
}

const state = {
  session: readSession(),
  hotels: [],
  hotelPage: 0,
  hotelTotalPages: 0,
  selectedHotel: null,
  selectedRatings: [],
  reviewerNameCache: new Map(),
  razorpayPaymentsEnabled: false,
  selectedRatingCount: 0,
  roomTypes: [],
  availableRoomTypes: null,
  searchDates: null,
  adminTab: "hotels",
  adminData: { hotels: [], ratings: [], users: [], bookings: [], roomTypesByHotel: {}, occupancy: null },
  authMode: "login",
  recoveryMode: null
};

const $ = (selector, root = document) => root.querySelector(selector);
const $$ = (selector, root = document) => [...root.querySelectorAll(selector)];

function readSession() {
  try {
    const saved = JSON.parse(sessionStorage.getItem(TOKEN_KEY) || "null");
    if (!saved?.accessToken) {
      sessionStorage.removeItem(TOKEN_KEY);
      return null;
    }
    return saved;
  } catch {
    sessionStorage.removeItem(TOKEN_KEY);
    return null;
  }
}

async function refreshSession() {
  if (!state.session?.refreshToken) return false;
  try {
    const response = await fetch(`${API_BASE}/auth/refresh`, {
      method: "POST",
      headers: { "Accept": "application/json", "Content-Type": "application/json" },
      body: JSON.stringify({ refreshToken: state.session.refreshToken })
    });
    if (!response.ok) return false;
    const refreshed = await response.json();
    state.session = refreshed;
    sessionStorage.setItem(TOKEN_KEY, JSON.stringify(refreshed));
    return true;
  } catch {
    return false;
  }
}

function escapeHtml(value = "") {
  return String(value).replace(/[&<>"']/g, (char) => ({
    "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
  })[char]);
}

function roleList() {
  return state.session?.roles || [];
}

function isAdmin() {
  return roleList().includes("ADMIN");
}

async function request(path, options = {}) {
  const headers = new Headers(options.headers || {});
  const passwordRecoveryRequest = path === "/auth/forgot-password"
    || path === "/auth/reset-password" || path === "/auth/password-reset";
  headers.set("Accept", "application/json");
  if (options.body !== undefined) headers.set("Content-Type", "application/json");
  if (state.session?.accessToken && !passwordRecoveryRequest) {
    headers.set("Authorization", `Bearer ${state.session.accessToken}`);
  }

  let response;
  try {
    response = await fetch(`${API_BASE}${path}`, { ...options, headers });
  } catch {
    throw new Error(`Can't reach the API at ${API_BASE}. Check that the services are running and Gateway CORS allows this frontend origin.`);
  }

  if (response.status === 401) {
    if (state.session && !passwordRecoveryRequest
      && !path.startsWith("/auth/login") && !path.startsWith("/auth/register") && !path.startsWith("/auth/refresh")) {
      const refreshed = await refreshSession();
      if (refreshed) return request(path, options);
      await logout(false);
    }
    throw new Error("Invalid email or password, or your session has expired. Please try again.");
  }
  if (response.status === 403) throw new Error("You don't have permission to perform this action.");
  if (!response.ok) {
    let message = `Request failed (${response.status})`;
    try {
      const body = await response.json();
      message = body.detail || body.message || body.error || message;
      if (body.errors && typeof body.errors === "object") {
        message += `: ${Object.values(body.errors).join(", ")}`;
      }
    } catch { /* Response may have no JSON body. */ }
    throw new ApiError(message, response.status);
  }
  if (response.status === 204) return null;
  const contentType = response.headers.get("content-type") || "";
  return contentType.includes("application/json") ? response.json() : null;
}

function showNotice(message, type = "info") {
  const notice = $("#notice");
  notice.textContent = message;
  notice.className = `notice notice-${type}`;
  notice.hidden = false;
  window.clearTimeout(showNotice.timer);
  showNotice.timer = window.setTimeout(() => { notice.hidden = true; }, 6500);
}

function setLoading(container, message = "Finding the good places…") {
  container.innerHTML = `<div class="loading-state"><span class="loader"></span><span>${escapeHtml(message)}</span></div>`;
}

function initials(name = "Stay") {
  return name.trim().split(/\s+/).slice(0, 2).map((part) => part[0] || "").join("").toUpperCase();
}

function cardColor(index) {
  return ["sage", "clay", "blue", "sand"][index % 4];
}

function renderTopbar() {
  const actions = $("#top-actions");
  $(".account-nav").hidden = !state.session;
  if (!state.session) {
    actions.innerHTML = `<button class="text-button admin-login-link" data-action="admin-login">Admin sign in</button><button class="text-button" data-action="auth-login">Sign in</button><button class="button button-small button-dark" data-action="auth-register">Create account <span aria-hidden="true">↗</span></button>`;
    return;
  }
  actions.innerHTML = `<div class="account-chip"><span class="account-avatar">${escapeHtml(initials(state.session.email))}</span><span class="account-email">${escapeHtml(state.session.email)}</span>${isAdmin() ? '<span class="role-pill">ADMIN</span>' : '<span class="role-pill role-user">MEMBER</span>'}</div><button class="text-button" data-action="logout">Sign out</button>`;
}

function renderHotelCards() {
  const grid = $("#hotel-grid");
  if (!state.hotels.length) {
    grid.innerHTML = `<div class="empty-state"><span class="empty-icon">⌂</span><h3>No stays found just yet.</h3><p>Check back soon for new places to discover.</p>${isAdmin() ? '<button class="button button-dark" data-action="add-hotel">Add the first hotel ↗</button>' : ""}</div>`;
    return;
  }

  grid.innerHTML = state.hotels.map((hotel, index) => {
    const location = escapeHtml(hotel.location || "A lovely place");
    const name = escapeHtml(hotel.name || "Untitled stay");
    const about = escapeHtml(hotel.about || "A place to slow down and settle in.");
    return `<article class="hotel-card">
      <button class="hotel-visual ${cardColor(index)}" data-action="hotel-detail" data-id="${escapeHtml(hotel.id)}" aria-label="View ${name}">
        <span class="visual-shape shape-${index % 4}"></span><span class="hotel-number">0${index + 1 + state.hotelPage * PAGE_SIZE}</span>
        <span class="visual-initials">${escapeHtml(initials(hotel.name))}</span><span class="visual-arrow">↗</span>
      </button>
      <div class="hotel-info">
        <div class="hotel-meta"><span>${location}</span><span class="hotel-rating">EXPLORE ↗</span></div>
        <button class="hotel-name" data-action="hotel-detail" data-id="${escapeHtml(hotel.id)}">${name}</button>
        <p>${about}</p>
        <div class="hotel-card-bottom"><span>Distinctive stay</span><button class="round-arrow" data-action="hotel-detail" data-id="${escapeHtml(hotel.id)}" aria-label="View hotel">↗</button></div>
      </div>
    </article>`;
  }).join("");
}

function renderHotelPagination() {
  const controls = $("#hotel-pagination");
  if (state.hotelTotalPages <= 1) {
    controls.innerHTML = "";
    return;
  }
  controls.innerHTML = `<button class="pagination-button" data-action="hotel-page" data-page="${state.hotelPage - 1}" ${state.hotelPage === 0 ? "disabled" : ""}>← Previous</button><span>Page <strong>${state.hotelPage + 1}</strong> of ${state.hotelTotalPages}</span><button class="pagination-button" data-action="hotel-page" data-page="${state.hotelPage + 1}" ${state.hotelPage + 1 >= state.hotelTotalPages ? "disabled" : ""}>Next →</button>`;
}

async function loadHotels(page = 0) {
  const grid = $("#hotel-grid");
  setLoading(grid);
  try {
    const result = await request(`/hotels/paged?page=${page}&size=${PAGE_SIZE}&sort=name,asc`);
    state.hotels = result.content || [];
    state.hotelPage = result.page ?? page;
    state.hotelTotalPages = result.totalPages || 0;
    renderHotelCards();
    renderHotelPagination();
  } catch (error) {
    grid.innerHTML = `<div class="empty-state error-state"><span class="empty-icon">!</span><h3>We couldn't load the collection.</h3><p>${escapeHtml(error.message)}</p><button class="button button-outline" data-action="reload-hotels">Try again</button></div>`;
    $("#hotel-pagination").innerHTML = "";
  }
}

async function showHotel(id) {
  const detail = $("#hotel-detail");
  detail.hidden = false;
  detail.innerHTML = `<div class="detail-loading"><span class="loader"></span>Opening this stay…</div>`;
  detail.scrollIntoView({ behavior: "smooth", block: "start" });
  try {
    const [hotel, ratingsPage, roomTypes] = await Promise.all([
      request(`/hotels/${encodeURIComponent(id)}`),
      request(`/ratings/hotels/${encodeURIComponent(id)}/paged?page=0&size=8&sort=ratingId,desc`),
      request(`/hotels/${encodeURIComponent(id)}/rooms`)
    ]);
    state.selectedHotel = hotel;
    state.selectedRatings = await addRatingReviewerNames(ratingsPage.content || []);
    state.selectedRatingCount = ratingsPage.totalElements || 0;
    state.roomTypes = roomTypes || [];
    state.availableRoomTypes = null;
    state.searchDates = null;
    renderHotelDetail();
    const tomorrow = new Date();
    tomorrow.setDate(tomorrow.getDate() + 1);
    const dayAfter = new Date(tomorrow);
    dayAfter.setDate(dayAfter.getDate() + 1);
    const availabilityForm = $("#availability-form");
    availabilityForm.elements.checkIn.value = localDateString(tomorrow);
    availabilityForm.elements.checkOut.value = localDateString(dayAfter);
    await loadAvailability(availabilityForm);
  } catch (error) {
    detail.innerHTML = `<div class="notice notice-error">${escapeHtml(error.message)}</div>`;
  }
}

function renderHotelDetail() {
  const hotel = state.selectedHotel;
  const detail = $("#hotel-detail");
  if (!hotel) return;
  const ratings = state.selectedRatings;
  const average = ratings.length
    ? (ratings.reduce((sum, item) => sum + Number(item.rating || 0), 0) / ratings.length).toFixed(1)
    : null;
  detail.innerHTML = `<button class="back-link" data-action="close-detail">← Back to all stays</button>
    <div class="detail-layout">
      <div class="detail-cover ${cardColor(Math.abs((hotel.name || "s").charCodeAt(0)))}">
        <span class="detail-orbit"></span><span class="detail-cover-mark">${escapeHtml(initials(hotel.name))}</span><span class="detail-cover-caption">A STAY TO REMEMBER</span>
      </div>
      <div class="detail-copy">
        <p class="eyebrow">${escapeHtml(hotel.location || "One of a kind")}</p>
        <h2>${escapeHtml(hotel.name)}</h2>
        <p class="detail-description">${escapeHtml(hotel.about || "A place to slow down and settle in.")}</p>
        <div class="detail-stat-row"><div><strong>${average || "—"}</strong><span>Shown average</span></div><div><strong>${state.selectedRatingCount}</strong><span>Total ratings</span></div><div><strong>Made for you</strong><span>Stayfinder pick</span></div></div>
        ${isAdmin() ? `<div class="detail-admin-actions"><button class="button button-outline" data-action="edit-hotel" data-id="${escapeHtml(hotel.id)}">Edit hotel</button><button class="button button-outline danger-outline" data-action="delete-hotel" data-id="${escapeHtml(hotel.id)}">Delete</button></div>` : ""}
      </div>
    </div>
    <div class="rooms-block">
      <div class="ratings-heading"><div><p class="eyebrow">Stay your way</p><h3>Rooms &amp; <em>availability.</em></h3></div>${isAdmin() ? `<button class="button button-dark" data-action="add-room">Add room type ＋</button>` : ""}</div>
      <form class="availability-search" id="availability-form">
        <label>Check in<input type="date" name="checkIn" min="${localDateString(new Date())}" required /></label>
        <label>Check out<input type="date" name="checkOut" min="${localDateString(new Date(Date.now() + 86400000))}" required /></label>
        <label>Guests<input type="number" name="guests" min="1" value="1" required /></label>
        <button class="button button-dark" type="submit">Check availability <span>↗</span></button>
      </form>
      <div id="room-type-list">${renderRoomTypes()}</div>
    </div>
    <div class="ratings-block"><div class="ratings-heading"><div><p class="eyebrow">The guestbook</p><h3>Words from <em>the road.</em></h3></div><span>${ratings.length} ${ratings.length === 1 ? "STORY" : "STORIES"}</span></div>
    <div class="rating-list">${ratings.length ? ratings.map((rating, index) => `<article class="rating-card"><div class="rating-card-top"><span class="rating-stars">${"★".repeat(Math.max(0, Math.min(5, Number(rating.rating) || 0)))}</span><span class="rating-index">0${index + 1}</span></div><p>${escapeHtml(rating.feedback || "A lovely stay.")}</p><div class="rating-reviewer"><span class="reviewer-avatar">${escapeHtml(initials(rating.reviewerName || "Guest"))}</span><span>${escapeHtml(rating.reviewerName || "Guest")} <small>Stayfinder traveller</small></span><strong>${Number(rating.rating) || 0}/5</strong></div></article>`).join("") : `<div class="empty-ratings">No guest notes yet. The first story is waiting to be told.</div>`}</div>
    ${state.session ? `<button class="button button-outline rate-hotel-button" data-action="add-rating" data-hotel-id="${escapeHtml(hotel.id)}">Share your experience ↗</button>` : `<p class="member-note">Sign in to share a rating.</p>`}</div>`;
}

async function addRatingReviewerNames(ratings) {
  const userIds = [...new Set(ratings.map((rating) => String(rating.userId || "")).filter(Boolean))]
    .filter((userId) => !state.reviewerNameCache.has(userId));
  await Promise.all(userIds.map(async (userId) => {
    try {
      const profile = await request(`/users/${encodeURIComponent(userId)}/display-name`);
      state.reviewerNameCache.set(userId, profile.name || null);
    } catch {
      state.reviewerNameCache.set(userId, null);
    }
  }));
  return ratings.map((rating) => ({
    ...rating,
    reviewerName: state.reviewerNameCache.get(String(rating.userId || "")) || null
  }));
}

function localDateString(date) {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, "0");
  const day = String(date.getDate()).padStart(2, "0");
  return `${year}-${month}-${day}`;
}

function formatInr(amount) {
  return new Intl.NumberFormat("en-IN", {
    style: "currency",
    currency: "INR",
    maximumFractionDigits: 2
  }).format(Number(amount) || 0);
}

function renderRoomTypes() {
  if (!state.roomTypes.length) {
    return `<div class="empty-ratings">No room types have been added to this hotel yet.${isAdmin() ? " Add room inventory to start taking bookings." : ""}</div>`;
  }
  const list = state.availableRoomTypes || state.roomTypes.map((room) => ({
    ...room, availableRooms: null
  }));
  if (state.availableRoomTypes && !list.length) {
    return `<div class="empty-ratings">No rooms available for those dates and guest count. Try another date.</div>`;
  }
  return `<div class="room-type-grid">${list.map((room) => `<article class="room-type-card">
    <div class="room-type-top"><span class="room-icon">⌂</span><span class="room-capacity">UP TO ${room.maxGuests} GUEST${room.maxGuests === 1 ? "" : "S"}</span></div>
    <h4>${escapeHtml(room.name)}</h4><p>${escapeHtml(room.description || "A comfortable room for your stay.")}</p>
    <div class="room-meta"><span>${room.availableRooms === null ? `${room.totalRooms} room${room.totalRooms === 1 ? "" : "s"} in inventory` : `${room.availableRooms} available · ${room.reservedRooms} reserved`}</span><strong>${escapeHtml(room.pricePerNight)} <small>/ night</small></strong></div>
    ${isAdmin() ? `<button class="mini-action" data-action="edit-room" data-id="${escapeHtml(room.roomTypeId || room.id)}">Edit inventory</button><button class="mini-action danger-text" data-action="delete-room" data-id="${escapeHtml(room.roomTypeId || room.id)}">Remove room type</button>` : ""}
    ${room.availableRooms === null ? "" : room.availableRooms > 0 ? `<button class="button button-dark button-wide" data-action="reserve-room" data-id="${escapeHtml(room.roomTypeId || room.id)}">Book this room <span>↗</span></button>` : `<button class="button button-outline button-wide" disabled>Fully booked</button>`}
  </article>`).join("")}</div>`;
}

function closeDetail() {
  $("#hotel-detail").hidden = true;
  state.selectedHotel = null;
  state.selectedRatings = [];
  state.selectedRatingCount = 0;
  state.roomTypes = [];
  state.availableRoomTypes = null;
  $("#hotels").scrollIntoView({ behavior: "smooth", block: "start" });
}

function openAuth(mode) {
  state.recoveryMode = null;
  state.authMode = mode === "register" ? "register" : mode === "admin" ? "admin" : "login";
  $("#auth-form").reset();
  $("#auth-error").hidden = true;
  showRecoveryView(null);
  renderAuthMode();
  $("#auth-dialog").showModal();
}

function showRecoveryView(mode) {
  state.recoveryMode = mode;
  const recovering = mode !== null;
  $("#auth-eyebrow").hidden = recovering;
  $("#auth-title").hidden = recovering;
  $("#auth-intro").hidden = recovering;
  $(".auth-switch").hidden = recovering || state.authMode === "admin";
  $("#auth-form").hidden = recovering;
  $("#forgot-password-link").hidden = recovering || state.authMode !== "login";
  $("#auth-security-note").hidden = recovering;
  $("#forgot-password-view").hidden = mode !== "forgot";
  $("#reset-password-view").hidden = mode !== "reset";
}

function openForgotPassword() {
  $("#forgot-password-form").reset();
  $("#forgot-password-form [name=email]").value = $("#auth-form [name=email]").value.trim();
  $("#forgot-password-error").hidden = true;
  $("#forgot-password-status").hidden = true;
  showRecoveryView("forgot");
}

async function submitForgotPassword(event) {
  event.preventDefault();
  const form = event.currentTarget;
  const submitButton = form.querySelector('button[type="submit"]');
  const error = $("#forgot-password-error");
  const status = $("#forgot-password-status");
  error.hidden = true;
  status.hidden = true;
  submitButton.disabled = true;
  try {
    const result = await request("/auth/forgot-password", {
      method: "POST",
      body: JSON.stringify({ email: new FormData(form).get("email") })
    });
    status.textContent = result.message;
    status.hidden = false;
  } catch (requestError) {
    error.textContent = requestError.message;
    error.hidden = false;
  } finally {
    submitButton.disabled = false;
  }
}

async function submitResetPassword(event) {
  event.preventDefault();
  const form = event.currentTarget;
  const submitButton = form.querySelector('button[type="submit"]');
  const error = $("#reset-password-error");
  error.hidden = true;
  submitButton.disabled = true;
  try {
    const data = Object.fromEntries(new FormData(form).entries());
    const result = await request("/auth/password-reset", {
      method: "POST",
      body: JSON.stringify(data)
    });
    $("#auth-dialog").close();
    showNotice(result.message, "success");
    form.reset();
  } catch (requestError) {
    error.textContent = requestError.message;
    error.hidden = false;
  } finally {
    submitButton.disabled = false;
  }
}

function renderAuthMode() {
  const register = state.authMode === "register";
  const admin = state.authMode === "admin";
  $("#auth-eyebrow").textContent = register ? "A good trip starts here" : admin ? "Stayfinder administration" : "Welcome back";
  $("#auth-title").innerHTML = register ? "Create your<br /><em>stayfinder account.</em>" : admin ? "Admin sign in to<br /><em>your workspace.</em>" : "Sign in to<br /><em>your account.</em>";
  $("#auth-intro").textContent = register
    ? "Join the community and start exploring."
    : admin
      ? "Use the administrator email and password configured for AuthService."
      : "Sign in to your account to continue.";
  $("#auth-submit-label").textContent = register ? "Create account" : admin ? "Admin sign in" : "Sign in";
  $("#auth-form [name=password]").autocomplete = register ? "new-password" : "current-password";
  $("#auth-name-label").hidden = !register;
  $("#auth-form [name=displayName]").required = register;
  $(".auth-switch").hidden = admin;
  $(".auth-admin-mode").hidden = admin;
  $(".auth-mode[data-auth-mode=login]").hidden = admin;
  $(".auth-mode[data-auth-mode=register]").hidden = admin;
  $("#auth-security-note").textContent = admin
    ? "Admin access is provisioned by the server; public registration cannot create administrators."
    : "Your account is protected with secure, short-lived access tokens.";
  $$(".auth-mode").forEach((button) => button.classList.toggle("active", button.dataset.authMode === state.authMode));
  if (!state.recoveryMode) showRecoveryView(null);
}

async function ensureGuestProfile(displayName = "") {
  try {
    await request("/users/me");
  } catch (error) {
    if (error.status !== 404) throw error;
    const email = state.session.email;
    const fallbackName = email.split("@")[0].replace(/[._-]+/g, " ").trim();
    await request("/users/me", {
      method: "PUT",
      body: JSON.stringify({ name: displayName || fallbackName || email, about: "" })
    });
  }
}

async function submitAuth(event) {
  event.preventDefault();
  const form = event.currentTarget;
  const submitButton = form.querySelector('button[type="submit"]');
  const error = $("#auth-error");
  error.hidden = true;
  submitButton.disabled = true;
  submitButton.classList.add("is-loading");
  const formData = new FormData(form);
  const requestedMode = state.authMode;
  const data = {
    email: formData.get("email"),
    password: formData.get("password")
  };
  const displayName = String(formData.get("displayName") || "").trim();
  try {
    const session = await request(`/auth/${requestedMode === "register" ? "register" : "login"}`, {
      method: "POST",
      body: JSON.stringify(data)
    });
    if (requestedMode === "admin" && !session.roles?.includes("ADMIN")) {
      error.textContent = "This account does not have administrator access. Use an account provisioned as ADMIN by AuthService.";
      error.hidden = false;
      return;
    }
    state.session = session;
    sessionStorage.setItem(TOKEN_KEY, JSON.stringify(session));
    let profileSyncError = null;
    if (session.roles?.includes("USER")) {
      try {
        await ensureGuestProfile(displayName);
      } catch (syncError) {
        profileSyncError = syncError;
      }
    }
    $("#auth-dialog").close();
    renderTopbar();
    renderHotelCards();
    if (isAdmin()) {
      $("#admin-panel").hidden = false;
      await loadAdminTab(state.adminTab);
    }
    if (profileSyncError) {
      showNotice(`You're signed in, but your guest profile could not be added to the user list: ${profileSyncError.message}. Try signing in again after UserService is available.`, "error");
    } else {
      showNotice(isAdmin() ? "Welcome back. Admin tools are ready." : "You're signed in. Your guest profile is ready.", "success");
    }
  } catch (requestError) {
    error.textContent = requestError.message;
    error.hidden = false;
  } finally {
    submitButton.disabled = false;
    submitButton.classList.remove("is-loading");
  }
}

async function logout(showMessage = true) {
  const refreshToken = state.session?.refreshToken;
  if (refreshToken) {
    try {
      await fetch(`${API_BASE}/auth/logout`, {
        method: "POST",
        headers: { "Accept": "application/json", "Content-Type": "application/json" },
        body: JSON.stringify({ refreshToken })
      });
    } catch { /* Local logout still completes if AuthService is unavailable. */ }
  }
  state.session = null;
  sessionStorage.removeItem(TOKEN_KEY);
  $("#admin-panel").hidden = true;
  $("#my-bookings").hidden = true;
  renderTopbar();
  renderHotelCards();
  if (showMessage) showNotice("You have signed out.", "info");
}

async function loadAdminTab(tab) {
  if (!isAdmin()) return;
  state.adminTab = tab;
  $$(".admin-tab").forEach((button) => button.classList.toggle("active", button.dataset.adminTab === tab));
  const container = $("#admin-content");
  setLoading(container, `Loading ${tab}…`);
  try {
    if (tab === "bookings") {
      const [bookings, hotelPage, userPage, paymentConfig] = await Promise.all([
        request("/hotels/bookings", { cache: "no-store" }),
        request("/hotels/paged?page=0&size=100&sort=name,asc").catch(() => ({ content: [] })),
        request("/users/paged?page=0&size=100&sort=name,asc").catch(() => ({ content: [] })),
        request("/hotels/payments/razorpay/config")
      ]);
      state.razorpayPaymentsEnabled = paymentConfig.enabled === true;
      state.adminData.bookings = bookings || [];
      state.adminData.hotels = hotelPage.content || [];
      state.adminData.users = userPage.content || [];
      const knownUserIds = new Set(state.adminData.users.map((user) => String(user.userId)));
      const missingUserIds = [...new Set(state.adminData.bookings
        .map((booking) => String(booking.userId)))]
        .filter((userId) => !knownUserIds.has(userId));
      const additionalUsers = await Promise.all(missingUserIds.map(async (userId) => {
        try {
          return await request(`/users/${encodeURIComponent(userId)}`);
        } catch {
          return null;
        }
      }));
      state.adminData.users.push(...additionalUsers.filter(Boolean));
      const hotelIds = [...new Set(state.adminData.bookings.map((booking) => String(booking.hotelId)))];
      const roomTypeEntries = await Promise.all(hotelIds.map(async (hotelId) => {
        try {
          return [hotelId, await request(`/hotels/${encodeURIComponent(hotelId)}/rooms`) || []];
        } catch {
          return [hotelId, []];
        }
      }));
      state.adminData.roomTypesByHotel = Object.fromEntries(roomTypeEntries);
    } else if (tab === "occupancy") {
      const [dashboard, hotelPage] = await Promise.all([
        request("/hotels/bookings/occupancy"),
        request("/hotels/paged?page=0&size=100&sort=name,asc")
      ]);
      state.adminData.occupancy = dashboard;
      state.adminData.hotels = hotelPage.content || [];
    } else {
      const path = tab === "hotels" ? "/hotels/paged" : tab === "ratings" ? "/ratings/paged" : "/users/paged";
      const sort = tab === "hotels" ? "name,asc" : tab === "ratings" ? "ratingId,desc" : "name,asc";
      const result = await request(`${path}?page=0&size=100&sort=${encodeURIComponent(sort)}`);
      state.adminData[tab] = tab === "ratings"
        ? await addRatingReviewerNames(result.content || [])
        : result.content || [];
    }
    renderAdminTab();
  } catch (error) {
    container.innerHTML = `<div class="notice notice-error">${escapeHtml(error.message)}</div>`;
  }
}

function renderAdminTab() {
  const container = $("#admin-content");
  const tab = state.adminTab;
  if (tab === "occupancy") {
    const dashboard = state.adminData.occupancy;
    const rooms = dashboard?.rooms || [];
    container.innerHTML = `<div class="occupancy-summary">
      <article><span>Arrivals today</span><strong>${dashboard?.arrivalsToday ?? 0}</strong></article>
      <article><span>Departures today</span><strong>${dashboard?.departuresToday ?? 0}</strong></article>
      <article><span>Currently occupied</span><strong>${dashboard?.occupiedRooms ?? 0}</strong></article>
    </div><div class="admin-toolbar"><p>Physical room inventory for <strong>${escapeHtml(dashboard?.date || "")}</strong>. Checkout sends rooms to cleaning; mark them available after housekeeping.</p></div>
      ${rooms.length ? `<div class="table-wrap"><table class="data-table"><thead><tr><th>Status</th><th>Hotel</th><th>Room type</th><th>Room number</th><th>Housekeeping / maintenance</th></tr></thead><tbody>${rooms.map((room) => {
        const hotel = findById(state.adminData.hotels, room.hotelId, "id");
        const statusActions = room.status === "AVAILABLE"
          ? `<button class="mini-action" data-action="room-status" data-status="CLEANING" data-id="${escapeHtml(room.roomId)}">Start cleaning</button><button class="mini-action" data-action="room-status" data-status="MAINTENANCE" data-id="${escapeHtml(room.roomId)}">Maintenance</button>`
          : room.status === "CLEANING"
            ? `<button class="mini-action" data-action="room-status" data-status="AVAILABLE" data-id="${escapeHtml(room.roomId)}">Mark clean</button><button class="mini-action" data-action="room-status" data-status="MAINTENANCE" data-id="${escapeHtml(room.roomId)}">Maintenance</button>`
            : room.status === "MAINTENANCE"
              ? `<button class="mini-action" data-action="room-status" data-status="CLEANING" data-id="${escapeHtml(room.roomId)}">Repairs complete</button>`
              : "—";
        return `<tr><td><span class="status-pill status-${escapeHtml(room.status.toLowerCase())}">${escapeHtml(room.status)}</span></td><td>${escapeHtml(hotel?.name || room.hotelId)}</td><td>${escapeHtml(room.roomTypeName)}</td><td class="table-primary">${escapeHtml(room.roomNumber)}</td><td class="table-actions">${statusActions}</td></tr>`;
      }).join("")}</tbody></table></div>` : `<div class="admin-empty">No physical rooms configured yet. Add room inventory from a hotel's details.</div>`}`;
    return;
  }
  const rows = state.adminData[tab] || [];
  const title = tab[0].toUpperCase() + tab.slice(1);
  const addButton = tab === "hotels"
    ? `<button class="button button-dark" data-action="add-hotel">Add hotel <span>＋</span></button>`
    : tab === "ratings" ? `<button class="button button-dark" data-action="add-rating">Add rating <span>＋</span></button>`
      : tab === "users" ? `<button class="button button-dark" data-action="add-user">Add profile <span>＋</span></button>` : "";
  if (!rows.length) {
    container.innerHTML = `<div class="admin-toolbar"><p>${title}: <strong>0</strong> records</p>${addButton}</div><div class="admin-empty">Nothing here yet.</div>`;
    return;
  }
  const tableContent = tab === "hotels" ? renderHotelRows(rows) : tab === "ratings" ? renderRatingRows(rows)
    : tab === "users" ? renderUserRows(rows) : renderBookingRows(rows);
  const headers = tab === "hotels" ? "<th>Name</th><th>Location</th><th>About</th><th>Actions</th>"
    : tab === "ratings" ? "<th>Rating</th><th>User ID</th><th>Hotel ID</th><th>Feedback</th><th>Actions</th>"
      : tab === "users" ? "<th>Name</th><th>Email</th><th>About</th><th>User ID</th><th>Actions</th>"
        : "<th>Status</th><th>Hotel</th><th>Room type</th><th>Dates</th><th>Guest / rooms</th><th>Account</th><th>Actions</th>";
  container.innerHTML = `<div class="admin-toolbar"><p>${title}: <strong>${rows.length}</strong> records${tab === "bookings" ? "" : ' <span class="muted">(up to 100 shown)</span>'}</p>${addButton}</div><div class="table-wrap"><table class="data-table"><thead><tr>${headers}</tr></thead><tbody>${tableContent}</tbody></table></div>`;
}

function renderHotelRows(rows) {
  return rows.map((hotel) => `<tr><td class="table-primary">${escapeHtml(hotel.name)}</td><td>${escapeHtml(hotel.location)}</td><td class="table-truncate">${escapeHtml(hotel.about || "—")}</td><td class="table-actions"><button class="mini-action" data-action="edit-hotel" data-id="${escapeHtml(hotel.id)}">Edit</button><button class="mini-action danger-text" data-action="delete-hotel" data-id="${escapeHtml(hotel.id)}">Delete</button></td></tr>`).join("");
}

function renderRatingRows(rows) {
  return rows.map((rating) => `<tr><td><span class="rating-pill">${escapeHtml(rating.rating)}/5 ★</span></td><td>${escapeHtml(rating.reviewerName || "Guest")}<br><small class="table-id">${escapeHtml(rating.userId)}</small></td><td class="table-id">${escapeHtml(rating.hotelId)}</td><td class="table-truncate">${escapeHtml(rating.feedback || "—")}</td><td class="table-actions"><button class="mini-action" data-action="edit-rating" data-id="${escapeHtml(rating.ratingId)}">Edit</button><button class="mini-action danger-text" data-action="delete-rating" data-id="${escapeHtml(rating.ratingId)}">Delete</button></td></tr>`).join("");
}

function renderUserRows(rows) {
  return rows.map((user) => `<tr><td class="table-primary">${escapeHtml(user.name)}</td><td>${escapeHtml(user.email)}</td><td class="table-truncate">${escapeHtml(user.about || "—")}</td><td class="table-id">${escapeHtml(user.userId)}</td><td class="table-actions"><button class="mini-action" data-action="edit-user" data-id="${escapeHtml(user.userId)}">Edit</button><button class="mini-action danger-text" data-action="delete-user" data-id="${escapeHtml(user.userId)}">Delete</button></td></tr>`).join("");
}

function renderBookingRows(rows) {
  return rows.map((booking) => {
    const hotel = findById(state.adminData.hotels, booking.hotelId, "id");
    const roomTypes = state.adminData.roomTypesByHotel[String(booking.hotelId)] || [];
    const roomType = findById(roomTypes, booking.roomTypeId, "id");
    const account = findById(state.adminData.users, booking.userId, "userId");
    const today = localDateString(new Date());
    const paymentStatus = booking.paymentStatus || "UNPAID";
    const canCheckIn = booking.status === "CONFIRMED" && booking.checkIn <= today && booking.checkOut > today;
    const canCancelConfirmed = booking.status === "CONFIRMED" && booking.checkIn > today;
    let actions = "—";
    if (booking.status === "PENDING") {
      const confirmAction = state.razorpayPaymentsEnabled && paymentStatus !== "PAID"
        ? `<span class="muted">Awaiting payment</span>`
        : `<button class="mini-action" data-action="booking-status" data-status="CONFIRMED" data-id="${escapeHtml(booking.id)}">Confirm</button>`;
      actions = `${confirmAction}<button class="mini-action danger-text" data-action="booking-status" data-status="CANCELLED" data-id="${escapeHtml(booking.id)}">Cancel</button>`;
    } else if (booking.status === "CONFIRMED") {
      actions = [
        !booking.assignedRoomNumbers?.length ? `<button class="mini-action" data-action="booking-assign-rooms" data-id="${escapeHtml(booking.id)}">Assign rooms</button>` : "",
        canCheckIn ? `<button class="mini-action" data-action="booking-check-in" data-id="${escapeHtml(booking.id)}">Check in</button>` : "",
        canCancelConfirmed ? `<button class="mini-action danger-text" data-action="booking-status" data-status="CANCELLED" data-id="${escapeHtml(booking.id)}">Cancel</button>` : ""
      ].filter(Boolean).join("") || "—";
    } else if (booking.status === "CHECKED_IN" && booking.checkOut <= today) {
      actions = `<button class="mini-action" data-action="booking-check-out" data-id="${escapeHtml(booking.id)}">Check out</button>`;
    }
    const assignedRooms = booking.assignedRoomNumbers?.length
      ? `<br><span class="muted">Room${booking.assignedRoomNumbers.length === 1 ? "" : "s"} ${booking.assignedRoomNumbers.map(escapeHtml).join(", ")}</span>` : "";
    const emailStatus = booking.emailNotificationStatus || (booking.guestEmail ? "PENDING" : "NO_EMAIL");
    const emailLabel = emailStatus === "SENT" ? "Email sent"
      : emailStatus === "FAILED" ? "Email failed"
        : emailStatus === "DISABLED" ? "Email disabled"
          : emailStatus === "NO_EMAIL" ? "No email" : "Email pending";
    return `<tr><td><span class="status-pill status-${escapeHtml(booking.status.toLowerCase())}">${escapeHtml(booking.status)}</span>${assignedRooms}</td><td>${escapeHtml(hotel?.name || booking.hotelId)}</td><td>${escapeHtml(roomType?.name || "Unknown room type")}</td><td>${escapeHtml(booking.checkIn)} → ${escapeHtml(booking.checkOut)}</td><td>${booking.guests} guest${booking.guests === 1 ? "" : "s"} · ${booking.rooms} room${booking.rooms === 1 ? "" : "s"}<br><span class="email-status email-${escapeHtml(emailStatus.toLowerCase())}">${escapeHtml(emailLabel)}</span><br><span class="muted">Payment: ${escapeHtml(paymentStatus)}</span></td><td>${escapeHtml(account?.name || account?.email || "Unknown account")}<br><small class="table-id">${escapeHtml(booking.guestEmail || "No saved email")}</small></td><td class="table-actions">${actions}</td></tr>`;
  }).join("");
}

async function loadAvailability(form) {
  const data = Object.fromEntries(new FormData(form));
  const checkIn = String(data.checkIn || "");
  const checkOut = String(data.checkOut || "");
  const guests = Number(data.guests);
  if (!checkIn || !checkOut || checkOut <= checkIn) {
    showNotice("Check-out must be after check-in.", "error");
    return;
  }
  const container = $("#room-type-list");
  setLoading(container, "Checking rooms for those dates…");
  try {
    state.searchDates = { checkIn, checkOut, guests };
    state.availableRoomTypes = await request(
      `/hotels/${encodeURIComponent(state.selectedHotel.id)}/rooms/availability?${new URLSearchParams({ checkIn, checkOut, guests })}`
    );
    container.innerHTML = renderRoomTypes();
  } catch (error) {
    container.innerHTML = `<div class="notice notice-error">${escapeHtml(error.message)}</div>`;
  }
}

function openBookingForm(roomTypeId) {
  if (!state.session) {
    openAuth("login");
    showNotice("Sign in before requesting a booking.", "info");
    return;
  }
  if (!state.searchDates) {
    showNotice("Choose your dates and check availability first.", "info");
    return;
  }
  const room = (state.availableRoomTypes || []).find((item) =>
    String(item.roomTypeId || item.id) === String(roomTypeId));
  if (!room || room.availableRooms < 1) {
    showNotice("That room type is no longer available for the selected dates.", "error");
    return;
  }
  const form = $("#booking-form");
  form.reset();
  $("#booking-form-error").hidden = true;
  form.elements.roomTypeId.value = roomTypeId;
  form.elements.checkIn.value = state.searchDates.checkIn;
  form.elements.checkOut.value = state.searchDates.checkOut;
  form.elements.guests.value = Math.min(state.searchDates.guests, room.maxGuests);
  form.elements.rooms.value = 1;
  form.elements.rooms.max = room.availableRooms;
  form.elements.guests.max = room.maxGuests * room.availableRooms;
  $("#booking-dialog").showModal();
}

async function submitBooking(event) {
  event.preventDefault();
  const form = event.currentTarget;
  const error = $("#booking-form-error");
  error.hidden = true;
  const body = JSON.stringify({
    roomTypeId: form.elements.roomTypeId.value,
    checkIn: form.elements.checkIn.value,
    checkOut: form.elements.checkOut.value,
    guests: Number(form.elements.guests.value),
    rooms: Number(form.elements.rooms.value)
  });
  try {
    const booking = await request("/hotels/bookings", { method: "POST", body });
    $("#booking-dialog").close();
    showNotice(`Booking request received. Status: ${booking.status}. The rooms are reserved while pending.`, "success");
    await loadAvailability($("#availability-form"));
    if (!$("#my-bookings").hidden) await loadMyBookings();
  } catch (requestError) {
    error.textContent = requestError.message;
    error.hidden = false;
  }
}

async function loadMyBookings({ scroll = true } = {}) {
  const section = $("#my-bookings");
  if (!state.session) {
    openAuth("login");
    return;
  }
  section.hidden = false;
  section.innerHTML = `<div class="detail-loading"><span class="loader"></span>Loading your trips…</div>`;
  if (scroll) section.scrollIntoView({ behavior: "smooth", block: "start" });
  try {
    const [bookings, paymentConfig] = await Promise.all([
      request("/hotels/bookings/mine"),
      request("/hotels/payments/razorpay/config").catch((error) => {
        showNotice(`Payment availability could not be loaded: ${error.message}`, "error");
        return { enabled: false };
      })
    ]);
    state.razorpayPaymentsEnabled = paymentConfig.enabled === true;
    section.innerHTML = `<div class="section-heading"><div><p class="eyebrow">Your travels</p><h2>Trips &amp; <em>reservations.</em></h2></div><button class="back-link" data-action="close-bookings">Close ×</button></div>
      ${bookings.length ? `<div class="booking-list">${bookings.map((booking) => {
        const hotel = state.hotels.find((item) => item.id === booking.hotelId);
        const room = state.roomTypes.find((item) => item.id === booking.roomTypeId);
        const canCancel = booking.status !== "CANCELLED" && booking.checkIn > localDateString(new Date());
        const assignedRooms = booking.assignedRoomNumbers?.length ? `<p>Assigned room${booking.assignedRoomNumbers.length === 1 ? "" : "s"}: ${booking.assignedRoomNumbers.map(escapeHtml).join(", ")}</p>` : "";
        const emailStatus = booking.emailNotificationStatus;
        const emailLabel = emailStatus === "SENT" ? "Email notification sent"
          : emailStatus === "FAILED" ? "Email notification failed"
            : emailStatus === "DISABLED" ? "Email notifications disabled"
              : emailStatus === "NO_EMAIL" ? "No email saved" : "Email notification pending";
        const paymentStatus = booking.paymentStatus || "UNPAID";
        const canPay = state.razorpayPaymentsEnabled && booking.status === "PENDING"
          && ["UNPAID", "CHECKOUT_PENDING", "FAILED"].includes(paymentStatus);
        const paymentButton = canPay
          ? `<button class="button button-dark" data-action="pay-booking" data-id="${escapeHtml(booking.id)}">Pay ${formatInr(booking.totalAmount)} securely</button>`
          : "";
        const paymentInfo = `Payment: ${escapeHtml(paymentStatus)} · Total ${escapeHtml(formatInr(booking.totalAmount))}`;
        return `<article class="booking-card"><div class="booking-card-heading"><span class="eyebrow">${escapeHtml(hotel?.location || "YOUR STAY")}</span><span class="status-pill status-${escapeHtml(booking.status.toLowerCase())}">${escapeHtml(booking.status)}</span></div><h3>${escapeHtml(hotel?.name || "Hotel reservation")}</h3><p>${escapeHtml(room?.name || "Room")} · ${booking.guests} guest${booking.guests === 1 ? "" : "s"} · ${booking.rooms} room${booking.rooms === 1 ? "" : "s"}</p>${assignedRooms}<p class="email-status email-${escapeHtml((emailStatus || "pending").toLowerCase())}">${escapeHtml(emailLabel)}</p><p class="muted">${paymentInfo}</p><div class="booking-date-row"><span>CHECK IN <strong>${escapeHtml(booking.checkIn)}</strong></span><span>CHECK OUT <strong>${escapeHtml(booking.checkOut)}</strong></span><span>RATE / ROOM / NIGHT <strong>${escapeHtml(formatInr(booking.pricePerNight))}</strong></span></div>${paymentButton} ${canCancel ? `<button class="mini-action danger-text" data-action="cancel-booking" data-id="${escapeHtml(booking.id)}">Cancel reservation</button>` : ""}</article>`;
      }).join("")}</div>` : `<div class="empty-ratings">No reservations yet. Find a hotel and check room availability to get started.</div>`}`;
    return bookings;
  } catch (error) {
    section.innerHTML = `<div class="notice notice-error">${escapeHtml(error.message)}</div>`;
    return [];
  }
}

async function startBookingCheckout(bookingId) {
  try {
    const checkout = await request(`/hotels/bookings/${encodeURIComponent(bookingId)}/checkout`, {
      method: "POST"
    });
    if (typeof window.Razorpay !== "function") {
      throw new Error("Razorpay Checkout could not be loaded. Check your connection and try again.");
    }
    if (!checkout?.keyId || !checkout?.orderId || !checkout?.amount) {
      throw new Error("Razorpay did not return complete checkout details.");
    }
    const razorpayCheckout = new window.Razorpay({
      key: checkout.keyId,
      order_id: checkout.orderId,
      amount: checkout.amount,
      currency: checkout.currency,
      name: checkout.name,
      description: checkout.description,
      prefill: checkout.prefillEmail ? { email: checkout.prefillEmail } : {},
      notes: { booking_id: bookingId },
      handler: () => {
        showNotice("Payment submitted. Waiting for secure confirmation…", "info");
        refreshBookingAfterPayment(bookingId);
      },
      modal: {
        ondismiss: () => loadMyBookings({ scroll: false })
      }
    });
    razorpayCheckout.on("payment.failed", (event) => {
      showNotice(event.error?.description || "Payment failed. You can retry from My trips.", "error");
      loadMyBookings({ scroll: false });
    });
    razorpayCheckout.open();
  } catch (error) {
    showNotice(error.message, "error");
  }
}

async function refreshBookingAfterPayment(bookingId) {
  for (let attempt = 0; attempt < 10; attempt++) {
    const bookings = await loadMyBookings({ scroll: false });
    const booking = bookings.find((item) => String(item.id) === String(bookingId));
    if (booking?.paymentStatus === "PAID" || booking?.status === "CONFIRMED") {
      showNotice("Payment received and booking confirmed.", "success");
      return;
    }
    if (attempt < 9) await new Promise((resolve) => window.setTimeout(resolve, 1500));
  }
  showNotice("Payment received. Confirmation is still processing; check My trips again shortly.", "info");
}

async function changeBookingStatus(bookingId, status) {
  try {
    await request(`/hotels/bookings/${encodeURIComponent(bookingId)}/status`, {
      method: "PUT",
      body: JSON.stringify({ status })
    });
    reloadAfterBookingChange();
  } catch (error) {
    showNotice(error.message, "error");
  }
}

async function cancelBooking(bookingId) {
  if (!window.confirm("Cancel this reservation? The rooms will become available again.")) return;
  try {
    await request(`/hotels/bookings/${encodeURIComponent(bookingId)}`, { method: "DELETE" });
    reloadAfterBookingChange();
  } catch (error) {
    showNotice(error.message, "error");
  }
}

function reloadAfterBookingChange() {
  const view = !$("#my-bookings").hidden ? "my-bookings"
    : isAdmin() ? state.adminTab : "";
  if (view) sessionStorage.setItem(BOOKING_RELOAD_VIEW_KEY, view);
  const url = new URL(window.location.href);
  url.searchParams.set(BOOKING_REFRESH_PARAM, String(Date.now()));
  window.location.assign(url.href);
}

function openRoomForm(roomTypeId = null) {
  const form = $("#room-form");
  form.reset();
  $("#room-form-error").hidden = true;
  const room = roomTypeId
    ? state.roomTypes.find((item) => String(item.id) === String(roomTypeId))
    : null;
  $("#room-form-title").innerHTML = room ? "Edit <em>room inventory.</em>" : "Add a <em>room type.</em>";
  form.elements.roomTypeId.value = room?.id || "";
  form.elements.name.value = room?.name || "";
  form.elements.description.value = room?.description || "";
  form.elements.maxGuests.value = room?.maxGuests || 2;
  form.elements.totalRooms.value = room?.totalRooms || 1;
  form.elements.pricePerNight.value = room?.pricePerNight || "";
  $("#room-dialog").showModal();
}

async function submitRoomType(event) {
  event.preventDefault();
  const form = event.currentTarget;
  const error = $("#room-form-error");
  error.hidden = true;
  const roomTypeId = form.elements.roomTypeId.value;
  const body = JSON.stringify({
    name: form.elements.name.value.trim(),
    description: form.elements.description.value.trim(),
    maxGuests: Number(form.elements.maxGuests.value),
    totalRooms: Number(form.elements.totalRooms.value),
    pricePerNight: Number(form.elements.pricePerNight.value)
  });
  const path = roomTypeId
    ? `/hotels/rooms/${encodeURIComponent(roomTypeId)}`
    : `/hotels/${encodeURIComponent(state.selectedHotel.id)}/rooms`;
  try {
    await request(path, { method: roomTypeId ? "PUT" : "POST", body });
    $("#room-dialog").close();
    showNotice(roomTypeId ? "Room inventory updated." : "Room type added.", "success");
    await showHotel(state.selectedHotel.id);
  } catch (requestError) {
    error.textContent = requestError.message;
    error.hidden = false;
  }
}

async function deleteRoomType(roomTypeId) {
  if (!window.confirm("Remove this room type? Room types with any booking history cannot be deleted.")) return;
  try {
    await request(`/hotels/rooms/${encodeURIComponent(roomTypeId)}`, { method: "DELETE" });
    showNotice("Room type removed.", "success");
    await showHotel(state.selectedHotel.id);
  } catch (error) {
    showNotice(error.message, "error");
  }
}

function findById(list, id, key) {
  return list.find((item) => String(item[key]) === String(id));
}

function openHotelForm(id = null) {
  const form = $("#hotel-form");
  form.reset();
  $("#hotel-form-error").hidden = true;
  const hotel = id ? findById(state.adminData.hotels, id, "id") || state.selectedHotel : null;
  $("#hotel-form-title").innerHTML = hotel ? "Edit this <em>stay.</em>" : "Add a <em>hotel.</em>";
  form.elements.id.value = hotel?.id || "";
  form.elements.name.value = hotel?.name || "";
  form.elements.location.value = hotel?.location || "";
  form.elements.about.value = hotel?.about || "";
  $("#hotel-dialog").showModal();
}

async function openRatingForm(id = null, hotelId = null) {
  const form = $("#rating-form");
  form.reset();
  $("#rating-form-error").hidden = true;
  if (!state.adminData.hotels.length) {
    try {
      const result = await request("/hotels/paged?page=0&size=100&sort=name,asc");
      state.adminData.hotels = result.content || [];
    } catch (error) {
      showNotice(error.message, "error");
      return;
    }
  }
  const rating = id ? findById(state.adminData.ratings, id, "ratingId") : null;
  $("#rating-form-title").innerHTML = rating ? "Edit this <em>rating.</em>" : "Add a <em>rating.</em>";
  form.elements.ratingId.value = rating?.ratingId || "";
  form.elements.userId.value = rating?.userId || state.session?.accountId || "";
  form.elements.hotelId.innerHTML = state.adminData.hotels.map((hotel) =>
    `<option value="${escapeHtml(hotel.id)}">${escapeHtml(hotel.name)} — ${escapeHtml(hotel.location)}</option>`).join("");
  form.elements.hotelId.value = hotelId || rating?.hotelId || state.adminData.hotels[0]?.id || "";
  form.elements.rating.value = rating?.rating || "5";
  form.elements.feedback.value = rating?.feedback || "";
  $("#rating-dialog").showModal();
}

function openUserForm(id = null) {
  const form = $("#user-form");
  form.reset();
  $("#user-form-error").hidden = true;
  const user = id ? findById(state.adminData.users, id, "userId") : null;
  $("#user-form-title").innerHTML = user ? "Edit this <em>profile.</em>" : "Add a <em>profile.</em>";
  form.elements.userId.value = user?.userId || "";
  form.elements.name.value = user?.name || "";
  form.elements.email.value = user?.email || "";
  form.elements.about.value = user?.about || "";
  $("#user-dialog").showModal();
}

async function submitHotel(event) {
  event.preventDefault();
  const form = event.currentTarget;
  const error = $("#hotel-form-error");
  error.hidden = true;
  const id = form.elements.id.value;
  const body = JSON.stringify({
    name: form.elements.name.value.trim(),
    location: form.elements.location.value.trim(),
    about: form.elements.about.value.trim()
  });
  try {
    await request(id ? `/hotels/${encodeURIComponent(id)}` : "/hotels", {
      method: id ? "PUT" : "POST", body
    });
    $("#hotel-dialog").close();
    showNotice(id ? "Hotel updated." : "Hotel added to the collection.", "success");
    await Promise.all([loadHotels(state.hotelPage), loadAdminTab("hotels")]);
    if (state.selectedHotel?.id === id) await showHotel(id);
  } catch (requestError) {
    error.textContent = requestError.message;
    error.hidden = false;
  }
}

async function submitRating(event) {
  event.preventDefault();
  const form = event.currentTarget;
  const error = $("#rating-form-error");
  error.hidden = true;
  const id = form.elements.ratingId.value;
  const body = JSON.stringify({
    userId: form.elements.userId.value.trim(),
    hotelId: form.elements.hotelId.value,
    rating: form.elements.rating.value,
    feedback: form.elements.feedback.value.trim()
  });
  try {
    await request(id ? `/ratings/${encodeURIComponent(id)}` : "/ratings", {
      method: id ? "PUT" : "POST", body
    });
    $("#rating-dialog").close();
    showNotice(id ? "Rating updated." : "Rating added.", "success");
    const selectedTab = state.adminTab;
    await Promise.all([loadAdminTab("ratings"), loadHotels(state.hotelPage)]);
    if (state.selectedHotel) await showHotel(state.selectedHotel.id);
    if (selectedTab !== "ratings") await loadAdminTab(selectedTab);
  } catch (requestError) {
    error.textContent = requestError.message;
    error.hidden = false;
  }
}

async function submitUser(event) {
  event.preventDefault();
  const form = event.currentTarget;
  const error = $("#user-form-error");
  error.hidden = true;
  const id = form.elements.userId.value;
  const body = JSON.stringify({
    name: form.elements.name.value.trim(),
    email: form.elements.email.value.trim(),
    about: form.elements.about.value.trim()
  });
  try {
    await request(id ? `/users/${encodeURIComponent(id)}` : "/users", {
      method: id ? "PUT" : "POST", body
    });
    $("#user-dialog").close();
    showNotice(id ? "Guest profile updated." : "Guest profile added.", "success");
    await loadAdminTab("users");
  } catch (requestError) {
    error.textContent = requestError.message;
    error.hidden = false;
  }
}

async function deleteRecord(type, id) {
  const labels = { hotel: "hotel", rating: "rating", user: "user" };
  if (!window.confirm(`Delete this ${labels[type]}? This action cannot be undone.`)) return;
  const base = type === "hotel" ? "/hotels" : type === "rating" ? "/ratings" : "/users";
  try {
    await request(`${base}/${encodeURIComponent(id)}`, { method: "DELETE" });
    showNotice(`${labels[type][0].toUpperCase()}${labels[type].slice(1)} deleted.`, "success");
    if (type === "hotel" && state.selectedHotel?.id === id) closeDetail();
    await Promise.all([
      loadHotels(Math.min(state.hotelPage, Math.max(state.hotelTotalPages - 1, 0))),
      loadAdminTab(state.adminTab)
    ]);
  } catch (error) {
    showNotice(error.message, "error");
  }
}

document.addEventListener("click", async (event) => {
  const tab = event.target.closest("[data-admin-tab]");
  if (tab) {
    await loadAdminTab(tab.dataset.adminTab);
    return;
  }
  const mode = event.target.closest("[data-auth-mode]");
  if (mode) {
    state.authMode = mode.dataset.authMode;
    renderAuthMode();
    $("#auth-error").hidden = true;
    return;
  }
  const actionElement = event.target.closest("[data-action]");
  if (!actionElement) return;
  if (actionElement.tagName === "A") event.preventDefault();
  const { action, id, page, hotelId } = actionElement.dataset;
  switch (action) {
    case "home":
      window.scrollTo({ top: 0, behavior: "smooth" });
      break;
    case "hotels":
      $("#hotels").scrollIntoView({ behavior: "smooth" });
      break;
    case "auth-login":
      openAuth("login");
      break;
    case "auth-register":
      openAuth("register");
      break;
    case "admin-login":
      openAuth("admin");
      break;
    case "forgot-password":
      openForgotPassword();
      break;
    case "recovery-back":
      showRecoveryView(null);
      renderAuthMode();
      break;
    case "logout":
      logout();
      break;
    case "my-bookings":
      await loadMyBookings();
      break;
    case "close-bookings":
      $("#my-bookings").hidden = true;
      break;
    case "hotel-page":
      await loadHotels(Number(page));
      $("#hotels").scrollIntoView({ behavior: "smooth" });
      break;
    case "hotel-detail":
      await showHotel(id);
      break;
    case "close-detail":
      closeDetail();
      break;
    case "reload-hotels":
      await loadHotels(state.hotelPage);
      break;
    case "add-hotel":
      openHotelForm();
      break;
    case "edit-hotel":
      openHotelForm(id);
      break;
    case "delete-hotel":
      await deleteRecord("hotel", id);
      break;
    case "add-rating":
      await openRatingForm(null, hotelId);
      break;
    case "edit-rating":
      await openRatingForm(id);
      break;
    case "delete-rating":
      await deleteRecord("rating", id);
      break;
    case "delete-user":
      await deleteRecord("user", id);
      break;
    case "add-room":
      openRoomForm();
      break;
    case "edit-room":
      openRoomForm(id);
      break;
    case "delete-room":
      await deleteRoomType(id);
      break;
    case "reserve-room":
      openBookingForm(id);
      break;
    case "booking-status":
      await changeBookingStatus(id, actionElement.dataset.status);
      break;
    case "booking-check-in":
      await updateBookingStay(id, "check-in");
      break;
    case "booking-check-out":
      await updateBookingStay(id, "check-out");
      break;
    case "booking-assign-rooms":
      await assignBookingRooms(id);
      break;
    case "room-status":
      await updateRoomUnitStatus(id, actionElement.dataset.status);
      break;
    case "cancel-booking":
      await cancelBooking(id);
      break;
    case "pay-booking":
      await startBookingCheckout(id);
      break;
    case "add-user":
      openUserForm();
      break;
    case "edit-user":
      openUserForm(id);
      break;
    default:
      break;
  }
});

$("#auth-form").addEventListener("submit", submitAuth);
$("#forgot-password-form").addEventListener("submit", submitForgotPassword);
$("#reset-password-form").addEventListener("submit", submitResetPassword);
$("#hotel-form").addEventListener("submit", submitHotel);
$("#rating-form").addEventListener("submit", submitRating);
$("#user-form").addEventListener("submit", submitUser);
$("#room-form").addEventListener("submit", submitRoomType);
$("#booking-form").addEventListener("submit", submitBooking);

document.addEventListener("submit", (event) => {
  if (event.target.id === "availability-form") {
    event.preventDefault();
    loadAvailability(event.target);
  }
});

document.addEventListener("change", (event) => {
  if (event.target.matches("#availability-form [name=checkIn]")) {
    const checkOut = $("#availability-form [name=checkOut]");
    const nextDay = new Date(`${event.target.value}T00:00:00`);
    nextDay.setDate(nextDay.getDate() + 1);
    checkOut.min = localDateString(nextDay);
    if (checkOut.value < checkOut.min) checkOut.value = checkOut.min;
  }
});

$("#auth-dialog").addEventListener("click", (event) => {
  if (event.target === event.currentTarget) event.currentTarget.close();
});
$("#hotel-dialog").addEventListener("click", (event) => {
  if (event.target === event.currentTarget) event.currentTarget.close();
});
$("#rating-dialog").addEventListener("click", (event) => {
  if (event.target === event.currentTarget) event.currentTarget.close();
});
$("#user-dialog").addEventListener("click", (event) => {
  if (event.target === event.currentTarget) event.currentTarget.close();
});
$("#room-dialog").addEventListener("click", (event) => {
  if (event.target === event.currentTarget) event.currentTarget.close();
});
$("#booking-dialog").addEventListener("click", (event) => {
  if (event.target === event.currentTarget) event.currentTarget.close();
});

function initialize() {
  $("#year").textContent = new Date().getFullYear();
  renderTopbar();
  loadHotels();
  const currentUrl = new URL(window.location.href);
  if (currentUrl.searchParams.has(BOOKING_REFRESH_PARAM)) {
    currentUrl.searchParams.delete(BOOKING_REFRESH_PARAM);
    window.history.replaceState(null, "", `${currentUrl.pathname}${currentUrl.search}${currentUrl.hash}`);
  }
  const bookingReloadView = sessionStorage.getItem(BOOKING_RELOAD_VIEW_KEY);
  sessionStorage.removeItem(BOOKING_RELOAD_VIEW_KEY);
  if (isAdmin()) {
    $("#admin-panel").hidden = false;
    const adminTabs = ["hotels", "ratings", "users", "bookings", "occupancy"];
    loadAdminTab(adminTabs.includes(bookingReloadView) ? bookingReloadView : "hotels");
  } else if (roleList().includes("USER")) {
    if (bookingReloadView === "my-bookings") {
      loadMyBookings();
    } else {
      ensureGuestProfile().catch((error) => {
        showNotice(`Your account is signed in, but your guest profile could not be added to the user list: ${error.message}.`, "error");
      });
    }
  }
  const resetUrl = new URL(window.location.href);
  const resetToken = resetUrl.searchParams.get("resetToken");
  if (resetToken) {
    resetUrl.searchParams.delete("resetToken");
    window.history.replaceState(null, "", `${resetUrl.pathname}${resetUrl.search}${resetUrl.hash}`);
    $("#reset-password-form [name=token]").value = resetToken;
    $("#reset-password-error").textContent = "";
    $("#reset-password-error").hidden = true;
    state.authMode = "login";
    showRecoveryView("reset");
    $("#auth-dialog").showModal();
  }
}
initialize();
