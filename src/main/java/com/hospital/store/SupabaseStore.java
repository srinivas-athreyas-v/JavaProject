package com.hospital.store;

import com.hospital.model.*;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class SupabaseStore implements HospitalStore {
    private static final String DOCTOR_COLS = "id,name,specialization,email,phone,availability,available";
    private static final String PATIENT_COLS = "id,name,age,gender,phone,email";
    private static final String APPOINTMENT_COLS = "id,doctorId,patientId,date,time,reason,status";

    private final String base;
    private final String key;
    private final HttpClient client;

    public SupabaseStore(String url, String key) {
        String u = url == null ? "" : url.trim();
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        if (u.isEmpty() || u.contains("YOUR_PROJECT.supabase.co")) {
            throw new IllegalArgumentException("SUPABASE_URL is missing or still uses the example placeholder");
        }
        URI parsed;
        try {
            parsed = URI.create(u);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("SUPABASE_URL is not a valid URI");
        }
        String scheme = parsed.getScheme() == null ? "" : parsed.getScheme().toLowerCase();
        String host = parsed.getHost() == null ? "" : parsed.getHost().toLowerCase();
        boolean isLocal = "localhost".equals(host) || "127.0.0.1".equals(host) || "::1".equals(host);
        if (!"https".equals(scheme) && !("http".equals(scheme) && isLocal)) {
            throw new IllegalArgumentException("SUPABASE_URL must use https:// (http:// is only allowed for localhost)");
        }
        String k = key == null ? "" : key.trim();
        if (k.isEmpty() || "your-supabase-service-role-key".equals(k)) {
            throw new IllegalArgumentException("SUPABASE_SERVICE_KEY is missing or still uses the example placeholder");
        }
        this.base = u + "/rest/v1/";
        this.key = k;
        this.client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    @Override
    public List<Doctor> getDoctors() throws IOException {
        List<Doctor> out = new ArrayList<>();
        for (Map<String, String> m : rows(get("doctors", DOCTOR_COLS + "&order=id.asc", null))) out.add(doctor(m));
        return out;
    }

    @Override
    public List<Patient> getPatients() throws IOException {
        List<Patient> out = new ArrayList<>();
        for (Map<String, String> m : rows(get("patients", PATIENT_COLS + "&order=id.asc", null))) out.add(patient(m));
        return out;
    }

    @Override
    public List<Appointment> getAppointments() throws IOException {
        List<Appointment> out = new ArrayList<>();
        for (Map<String, String> m : rows(get("appointments", APPOINTMENT_COLS + "&order=id.asc", null))) out.add(appointment(m));
        return out;
    }

    @Override
    public Doctor addDoctor(String name, String spec, String email, String phone, String availability, boolean available) throws IOException {
        String body = "{\"name\":" + DataStore.js(nz(name))
                + ",\"specialization\":" + DataStore.js(nz(spec))
                + ",\"email\":" + DataStore.js(nz(email))
                + ",\"phone\":" + DataStore.js(nz(phone))
                + ",\"availability\":" + DataStore.js(nz(availability))
                + ",\"available\":" + available + "}";
        return doctor(first(post("doctors", body, null)));
    }

    @Override
    public Doctor updateDoctor(int id, String name, String spec, String email, String phone, String availability, Boolean available) throws IOException {
        List<String> fields = new ArrayList<>();
        if (name != null) fields.add("\"name\":" + DataStore.js(nz(name)));
        if (spec != null) fields.add("\"specialization\":" + DataStore.js(nz(spec)));
        if (email != null) fields.add("\"email\":" + DataStore.js(nz(email)));
        if (phone != null) fields.add("\"phone\":" + DataStore.js(nz(phone)));
        if (availability != null) fields.add("\"availability\":" + DataStore.js(nz(availability)));
        if (available != null) fields.add("\"available\":" + available);
        if (fields.isEmpty()) return findDoctor(id);
        return doctorOrNull(patch("doctors", eq("id", id), "{" + String.join(",", fields) + "}", null));
    }

    @Override
    public boolean deleteDoctor(int id) throws IOException {
        return !rows(delete("doctors", eq("id", id), null)).isEmpty();
    }

    @Override
    public Patient addPatient(String name, int age, String gender, String phone, String email) throws IOException {
        String body = "{\"name\":" + DataStore.js(nz(name))
                + ",\"age\":" + age
                + ",\"gender\":" + DataStore.js(nz(gender))
                + ",\"phone\":" + DataStore.js(nz(phone))
                + ",\"email\":" + DataStore.js(nz(email)) + "}";
        return patient(first(post("patients", body, null)));
    }

    @Override
    public Patient updatePatient(int id, String name, Integer age, String gender, String phone, String email) throws IOException {
        List<String> fields = new ArrayList<>();
        if (name != null) fields.add("\"name\":" + DataStore.js(nz(name)));
        if (age != null) fields.add("\"age\":" + age);
        if (gender != null) fields.add("\"gender\":" + DataStore.js(nz(gender)));
        if (phone != null) fields.add("\"phone\":" + DataStore.js(nz(phone)));
        if (email != null) fields.add("\"email\":" + DataStore.js(nz(email)));
        if (fields.isEmpty()) return findPatient(id);
        return patientOrNull(patch("patients", eq("id", id), "{" + String.join(",", fields) + "}", null));
    }

    @Override
    public boolean deletePatient(int id) throws IOException {
        return !rows(delete("patients", eq("id", id), null)).isEmpty();
    }

    @Override
    public Appointment addAppointment(int doctorId, int patientId, String date, String time, String reason) throws IOException {
        Doctor doc = findDoctor(doctorId);
        if (doc == null) throw new IllegalArgumentException("Doctor not found");
        if (findPatient(patientId) == null) throw new IllegalArgumentException("Patient not found");
        if (!doc.available) throw new IllegalArgumentException("Doctor is not available");

        String conflictQuery = eq("doctorId", doctorId)
                + "&" + eq("status", "BOOKED")
                + "&" + eq("date", nz(date))
                + "&" + eq("time", nz(time))
                + "&select=id&limit=1";
        if (!rows(get("appointments", conflictQuery, null)).isEmpty()) {
            throw new IllegalArgumentException("Doctor already has an appointment at this time");
        }

        String body = "{\"doctorId\":" + doctorId
                + ",\"patientId\":" + patientId
                + ",\"date\":" + DataStore.js(nz(date))
                + ",\"time\":" + DataStore.js(nz(time))
                + ",\"reason\":" + DataStore.js(nz(reason))
                + ",\"status\":\"BOOKED\"}";
        return appointment(first(post("appointments", body, "Doctor already has an appointment at this time")));
    }

    @Override
    public Appointment updateAppointmentStatus(int id, String status) throws IOException {
        String body = "{\"status\":" + DataStore.js(nz(status)) + "}";
        return appointmentOrNull(patch("appointments", eq("id", id), body, null));
    }

    @Override
    public boolean deleteAppointment(int id) throws IOException {
        return !rows(delete("appointments", eq("id", id), null)).isEmpty();
    }

    private Doctor findDoctor(int id) throws IOException {
        List<Map<String, String>> r = rows(get("doctors", eq("id", id) + "&select=" + DOCTOR_COLS + "&limit=1", null));
        return r.isEmpty() ? null : doctor(r.get(0));
    }

    private Patient findPatient(int id) throws IOException {
        List<Map<String, String>> r = rows(get("patients", eq("id", id) + "&select=" + PATIENT_COLS + "&limit=1", null));
        return r.isEmpty() ? null : patient(r.get(0));
    }

    private String get(String table, String query, String conflictMessage) throws IOException {
        return checked(send("GET", table, query, null), conflictMessage);
    }

    private String post(String table, String body, String conflictMessage) throws IOException {
        return checked(send("POST", table, null, body), conflictMessage);
    }

    private String patch(String table, String query, String body, String conflictMessage) throws IOException {
        return checked(send("PATCH", table, query, body), conflictMessage);
    }

    private String delete(String table, String query, String conflictMessage) throws IOException {
        return checked(send("DELETE", table, query, null), conflictMessage);
    }

    private HttpResponse<String> send(String method, String table, String query, String body) throws IOException {
        String uri = base + table + (query == null || query.isEmpty() ? "" : "?" + query);
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(uri))
                .timeout(Duration.ofSeconds(20))
                .header("apikey", key)
                .header("Authorization", "Bearer " + key)
                .header("Accept", "application/json");
        if ("POST".equals(method) || "PATCH".equals(method) || "DELETE".equals(method)) {
            b.header("Prefer", "return=representation");
        }
        if (body == null) {
            b.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            b.header("Content-Type", "application/json");
            b.method(method, HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        }
        try {
            return client.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Supabase request interrupted", e);
        }
    }

    private static String checked(HttpResponse<String> response, String conflictMessage) throws IOException {
        int status = response.statusCode();
        if (status >= 200 && status < 300) return response.body();
        String msg = errorMessage(response.body());
        if (isConflict(status, response.body(), msg)) {
            throw new IllegalArgumentException(conflictMessage != null ? conflictMessage : (msg.isEmpty() ? "Supabase conflict" : msg));
        }
        if (status == 400 || status == 422) throw new IllegalArgumentException(msg.isEmpty() ? "Invalid request" : msg);
        throw new IOException("Supabase error " + status + (msg.isEmpty() ? "" : ": " + msg));
    }

    private static boolean isConflict(int status, String body, String msg) {
        if (status == 409) return true;
        if ("23505".equals(str(DataStore.parseObject(body, new int[1]), "code"))) return true;
        String lower = msg == null ? "" : msg.toLowerCase();
        return lower.contains("duplicate") || lower.contains("unique constraint");
    }

    private static String errorMessage(String body) {
        Map<String, String> m = DataStore.parseObject(body, new int[1]);
        String msg = str(m, "message");
        String details = str(m, "details");
        String hint = str(m, "hint");
        if (!msg.isEmpty() && !details.isEmpty() && !msg.equals(details)) return msg + ": " + details;
        if (!msg.isEmpty()) return msg;
        if (!details.isEmpty()) return details;
        return hint;
    }

    private static List<Map<String, String>> rows(String json) {
        List<Map<String, String>> out = new ArrayList<>();
        for (Map<String, String> raw : DataStore.parseArray(json)) {
            Map<String, String> m = new LinkedHashMap<>();
            for (Map.Entry<String, String> e : raw.entrySet()) {
                String v = e.getValue();
                m.put(e.getKey(), v == null || "null".equalsIgnoreCase(v.trim()) ? "" : v);
            }
            out.add(m);
        }
        return out;
    }

    private static Map<String, String> first(String json) throws IOException {
        List<Map<String, String>> r = rows(json);
        if (r.isEmpty()) throw new IOException("Supabase returned no rows for a write");
        return r.get(0);
    }

    private static Doctor doctorOrNull(String json) {
        List<Map<String, String>> r = rows(json);
        return r.isEmpty() ? null : doctor(r.get(0));
    }

    private static Patient patientOrNull(String json) {
        List<Map<String, String>> r = rows(json);
        return r.isEmpty() ? null : patient(r.get(0));
    }

    private static Appointment appointmentOrNull(String json) {
        List<Map<String, String>> r = rows(json);
        return r.isEmpty() ? null : appointment(r.get(0));
    }

    private static Doctor doctor(Map<String, String> m) {
        return new Doctor(num(m, "id"), str(m, "name"), str(m, "specialization"), str(m, "email"),
                str(m, "phone"), str(m, "availability"), bool(m, "available"));
    }

    private static Patient patient(Map<String, String> m) {
        return new Patient(num(m, "id"), str(m, "name"), num(m, "age"), str(m, "gender"),
                str(m, "phone"), str(m, "email"));
    }

    private static Appointment appointment(Map<String, String> m) {
        return new Appointment(num(m, "id"), num(m, "doctorId"), num(m, "patientId"), str(m, "date"),
                str(m, "time"), str(m, "reason"), str(m, "status"));
    }

    private static String eq(String column, Object value) {
        return enc(column) + "=eq." + enc(String.valueOf(value));
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String nz(String s) {
        return s == null ? "" : s.trim();
    }

    private static String str(Map<String, String> m, String k) {
        return m.getOrDefault(k, "");
    }

    private static int num(Map<String, String> m, String k) {
        try {
            return Integer.parseInt(str(m, k).trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private static boolean bool(Map<String, String> m, String k) {
        return Boolean.parseBoolean(str(m, k).trim());
    }
}
