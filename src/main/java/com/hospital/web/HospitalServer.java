package com.hospital.web;

import com.hospital.model.*;
import com.hospital.store.HospitalStore;
import com.hospital.store.SupabaseStore;
import com.sun.net.httpserver.*;
import java.io.*;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class HospitalServer {
    private final HospitalStore store;
    private final HttpServer server;
    private final Path staticDir;

    public HospitalServer(int port, Path staticDir) throws IOException {
        Map<String, String> dotEnv = loadDotEnv(Paths.get(".env"));
        String url = env(dotEnv, "SUPABASE_URL");
        String key = env(dotEnv, "SUPABASE_SERVICE_KEY");
        if (url.isBlank() || key.isBlank()) {
            throw new IllegalStateException("Set SUPABASE_URL and SUPABASE_SERVICE_KEY (via environment or .env) before starting the server");
        }
        this.store = new SupabaseStore(url, key);
        this.staticDir = staticDir;
        server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/api/doctors", this::handleDoctors);
        server.createContext("/api/patients", this::handlePatients);
        server.createContext("/api/appointments", this::handleAppointments);
        server.createContext("/", this::handleStatic);
        server.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(8));
    }

    public void start() { server.start(); System.out.println("Hospital Appointment System running at http://localhost:" + server.getAddress().getPort()); }

    private void handleDoctors(HttpExchange ex) throws IOException {
        try {
            String method = ex.getRequestMethod();
            String path = ex.getRequestURI().getPath();
            if ("GET".equals(method) && "/api/doctors".equals(path)) { sendJson(ex,200,JsonUtil.doctors(store.getDoctors())); return; }
            if ("POST".equals(method) && "/api/doctors".equals(path)) {
                Map<String,String> b = body(ex);
                Doctor d = store.addDoctor(b.get("name"),b.get("specialization"),b.get("email"),b.get("phone"),b.get("availability"), !"false".equalsIgnoreCase(b.getOrDefault("available","true")));
                sendJson(ex,201,JsonUtil.doctor(d)); return;
            }
            Integer id = pathId(path, "/api/doctors/");
            if (id != null && "PUT".equals(method)) {
                Map<String,String> b = body(ex);
                Boolean avail = b.containsKey("available") ? !"false".equalsIgnoreCase(b.get("available")) : null;
                Doctor d = store.updateDoctor(id, b.get("name"), b.get("specialization"), b.get("email"), b.get("phone"), b.get("availability"), avail);
                if (d==null) { sendJson(ex,404,JsonUtil.error("Doctor not found")); return; }
                sendJson(ex,200,JsonUtil.doctor(d)); return;
            }
            if (id != null && "DELETE".equals(method)) {
                if (!store.deleteDoctor(id)) { sendJson(ex,404,JsonUtil.error("Doctor not found")); return; }
                sendJson(ex,200,JsonUtil.ok("Doctor deleted")); return;
            }
            sendJson(ex,405,JsonUtil.error("Method not allowed"));
        } catch (IllegalArgumentException iae) { sendJson(ex,400,JsonUtil.error(iae.getMessage())); }
        catch (Exception e) { err(ex,e); }
    }

    private void handlePatients(HttpExchange ex) throws IOException {
        try {
            String method = ex.getRequestMethod();
            String path = ex.getRequestURI().getPath();
            if ("GET".equals(method) && "/api/patients".equals(path)) { sendJson(ex,200,JsonUtil.patients(store.getPatients())); return; }
            if ("POST".equals(method) && "/api/patients".equals(path)) {
                Map<String,String> b = body(ex);
                int age = parseInt(b.get("age"), 0);
                Patient p = store.addPatient(b.get("name"), age, b.get("gender"), b.get("phone"), b.get("email"));
                sendJson(ex,201,JsonUtil.patient(p)); return;
            }
            Integer id = pathId(path, "/api/patients/");
            if (id != null && "PUT".equals(method)) {
                Map<String,String> b = body(ex);
                Integer age = b.containsKey("age") ? parseInt(b.get("age"),0) : null;
                Patient p = store.updatePatient(id, b.get("name"), age, b.get("gender"), b.get("phone"), b.get("email"));
                if (p==null) { sendJson(ex,404,JsonUtil.error("Patient not found")); return; }
                sendJson(ex,200,JsonUtil.patient(p)); return;
            }
            if (id != null && "DELETE".equals(method)) {
                if (!store.deletePatient(id)) { sendJson(ex,404,JsonUtil.error("Patient not found")); return; }
                sendJson(ex,200,JsonUtil.ok("Patient deleted")); return;
            }
            sendJson(ex,405,JsonUtil.error("Method not allowed"));
        } catch (IllegalArgumentException iae) { sendJson(ex,400,JsonUtil.error(iae.getMessage())); }
        catch (Exception e) { err(ex,e); }
    }

    private void handleAppointments(HttpExchange ex) throws IOException {
        try {
            String method = ex.getRequestMethod();
            String path = ex.getRequestURI().getPath();
            if ("GET".equals(method) && "/api/appointments".equals(path)) { sendJson(ex,200,JsonUtil.appointments(store.getAppointments())); return; }
            if ("POST".equals(method) && "/api/appointments".equals(path)) {
                Map<String,String> b = body(ex);
                int doctorId = parseInt(b.get("doctorId"), -1);
                int patientId = parseInt(b.get("patientId"), -1);
                Appointment a = store.addAppointment(doctorId, patientId, b.get("date"), b.get("time"), b.get("reason"));
                sendJson(ex,201,JsonUtil.appointment(a)); return;
            }
            Integer id = pathId(path, "/api/appointments/");
            if (id != null && "PUT".equals(method)) {
                Map<String,String> b = body(ex);
                String status = b.getOrDefault("status","BOOKED");
                Appointment a = store.updateAppointmentStatus(id, status);
                if (a==null) { sendJson(ex,404,JsonUtil.error("Appointment not found")); return; }
                sendJson(ex,200,JsonUtil.appointment(a)); return;
            }
            if (id != null && "DELETE".equals(method)) {
                if (!store.deleteAppointment(id)) { sendJson(ex,404,JsonUtil.error("Appointment not found")); return; }
                sendJson(ex,200,JsonUtil.ok("Appointment deleted")); return;
            }
            sendJson(ex,405,JsonUtil.error("Method not allowed"));
        } catch (IllegalArgumentException iae) { sendJson(ex,400,JsonUtil.error(iae.getMessage())); }
        catch (Exception e) { err(ex,e); }
    }

    private void handleStatic(HttpExchange ex) throws IOException {
        String p = ex.getRequestURI().getPath();
        if (p == null || "/".equals(p)) p = "/index.html";
        if (p.contains("..")) { sendJson(ex,400,JsonUtil.error("Bad path")); return; }
        Path file = staticDir.resolve(p.substring(1)).normalize();
        if (!file.startsWith(staticDir.normalize()) || !Files.exists(file) || Files.isDirectory(file)) {
            sendJson(ex,404,JsonUtil.error("Not found")); return;
        }
        byte[] bytes = Files.readAllBytes(file);
        ex.getResponseHeaders().set("Content-Type", contentType(file.toString()));
        ex.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }

    private static Integer pathId(String path, String prefix) {
        if (!path.startsWith(prefix)) return null;
        String rest = path.substring(prefix.length());
        if (rest.isEmpty() || rest.contains("/")) return null;
        try { return Integer.parseInt(rest); } catch (Exception e) { return null; }
    }
    private static Map<String,String> body(HttpExchange ex) throws IOException {
        try (InputStream is = ex.getRequestBody()) {
            String s = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            return JsonUtil.parseBody(s);
        }
    }
    private static int parseInt(String s, int def){ try { return Integer.parseInt(s.trim()); } catch(Exception e){ return def; } }
    private static void sendJson(HttpExchange ex, int code, String json) throws IOException {
        byte[] b = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type","application/json; charset=utf-8");
        ex.getResponseHeaders().set("Access-Control-Allow-Origin","*");
        ex.sendResponseHeaders(code, b.length);
        try(OutputStream os=ex.getResponseBody()){ os.write(b); }
    }
    private static void err(HttpExchange ex, Exception e) throws IOException {
        e.printStackTrace();
        if (ex.getResponseCode() == -1) sendJson(ex,500,JsonUtil.error("Internal server error"));
    }
    private static String contentType(String name) {
        String n = name.toLowerCase();
        if (n.endsWith(".html")) return "text/html; charset=utf-8";
        if (n.endsWith(".css")) return "text/css; charset=utf-8";
        if (n.endsWith(".js")) return "application/javascript; charset=utf-8";
        if (n.endsWith(".json")) return "application/json; charset=utf-8";
        return "application/octet-stream";
    }

    private static String env(Map<String, String> dotEnv, String name) {
        String val = System.getenv(name);
        if (val != null && !val.isBlank()) return val.trim();
        return dotEnv.getOrDefault(name, "").trim();
    }

    private static Map<String, String> loadDotEnv(Path path) {
        Map<String, String> map = new HashMap<>();
        if (!Files.isRegularFile(path)) return map;
        try {
            for (String rawLine : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                String line = rawLine.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                if (line.startsWith("export ")) line = line.substring(7).trim();
                int eq = line.indexOf('=');
                if (eq <= 0) continue;
                String k = line.substring(0, eq).trim();
                String v = line.substring(eq + 1).trim();
                if (v.length() >= 2 && ((v.startsWith("\"") && v.endsWith("\"")) || (v.startsWith("'") && v.endsWith("'")))) {
                    v = v.substring(1, v.length() - 1);
                }
                map.put(k, v);
            }
        } catch (IOException ignored) {
        }
        return map;
    }

    public static void main(String[] args) throws Exception {
        int port = 8080;
        for (int i=0;i<args.length-1;i++) if ("--port".equals(args[i])) port = Integer.parseInt(args[i+1]);
        Path base = Paths.get("").toAbsolutePath();
        Path staticDir = base.resolve("src/main/resources/static");
        if (!Files.exists(staticDir)) staticDir = base.resolve("static");
        new HospitalServer(port, staticDir).start();
    }
}
