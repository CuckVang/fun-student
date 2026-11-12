// Логика интерфейса Fun Student: вход, студенты, пользователи
const API = '/api/v1';
const ROLES = ['SUPER_ADMIN', 'ADMIN', 'TEACHER'];
const ROLE_NAMES = { SUPER_ADMIN: 'Суперадмин', ADMIN: 'Админ', TEACHER: 'Преподаватель' };

const $ = (s) => document.querySelector(s);
const esc = (v) => String(v ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

let session = loadSession();
let students = [];

/* ---------- сессия ---------- */
function loadSession() {
  try {
    const s = JSON.parse(localStorage.getItem('session'));
    if (s && s.expiresAt > Date.now()) return s;
  } catch (e) {}
  return null;
}
function saveSession(s) {
  session = s;
  try { s ? localStorage.setItem('session', JSON.stringify(s)) : localStorage.removeItem('session'); } catch (e) {}
}
const hasRole = (...r) => session && r.some(x => session.roles.includes(x));

/* ---------- запросы ---------- */
async function api(path, { method = 'GET', body } = {}) {
  const headers = { 'Content-Type': 'application/json' };
  if (session) headers.Authorization = 'Bearer ' + session.token;
  const res = await fetch(API + path, { method, headers, body: body ? JSON.stringify(body) : undefined });
  const text = await res.text();
  let data = null;
  try { data = text ? JSON.parse(text) : null; } catch (e) { data = text; }
  if (!res.ok) {
    if (res.status === 401 && path !== '/auth/login') { logout(); throw new Error('Сессия истекла, войдите снова'); }
    const msg = (data && (data.message || data.error)) ||
      (res.status === 403 ? 'Недостаточно прав' : res.status === 401 ? 'Неверный email или пароль' : 'Ошибка ' + res.status);
    throw new Error(msg);
  }
  return data;
}

/* ---------- уведомления ---------- */
let toastTimer;
function toast(msg, type = '') {
  let el = $('.toast');
  if (!el) { el = document.createElement('div'); document.body.appendChild(el); }
  el.className = 'toast ' + type;
  el.textContent = msg;
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.remove(), 3000);
}

/* ---------- модальные окна ---------- */
function openModal(html, onSubmit) {
  const root = $('#modalRoot');
  root.innerHTML = `<div class="overlay"><form class="modal">${html}</form></div>`;
  const overlay = root.firstElementChild, form = overlay.firstElementChild;
  overlay.addEventListener('mousedown', e => { if (e.target === overlay) closeModal(); });
  form.querySelectorAll('[data-close]').forEach(b => b.addEventListener('click', closeModal));
  form.addEventListener('submit', async e => {
    e.preventDefault();
    if (!onSubmit) return closeModal();
    const btn = form.querySelector('[type=submit]');
    btn.disabled = true;
    try { await onSubmit(form); closeModal(); }
    catch (err) { toast(err.message, 'err'); }
    finally { btn.disabled = false; }
  });
  const first = form.querySelector('input'); if (first) first.focus();
  return form;
}
function closeModal() { $('#modalRoot').innerHTML = ''; }
document.addEventListener('keydown', e => { if (e.key === 'Escape') closeModal(); });

/* ---------- вход / выход ---------- */
$('#loginForm').addEventListener('submit', async e => {
  e.preventDefault();
  const err = $('#loginError'); err.classList.add('hidden');
  try {
    const email = $('#email').value.trim();
    const r = await api('/auth/login', { method: 'POST', body: { email, password: $('#password').value } });
    saveSession({
      token: r.token, email,
      roles: (r.roles || []).map(x => x.replace(/^ROLE_/, '')),
      expiresAt: Date.now() + (r.expiresIn || 3600) * 1000
    });
    $('#password').value = '';
    render();
  } catch (ex) {
    err.textContent = ex.message; err.classList.remove('hidden');
  }
});
document.querySelectorAll('[data-demo]').forEach(b => b.addEventListener('click', () => {
  const [e, p] = b.dataset.demo.split(':');
  $('#email').value = e; $('#password').value = p;
  $('#loginForm').requestSubmit();
}));
$('#logoutBtn').addEventListener('click', logout);
function logout() { saveSession(null); closeModal(); render(); }

/* ---------- общий рендер ---------- */
let currentTab = null;
function render() {
  $('#loginView').classList.toggle('hidden', !!session);
  $('#appView').classList.toggle('hidden', !session);
  if (!session) { $('#email').focus(); return; }

  $('#whoEmail').textContent = session.email;
  $('#whoRoles').textContent = session.roles.map(r => ROLE_NAMES[r] || r).join(', ');
  document.querySelectorAll('.admin-only').forEach(el => el.classList.toggle('hidden', !hasRole('ADMIN')));

  const tabs = [];
  if (hasRole('ADMIN', 'TEACHER')) tabs.push(['students', 'Студенты']);
  if (hasRole('SUPER_ADMIN')) tabs.push(['users', 'Пользователи']);
  $('#nav').innerHTML = tabs.map(([id, t]) => `<button data-tab="${id}">${t}</button>`).join('');
  $('#nav').querySelectorAll('button').forEach(b => b.addEventListener('click', () => showTab(b.dataset.tab)));

  if (!tabs.length) return showTab('noAccess');
  showTab(tabs.some(t => t[0] === currentTab) ? currentTab : tabs[0][0]);
}
function showTab(id) {
  currentTab = id;
  ['students', 'users', 'noAccess'].forEach(t => $('#' + t + 'Tab').classList.toggle('hidden', t !== id));
  $('#nav').querySelectorAll('button').forEach(b => b.classList.toggle('active', b.dataset.tab === id));
  if (id === 'students') loadStudents();
  if (id === 'users') loadUsers();
}

/* ---------- студенты ---------- */
async function loadStudents() {
  $('#studentsBody').innerHTML = `<tr><td colspan="4" class="empty">Загрузка…</td></tr>`;
  try {
    const r = await api('/student');
    students = (r && r.response) || [];
    $('#studentsCount').textContent = '· ' + (r.totalCount ?? students.length);
    drawStudents();
  } catch (e) {
    $('#studentsBody').innerHTML = `<tr><td colspan="4" class="empty">${esc(e.message)}</td></tr>`;
  }
}
function drawStudents() {
  const q = $('#studentSearch').value.trim().toLowerCase();
  const list = students.filter(s => !q || `${s.name} ${s.surname}`.toLowerCase().includes(q));
  const admin = hasRole('ADMIN');
  $('#studentsBody').innerHTML = list.length ? list.map(s => `
    <tr class="clickable" data-id="${s.id}">
      <td class="muted">${s.id}</td><td>${esc(s.name)}</td><td>${esc(s.surname)}</td>
      ${admin ? `<td class="actions">
        <button class="btn sm" data-edit="${s.id}">Изменить</button>
        <button class="btn sm danger" data-del="${s.id}">Удалить</button></td>` : ''}
    </tr>`).join('')
    : `<tr><td colspan="4" class="empty">${q ? 'Ничего не найдено' : 'Студентов пока нет'}</td></tr>`;
}
$('#studentSearch').addEventListener('input', drawStudents);
$('#studentsBody').addEventListener('click', e => {
  const edit = e.target.closest('[data-edit]'), del = e.target.closest('[data-del]'), row = e.target.closest('tr[data-id]');
  if (edit) return editStudent(edit.dataset.edit);
  if (del) return deleteStudent(del.dataset.del);
  if (row) showStudent(row.dataset.id);
});

async function showStudent(id) {
  try {
    const s = await api('/student/' + id);
    openModal(`
      <h3>${esc(s.name)} ${esc(s.surname)}</h3>
      <dl>
        <dt>ID</dt><dd>${s.id}</dd>
        <dt>Телефон</dt><dd>${esc(s.phoneNumber) || '<span class="muted">—</span>'}</dd>
        <dt>Email</dt><dd>${esc(s.email) || '<span class="muted">—</span>'}</dd>
      </dl>
      <div class="foot">
        ${hasRole('ADMIN') ? `<button type="button" class="btn" id="toEdit">Изменить</button>` : ''}
        <button type="submit" class="btn primary">Закрыть</button>
      </div>`);
    const b = $('#toEdit'); if (b) b.addEventListener('click', () => editStudent(id, s));
  } catch (e) { toast(e.message, 'err'); }
}

$('#addStudentBtn').addEventListener('click', () => {
  openModal(`
    <h3>Новый студент</h3>
    <div class="field"><label>Имя</label><input name="name" type="text" required></div>
    <div class="field"><label>Фамилия</label><input name="surname" type="text" required></div>
    <div class="field"><label>Телефон</label><input name="phone" type="tel"></div>
    <div class="field"><label>Email</label><input name="email" type="email"></div>
    <div class="foot"><button type="button" class="btn" data-close>Отмена</button>
      <button type="submit" class="btn primary">Сохранить</button></div>`,
    async f => {
      await api('/student/save', { method: 'POST', body: {
        name: f.name.value.trim(), surname: f.surname.value.trim(),
        phone_number: f.phone.value.trim() || null, email: f.email.value.trim() || null } });
      toast('Студент добавлен', 'ok'); loadStudents();
    });
});

async function editStudent(id, s) {
  try { s = s || await api('/student/' + id); } catch (e) { return toast(e.message, 'err'); }
  openModal(`
    <h3>${esc(s.name)} ${esc(s.surname)}</h3>
    <p class="muted" style="margin-top:-8px;font-size:13px">Можно изменить телефон и email.</p>
    <div class="field"><label>Телефон</label><input name="phone" type="tel" value="${esc(s.phoneNumber)}"></div>
    <div class="field"><label>Email</label><input name="email" type="email" value="${esc(s.email)}"></div>
    <div class="foot"><button type="button" class="btn" data-close>Отмена</button>
      <button type="submit" class="btn primary">Сохранить</button></div>`,
    async f => {
      await api('/student/' + id, { method: 'PUT', body: { phoneNumber: f.phone.value.trim(), email: f.email.value.trim() } });
      toast('Изменения сохранены', 'ok'); loadStudents();
    });
}

function deleteStudent(id) {
  const s = students.find(x => String(x.id) === String(id)) || {};
  openModal(`
    <h3>Удалить студента?</h3>
    <p>${esc(s.name)} ${esc(s.surname)} будет удалён без возможности восстановления.</p>
    <div class="foot"><button type="button" class="btn" data-close>Отмена</button>
      <button type="submit" class="btn primary" style="background:var(--danger);border-color:var(--danger)">Удалить</button></div>`,
    async () => { await api('/student/' + id, { method: 'DELETE' }); toast('Студент удалён', 'ok'); loadStudents(); });
}

/* ---------- пользователи ---------- */
let users = [];
async function loadUsers() {
  $('#usersBody').innerHTML = `<tr><td colspan="4" class="empty">Загрузка…</td></tr>`;
  try {
    const r = await api('/users');
    users = (r && r.responses) || [];
    $('#usersCount').textContent = '· ' + (r.totalCount ?? users.length);
    $('#usersBody').innerHTML = users.length ? users.map(u => `
      <tr>
        <td class="muted">${u.id}</td><td>${esc(u.email)}</td>
        <td>${(u.roles || []).map(r => `<span class="tag">${esc(ROLE_NAMES[r] || r)}</span>`).join('')}</td>
        <td class="actions">
          <button class="btn sm" data-uedit="${u.id}">Роли</button>
          ${u.email === session.email ? '' : `<button class="btn sm danger" data-udel="${u.id}">Удалить</button>`}
        </td>
      </tr>`).join('') : `<tr><td colspan="4" class="empty">Пользователей нет</td></tr>`;
  } catch (e) {
    $('#usersBody').innerHTML = `<tr><td colspan="4" class="empty">${esc(e.message)}</td></tr>`;
  }
}
const roleChecks = (selected = []) => `<div class="checks">${ROLES.map(r =>
  `<label><input type="checkbox" name="roles" value="${r}" ${selected.includes(r) ? 'checked' : ''}> ${ROLE_NAMES[r]}</label>`).join('')}</div>`;
const pickedRoles = f => [...f.querySelectorAll('[name=roles]:checked')].map(i => i.value);

$('#addUserBtn').addEventListener('click', () => {
  openModal(`
    <h3>Новый пользователь</h3>
    <div class="field"><label>Email</label><input name="email" type="email" required></div>
    <div class="field"><label>Пароль</label><input name="password" type="password" required></div>
    <div class="field"><label>Роли</label>${roleChecks(['TEACHER'])}</div>
    <div class="foot"><button type="button" class="btn" data-close>Отмена</button>
      <button type="submit" class="btn primary">Создать</button></div>`,
    async f => {
      const roles = pickedRoles(f);
      if (!roles.length) throw new Error('Выберите хотя бы одну роль');
      await api('/users/save', { method: 'POST', body: { email: f.email.value.trim(), password: f.password.value, roles } });
      toast('Пользователь создан', 'ok'); loadUsers();
    });
});

$('#usersBody').addEventListener('click', e => {
  const ed = e.target.closest('[data-uedit]'), del = e.target.closest('[data-udel]');
  const u = users.find(x => String(x.id) === (ed || del || {}).dataset?.[ed ? 'uedit' : 'udel']);
  if (!u) return;
  if (ed) openModal(`
      <h3>Роли: ${esc(u.email)}</h3>
      <div class="field">${roleChecks(u.roles)}</div>
      <div class="foot"><button type="button" class="btn" data-close>Отмена</button>
        <button type="submit" class="btn primary">Сохранить</button></div>`,
    async f => {
      const roles = pickedRoles(f);
      if (!roles.length) throw new Error('Выберите хотя бы одну роль');
      await api('/users/' + u.id, { method: 'PUT', body: { email: u.email, roles } });
      toast('Роли обновлены', 'ok'); loadUsers();
    });
  if (del) openModal(`
      <h3>Удалить пользователя?</h3>
      <p>${esc(u.email)} больше не сможет войти.</p>
      <div class="foot"><button type="button" class="btn" data-close>Отмена</button>
        <button type="submit" class="btn primary" style="background:var(--danger);border-color:var(--danger)">Удалить</button></div>`,
    async () => { await api('/users/' + u.id, { method: 'DELETE' }); toast('Пользователь удалён', 'ok'); loadUsers(); });
});

render();
