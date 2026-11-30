package com.hospital.store;

import com.hospital.model.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

public class DataStore implements HospitalStore {
    private final Path dir;
    private final Path doctorsFile;
    private final Path patientsFile;
    private final Path appointmentsFile;
    private final List<Doctor> doctors = new ArrayList<>();
    private final List<Patient> patients = new ArrayList<>();
    private final List<Appointment> appointments = new ArrayList<>();
    private final AtomicInteger doctorSeq = new AtomicInteger(1);
    private final AtomicInteger patientSeq = new AtomicInteger(1);
    private final AtomicInteger apptSeq = new AtomicInteger(1);

    public DataStore(Path dir) throws IOException {
        this.dir = dir;
        Files.createDirectories(dir);
        doctorsFile = dir.resolve("doctors.json");
        patientsFile = dir.resolve("patients.json");
        appointmentsFile = dir.resolve("appointments.json");
        load();
    }

    public synchronized List<Doctor> getDoctors() { return copyDoctors(); }
    public synchronized List<Patient> getPatients() { return copyPatients(); }
    public synchronized List<Appointment> getAppointments() { return copyAppointments(); }

    public synchronized Doctor addDoctor(String name, String spec, String email, String phone, String availability, boolean available) throws IOException {
        Doctor d = new Doctor(doctorSeq.getAndIncrement(), nz(name), nz(spec), nz(email), nz(phone), nz(availability), available);
        doctors.add(d); saveDoctors(); return copy(d);
    }
    public synchronized Doctor updateDoctor(int id, String name, String spec, String email, String phone, String availability, Boolean available) throws IOException {
        Doctor d = findDoctor(id);
        if (d == null) return null;
        if (name != null) d.name = nz(name);
        if (spec != null) d.specialization = nz(spec);
        if (email != null) d.email = nz(email);
        if (phone != null) d.phone = nz(phone);
        if (availability != null) d.availability = nz(availability);
        if (available != null) d.available = available;
        saveDoctors(); return copy(d);
    }
    public synchronized boolean deleteDoctor(int id) throws IOException {
        Doctor d = findDoctor(id); if (d == null) return false;
        doctors.remove(d); saveDoctors(); return true;
    }

    public synchronized Patient addPatient(String name, int age, String gender, String phone, String email) throws IOException {
        Patient p = new Patient(patientSeq.getAndIncrement(), nz(name), age, nz(gender), nz(phone), nz(email));
        patients.add(p); savePatients(); return copy(p);
    }
    public synchronized Patient updatePatient(int id, String name, Integer age, String gender, String phone, String email) throws IOException {
        Patient p = findPatient(id); if (p == null) return null;
        if (name != null) p.name = nz(name);
        if (age != null) p.age = age;
        if (gender != null) p.gender = nz(gender);
        if (phone != null) p.phone = nz(phone);
        if (email != null) p.email = nz(email);
        savePatients(); return copy(p);
    }
    public synchronized boolean deletePatient(int id) throws IOException {
        Patient p = findPatient(id); if (p == null) return false;
        patients.remove(p); savePatients(); return true;
    }

    public synchronized Appointment addAppointment(int doctorId, int patientId, String date, String time, String reason) throws IOException {
        if (findDoctor(doctorId) == null) throw new IllegalArgumentException("Doctor not found");
        if (findPatient(patientId) == null) throw new IllegalArgumentException("Patient not found");
        Doctor doc = findDoctor(doctorId);
        if (!doc.available) throw new IllegalArgumentException("Doctor is not available");
        for (Appointment a : appointments) {
            if (a.doctorId == doctorId && "BOOKED".equals(a.status) && nz(a.date).equals(nz(date)) && nz(a.time).equals(nz(time))) {
                throw new IllegalArgumentException("Doctor already has an appointment at this time");
            }
        }
        Appointment a = new Appointment(apptSeq.getAndIncrement(), doctorId, patientId, nz(date), nz(time), nz(reason), "BOOKED");
        appointments.add(a); saveAppointments(); return copy(a);
    }
    public synchronized Appointment updateAppointmentStatus(int id, String status) throws IOException {
        Appointment a = findAppointment(id); if (a == null) return null;
        a.status = nz(status); saveAppointments(); return copy(a);
    }
    public synchronized boolean deleteAppointment(int id) throws IOException {
        Appointment a = findAppointment(id); if (a == null) return false;
        appointments.remove(a); saveAppointments(); return true;
    }

    private Doctor findDoctor(int id) { for (Doctor d : doctors) if (d.id == id) return d; return null; }
    private Patient findPatient(int id) { for (Patient p : patients) if (p.id == id) return p; return null; }
    private Appointment findAppointment(int id) { for (Appointment a : appointments) if (a.id == id) return a; return null; }

    private static String nz(String s) { return s == null ? "" : s.trim(); }
    private Doctor copy(Doctor d) { return new Doctor(d.id,d.name,d.specialization,d.email,d.phone,d.availability,d.available); }
    private Patient copy(Patient p) { return new Patient(p.id,p.name,p.age,p.gender,p.phone,p.email); }
    private Appointment copy(Appointment a) { return new Appointment(a.id,a.doctorId,a.patientId,a.date,a.time,a.reason,a.status); }
    private List<Doctor> copyDoctors() { List<Doctor> r=new ArrayList<>(); for (Doctor d:doctors) r.add(copy(d)); return r; }
    private List<Patient> copyPatients() { List<Patient> r=new ArrayList<>(); for (Patient p:patients) r.add(copy(p)); return r; }
    private List<Appointment> copyAppointments() { List<Appointment> r=new ArrayList<>(); for (Appointment a:appointments) r.add(copy(a)); return r; }

    private void load() throws IOException { loadDoctors(); loadPatients(); loadAppointments(); }
    private void loadDoctors() throws IOException {
        if (!Files.exists(doctorsFile)) return;
        for (Map<String,String> m : parseArray(Files.readString(doctorsFile, StandardCharsets.UTF_8))) {
            Doctor d = new Doctor(i(m,"id"), s(m,"name"), s(m,"specialization"), s(m,"email"), s(m,"phone"), s(m,"availability"), b(m,"available"));
            doctors.add(d); doctorSeq.set(Math.max(doctorSeq.get(), d.id+1));
        }
    }
    private void loadPatients() throws IOException {
        if (!Files.exists(patientsFile)) return;
        for (Map<String,String> m : parseArray(Files.readString(patientsFile, StandardCharsets.UTF_8))) {
            Patient p = new Patient(i(m,"id"), s(m,"name"), i(m,"age"), s(m,"gender"), s(m,"phone"), s(m,"email"));
            patients.add(p); patientSeq.set(Math.max(patientSeq.get(), p.id+1));
        }
    }
    private void loadAppointments() throws IOException {
        if (!Files.exists(appointmentsFile)) return;
        for (Map<String,String> m : parseArray(Files.readString(appointmentsFile, StandardCharsets.UTF_8))) {
            Appointment a = new Appointment(i(m,"id"), i(m,"doctorId"), i(m,"patientId"), s(m,"date"), s(m,"time"), s(m,"reason"), s(m,"status"));
            appointments.add(a); apptSeq.set(Math.max(apptSeq.get(), a.id+1));
        }
    }

    private void saveDoctors() throws IOException {
        StringBuilder sb = new StringBuilder("[\n");
        for (int k=0;k<doctors.size();k++){ Doctor d=doctors.get(k);
            sb.append("  {\"id\":").append(d.id).append(",\"name\":").append(js(d.name)).append(",\"specialization\":").append(js(d.specialization))
              .append(",\"email\":").append(js(d.email)).append(",\"phone\":").append(js(d.phone)).append(",\"availability\":").append(js(d.availability))
              .append(",\"available\":").append(d.available).append("}");
            if(k<doctors.size()-1) sb.append(","); sb.append("\n");
        }
        sb.append("]"); Files.writeString(doctorsFile, sb.toString(), StandardCharsets.UTF_8);
    }
    private void savePatients() throws IOException {
        StringBuilder sb = new StringBuilder("[\n");
        for (int k=0;k<patients.size();k++){ Patient p=patients.get(k);
            sb.append("  {\"id\":").append(p.id).append(",\"name\":").append(js(p.name)).append(",\"age\":").append(p.age)
              .append(",\"gender\":").append(js(p.gender)).append(",\"phone\":").append(js(p.phone)).append(",\"email\":").append(js(p.email)).append("}");
            if(k<patients.size()-1) sb.append(","); sb.append("\n");
        }
        sb.append("]"); Files.writeString(patientsFile, sb.toString(), StandardCharsets.UTF_8);
    }
    private void saveAppointments() throws IOException {
        StringBuilder sb = new StringBuilder("[\n");
        for (int k=0;k<appointments.size();k++){ Appointment a=appointments.get(k);
            sb.append("  {\"id\":").append(a.id).append(",\"doctorId\":").append(a.doctorId).append(",\"patientId\":").append(a.patientId)
              .append(",\"date\":").append(js(a.date)).append(",\"time\":").append(js(a.time)).append(",\"reason\":").append(js(a.reason))
              .append(",\"status\":").append(js(a.status)).append("}");
            if(k<appointments.size()-1) sb.append(","); sb.append("\n");
        }
        sb.append("]"); Files.writeString(appointmentsFile, sb.toString(), StandardCharsets.UTF_8);
    }

    static String js(String s) {
        if (s==null) return "\"\"";
        StringBuilder b=new StringBuilder("\"");
        for (int i=0;i<s.length();i++){ char c=s.charAt(i);
            if(c=='\\'||c=='\"') b.append('\\').append(c);
            else if(c=='\b') b.append("\\b"); else if(c=='\f') b.append("\\f");
            else if(c=='\n') b.append("\\n"); else if(c=='\r') b.append("\\r"); else if(c=='\t') b.append("\\t");
            else if(c<0x20) b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append("\"").toString();
    }
    static String s(Map<String,String> m,String k){ return m.getOrDefault(k,""); }
    static int i(Map<String,String> m,String k){ try{return Integer.parseInt(m.getOrDefault(k,"0").trim());}catch(Exception e){return 0;} }
    static boolean b(Map<String,String> m,String k){ return "true".equalsIgnoreCase(m.getOrDefault(k,"false").trim()); }

    static List<Map<String,String>> parseArray(String json) {
        List<Map<String,String>> out=new ArrayList<>(); if(json==null) return out;
        int i=0,n=json.length();
        while(i<n && json.charAt(i)!='[') i++; if(i>=n) return out; i++;
        while(i<n){
            while(i<n && Character.isWhitespace(json.charAt(i))) i++;
            if(i>=n || json.charAt(i)==']') break;
            if(json.charAt(i)=='{'){ int[] pos={i}; out.add(parseObject(json,pos)); i=pos[0]; }
            else { i++; continue; }
            while(i<n && Character.isWhitespace(json.charAt(i))) i++;
            if(i<n && json.charAt(i)==',') i++;
        }
        return out;
    }
    static Map<String,String> parseObject(String json,int[] pos){
        Map<String,String> m=new LinkedHashMap<>(); int i=pos[0],n=json.length();
        if(i<n && json.charAt(i)=='{') i++;
        while(i<n){
            while(i<n && Character.isWhitespace(json.charAt(i))) i++;
            if(i>=n || json.charAt(i)=='}'){ i++; break; }
            String key = readString(json, i); i = endString(json, i);
            while(i<n && json.charAt(i)!=':') i++; i++;
            while(i<n && Character.isWhitespace(json.charAt(i))) i++;
            String val;
            if(i<n && json.charAt(i)=='"'){ val = readString(json,i); i = endString(json,i); }
            else { int st=i; while(i<n && ",}\n\r".indexOf(json.charAt(i))==-1) i++; val=json.substring(st,i).trim(); }
            m.put(key,val);
            while(i<n && Character.isWhitespace(json.charAt(i))) i++;
            if(i<n && json.charAt(i)==',') i++;
        }
        pos[0]=i; return m;
    }
    static String readString(String json,int i){
        int n=json.length(); while(i<n && json.charAt(i)!='"') i++; i++;
        StringBuilder b=new StringBuilder();
        while(i<n){ char c=json.charAt(i++); if(c=='\\'&&i<n){ char e=json.charAt(i++); if(e=='n')b.append('\n'); else if(e=='r')b.append('\r'); else if(e=='t')b.append('\t'); else b.append(e); } else if(c=='"') break; else b.append(c); }
        return b.toString();
    }
    static int endString(String json,int i){
        int n=json.length(); while(i<n && json.charAt(i)!='"') i++; i++;
        while(i<n){ char c=json.charAt(i++); if(c=='\\'){ if(i<n) i++; } else if(c=='"') break; }
        return i;
    }
}
