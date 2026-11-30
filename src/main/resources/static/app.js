const api = async (url, opts={}) => {
  const res = await fetch(url, { headers: {'Content-Type':'application/json', ...(opts.headers||{})}, ...opts });
  const text = await res.text();
  let data; try { data = text ? JSON.parse(text) : {}; } catch { data = {error: text}; }
  if (!res.ok) throw new Error(data.error || 'Request failed');
  return data;
};
const $ = id => document.getElementById(id);
let doctors=[], patients=[], appts=[];

function toast(msg, err=false){ const t=$('toast'); t.textContent=msg; t.className='toast show'+(err?' err':''); setTimeout(()=>t.className='toast',2800); }
function esc(s){ return String(s??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c])); }

async function loadAll(){
  [doctors, patients, appts] = await Promise.all([api('/api/doctors'), api('/api/patients'), api('/api/appointments')]);
  render();
}

function render(){
  $('stats').innerHTML = [
    ['Doctors', doctors.length], ['Patients', patients.length], ['Appointments', appts.length],
    ['Available Doctors', doctors.filter(d=>d.available).length]
  ].map(([k,v])=>`<div class="stat"><strong>${v}</strong>${k}</div>`).join('');

  $('doctorsBody').innerHTML = doctors.map(d=>`<tr>
    <td>${Number(d.id)}</td><td>${esc(d.name)}</td><td>${esc(d.specialization)}</td>
    <td>${esc(d.email)}<div class="muted">${esc(d.phone)}</div></td>
    <td>${esc(d.availability||'-')}</td>
    <td><span class="pill ${d.available?'ok':'bad'}">${d.available?'Available':'Unavailable'}</span></td>
    <td class="row-actions">
      <button type="button" class="small secondary" data-action="edit-doctor" data-id="${Number(d.id)}">Edit</button>
      <button type="button" class="small" data-action="toggle-doctor" data-id="${Number(d.id)}" data-available="${!d.available}">${d.available?'Set Unavailable':'Set Available'}</button>
      <button type="button" class="small danger" data-action="delete-doctor" data-id="${Number(d.id)}">Delete</button>
    </td></tr>`).join('') || '<tr><td colspan="7" class="muted">No doctors added yet.</td></tr>';

  $('patientsBody').innerHTML = patients.map(p=>`<tr>
    <td>${Number(p.id)}</td><td>${esc(p.name)}</td><td>${Number(p.age)}</td><td>${esc(p.gender)}</td>
    <td>${esc(p.email)}<div class="muted">${esc(p.phone)}</div></td>
    <td class="row-actions">
      <button type="button" class="small secondary" data-action="edit-patient" data-id="${Number(p.id)}">Edit</button>
      <button type="button" class="small danger" data-action="delete-patient" data-id="${Number(p.id)}">Delete</button>
    </td></tr>`).join('') || '<tr><td colspan="6" class="muted">No patients added yet.</td></tr>';

  const dMap = Object.fromEntries(doctors.map(d=>[d.id,d]));
  const pMap = Object.fromEntries(patients.map(p=>[p.id,p]));
  $('apptsBody').innerHTML = appts.map(a=>{ const d=dMap[a.doctorId], p=pMap[a.patientId];
    return `<tr>
      <td>${Number(a.id)}</td><td>${esc(p?p.name:'Unknown')} <span class="muted">#${Number(a.patientId)}</span></td>
      <td>${esc(d?d.name:'Unknown')} <span class="muted">${esc(d?d.specialization:'')}</span></td>
      <td>${esc(a.date)}</td><td>${esc(a.time)}</td><td>${esc(a.reason||'-')}</td>
      <td><span class="pill ${a.status==='BOOKED'?'ok':'neutral'}">${esc(a.status)}</span></td>
      <td class="row-actions">
        ${a.status==='BOOKED'?`<button type="button" class="small secondary" data-action="cancel-appt" data-id="${Number(a.id)}">Cancel</button>`:''}
        <button type="button" class="small danger" data-action="delete-appt" data-id="${Number(a.id)}">Delete</button>
      </td></tr>`; }).join('') || '<tr><td colspan="8" class="muted">No appointments yet.</td></tr>';

  $('apptPatient').innerHTML = '<option value="">Select patient</option>' + patients.map(p=>`<option value="${Number(p.id)}">${esc(p.name)} (#${Number(p.id)})</option>`).join('');
  $('apptDoctor').innerHTML = '<option value="">Select available doctor</option>' + doctors.filter(d=>d.available).map(d=>`<option value="${Number(d.id)}">${esc(d.name)} - ${esc(d.specialization)}</option>`).join('');
}

$('doctorsBody').addEventListener('click', e => {
  const btn = e.target.closest('button[data-action]');
  if (!btn) return;
  const id = Number(btn.dataset.id);
  if (btn.dataset.action === 'edit-doctor') editDoctor(id);
  else if (btn.dataset.action === 'toggle-doctor') toggleAvail(id, btn.dataset.available === 'true');
  else if (btn.dataset.action === 'delete-doctor') delDoctor(id);
});
$('patientsBody').addEventListener('click', e => {
  const btn = e.target.closest('button[data-action]');
  if (!btn) return;
  const id = Number(btn.dataset.id);
  if (btn.dataset.action === 'edit-patient') editPatient(id);
  else if (btn.dataset.action === 'delete-patient') delPatient(id);
});
$('apptsBody').addEventListener('click', e => {
  const btn = e.target.closest('button[data-action]');
  if (!btn) return;
  const id = Number(btn.dataset.id);
  if (btn.dataset.action === 'cancel-appt') cancelAppt(id);
  else if (btn.dataset.action === 'delete-appt') delAppt(id);
});

$('doctorForm').addEventListener('submit', async e=>{
  e.preventDefault();
  const id = $('doctorId').value;
  const body = {name:$('docName').value, specialization:$('docSpec').value, email:$('docEmail').value, phone:$('docPhone').value, availability:$('docAvail').value, available:$('docAvailable').checked};
  try {
    if (id) await api('/api/doctors/'+id, {method:'PUT', body:JSON.stringify(body)});
    else await api('/api/doctors', {method:'POST', body:JSON.stringify(body)});
    resetDoctor(); toast(id?'Doctor updated':'Doctor added'); loadAll();
  } catch(err){ toast(err.message,true); }
});
$('docReset').onclick = resetDoctor;
function resetDoctor(){ $('doctorId').value=''; $('doctorForm').reset(); $('docAvailable').checked=true; $('docSubmit').textContent='Add Doctor'; }
window.editDoctor = id => { const d=doctors.find(x=>x.id===id); if(!d) return; $('doctorId').value=d.id; $('docName').value=d.name; $('docSpec').value=d.specialization; $('docEmail').value=d.email; $('docPhone').value=d.phone; $('docAvail').value=d.availability; $('docAvailable').checked=d.available; $('docSubmit').textContent='Update Doctor'; window.scrollTo({top:0,behavior:'smooth'}); };
window.toggleAvail = async (id, available) => { try { await api('/api/doctors/'+id,{method:'PUT',body:JSON.stringify({available})}); toast('Availability updated'); loadAll(); } catch(e){ toast(e.message,true);} };
window.delDoctor = async id => { if(!confirm('Delete this doctor?')) return; try { await api('/api/doctors/'+id,{method:'DELETE'}); toast('Doctor deleted'); loadAll(); } catch(e){ toast(e.message,true);} };

$('patientForm').addEventListener('submit', async e=>{
  e.preventDefault();
  const id = $('patientId').value;
  const body = {name:$('patName').value, age:parseInt($('patAge').value||'0',10), gender:$('patGender').value, phone:$('patPhone').value, email:$('patEmail').value};
  try {
    if (id) await api('/api/patients/'+id,{method:'PUT',body:JSON.stringify(body)});
    else await api('/api/patients',{method:'POST',body:JSON.stringify(body)});
    resetPatient(); toast(id?'Patient updated':'Patient added'); loadAll();
  } catch(err){ toast(err.message,true); }
});
$('patReset').onclick = resetPatient;
function resetPatient(){ $('patientId').value=''; $('patientForm').reset(); $('patSubmit').textContent='Add Patient'; }
window.editPatient = id => { const p=patients.find(x=>x.id===id); if(!p) return; $('patientId').value=p.id; $('patName').value=p.name; $('patAge').value=p.age; $('patGender').value=p.gender; $('patPhone').value=p.phone; $('patEmail').value=p.email; $('patSubmit').textContent='Update Patient'; };
window.delPatient = async id => { if(!confirm('Delete this patient?')) return; try { await api('/api/patients/'+id,{method:'DELETE'}); toast('Patient deleted'); loadAll(); } catch(e){ toast(e.message,true);} };

$('apptForm').addEventListener('submit', async e=>{
  e.preventDefault();
  const body = {patientId:parseInt($('apptPatient').value,10), doctorId:parseInt($('apptDoctor').value,10), date:$('apptDate').value, time:$('apptTime').value, reason:$('apptReason').value};
  try { await api('/api/appointments',{method:'POST',body:JSON.stringify(body)}); $('apptForm').reset(); toast('Appointment booked'); loadAll(); }
  catch(err){ toast(err.message,true); }
});
window.cancelAppt = async id => { try { await api('/api/appointments/'+id,{method:'PUT',body:JSON.stringify({status:'CANCELLED'})}); toast('Appointment cancelled'); loadAll(); } catch(e){ toast(e.message,true);} };
window.delAppt = async id => { if(!confirm('Delete this appointment?')) return; try { await api('/api/appointments/'+id,{method:'DELETE'}); toast('Appointment deleted'); loadAll(); } catch(e){ toast(e.message,true);} };

loadAll().catch(e=>toast(e.message,true));