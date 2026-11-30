package com.hospital.web;

import com.hospital.model.*;
import com.hospital.store.HospitalStore;
import com.hospital.store.SupabaseStore;
import com.sun.net.httpserver.*;
import java.io.*;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class HospitalServer {
    private static final int MAX_BODY_BYTES = 64 * 1024;
    private static final int MAX_TEXT_LEN = 200;
    private static final Set<String> VALID_APPT_STATUSES = Set.of("BOOKED", "CANCELLED", "COMPLETED");

    private final HospitalStore store;
    private final HttpServer server;
    private final Path staticDir;

    public HospitalServer(int port, Path staticDir) throws IOException {
        this(InetAddress.getLoopbackAddress(), port, staticDir);
    }

    public HospitalServer(InetAddress bindAddress, int port, Path staticDir) throws IOException {
        Map<String, String> dotEnv = loadDotEnv(Paths.get(".env"));
        String url = env(dotEnv, "SUPABASE_URL");
        String key = env(dotEnv, "SUPABASE_SERVICE_KEY");
        if (url.isBlank() || key.isBlank()) {
            throw new IllegalStateException("Set SUPABASE_URL and SUPABASE_SERVICE_KEY (via environment or .env) before starting the server");
        }
        this.store = new SupabaseStore(url, key);
        this.staticDir = staticDir.toAbsolutePath().normalize();
        server = HttpServer.create(new InetSocketAddress(bindAddress, port), 0);
        server.createContext("/api/doctors", this::handleDoctors);
        server.createContext("/api/patients", this::handlePatients);
        server.createContext("/api/appointments", this::handleAppointments);
        server.createContext("/", this::handleStatic);
        server.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(8));
    }

    public void start() {
        server.start();
        System.out.println("Hospital Appointment System running at http://"
                + server.getAddress().getHostString() + ":" + server.getAddress().getPort());
    }

    private void handleDoctors(HttpExchange ex) throws IOException {
        try {
            String method = ex.getRequestMethod();
            String path = ex.getRequestURI().getPath();
            if ("GET".equals(method) && "/api/doctors".equals(path)) { sendJson(ex,200,JsonUtil.doctors(store.getDoctors())); return; }
            if ("POST".equals(method) && "/api/doctors".equals(path)) {
                Map<String,String> b = body(ex);
                String name = requireText(b.get("name"), "name", MAX_TEXT_LEN);
                String spec = requireText(b.get("specialization"), "specialization", MAX_TEXT_LEN);
                String email = optionalText(b.get("email"), "email", MAX_TEXT_LEN);
                String phone = optionalText(b.get("phone"), "phone", 50);
                String avail = optionalText(b.get("availability"), "availability", MAX_TEXT_LEN);
                Doctor d = store.addDoctor(name, spec, email, phone, avail, !"false".equalsIgnoreCase(b.getOrDefault("available","true")));
                sendJson(ex,201,JsonUtil.doctor(d)); return;
            }
            Integer id = pathId(path, "/api/doctors/");
            if (id != null && "PUT".equals(method)) {
                Map<String,String> b = body(ex);
                String name = b.containsKey("name") ? requireText(b.get("name"), "name", MAX_TEXT_LEN) : null;
                String spec = b.containsKey("specialization") ? requireText(b.get("specialization"), "specialization", MAX_TEXT_LEN) : null;
                String email = b.containsKey("email") ? optionalText(b.get("email"), "email", MAX_TEXT_LEN) : null;
                String phone = b.containsKey("phone") ? optionalText(b.get("phone"), "phone", 50) : null;
                String availability = b.containsKey("availability") ? optionalText(b.get("availability"), "availability", MAX_TEXT_LEN) : null;
                Boolean avail = b.containsKey("available") ? !"false".equalsIgnoreCase(b.get("available")) : null;
                Doctor d = store.updateDoctor(id, name, spec, email, phone, availability, avail);
                if (d==null) { sendJson(ex,404,JsonUtil.error("Doctor not found")); return; }
                sendJson(ex,200,JsonUtil.doctor(d)); return;
            }
            if (id != null && "DELETE".equals(method)) {
                if (!store.deleteDoctor(id)) { sendJson(ex,404,JsonUtil.error("Doctor not found")); return; }
                sendJson(ex,200,JsonUtil.ok("Doctor deleted")); return;
            }
            sendJson(ex,405,JsonUtil.error("Method not allowed"));
        } catch (PayloadTooLargeException ptle) { sendJson(ex,413,JsonUtil.error(ptle.getMessage())); }
        catch (IllegalArgumentException iae) { sendJson(ex,400,JsonUtil.error(iae.getMessage())); }
        catch (Exception e) { err(ex,e); }
    }

    private void handlePatients(HttpExchange ex) throws IOException {
        try {
            String method = ex.getRequestMethod();
            String path = ex.getRequestURI().getPath();
            if ("GET".equals(method) && "/api/patients".equals(path)) { sendJson(ex,200,JsonUtil.patients(store.getPatients())); return; }
            if ("POST".equals(method) && "/api/patients".equals(path)) {
                Map<String,String> b = body(ex);
                String name = requireText(b.get("name"), "name", MAX_TEXT_LEN);
                int age = requireIntRange(b.get("age"), "age", 0, 150);
                String gender = optionalText(b.get("gender"), "gender", 30);
                String phone = optionalText(b.get("phone"), "phone", 50);
                String email = optionalText(b.get("email"), "email", MAX_TEXT_LEN);
                Patient p = store.addPatient(name, age, gender, phone, email);
                sendJson(ex,201,JsonUtil.patient(p)); return;
            }
            Integer id = pathId(path, "/api/patients/");
            if (id != null && "PUT".equals(method)) {
                Map<String,String> b = body(ex);
                String name = b.containsKey("name") ? requireText(b.get("name"), "name", MAX_TEXT_LEN) : null;
                Integer age = b.containsKey("age") ? requireIntRange(b.get("age"), "age", 0, 150) : null;
                String gender = b.containsKey("gender") ? optionalText(b.get("gender"), "gender", 30) : null;
                String phone = b.containsKey("phone") ? optionalText(b.get("phone"), "phone", 50) : null;
                String email = b.containsKey("email") ? optionalText(b.get("email"), "email", MAX_TEXT_LEN) : null;
                Patient p = store.updatePatient(id, name, age, gender, phone, email);
                if (p==null) { sendJson(ex,404,JsonUtil.error("Patient not found")); return; }
                sendJson(ex,200,JsonUtil.patient(p)); return;
            }
            if (id != null && "DELETE".equals(method)) {
                if (!store.deletePatient(id)) { sendJson(ex,404,JsonUtil.error("Patient not found")); return; }
                sendJson(ex,200,JsonUtil.ok("Patient deleted")); return;
            }
            sendJson(ex,405,JsonUtil.error("Method not allowed"));
        } catch (PayloadTooLargeException ptle) { sendJson(ex,413,JsonUtil.error(ptle.getMessage())); }
        catch (IllegalArgumentException iae) { sendJson(ex,400,JsonUtil.error(iae.getMessage())); }
        catch (Exception e) { err(ex,e); }
    }

    private void handleAppointments(HttpExchange ex) throws IOException {
        try {
            String method = ex.getRequestMethod();
            String path = ex.getRequestURI().getPath();
            if ("GET".equals(method) && "/api/appointments".equals(path)) { sendJson(ex,200,JsonUtil.appointments(store.getAppointments())); return; }
            if ("POST".equals(method) && "/api/appointments".equals(path)) {
                Map<String,String> b = body(ex);
                int doctorId = requireIntRange(b.get("doctorId"), "doctorId", 1, Integer.MAX_VALUE);
                int patientId = requireIntRange(b.get("patientId"), "patientId", 1, Integer.MAX_VALUE);
                String date = requirePattern(b.get("date"), "date", "\\d{4}-\\d{2}-\\d{2}");
                String time = requirePattern(b.get("time"), "time", "\\d{2}:\\d{2}");
                String reason = optionalText(b.get("reason"), "reason", 500);
                Appointment a = store.addAppointment(doctorId, patientId, date, time, reason);
                sendJson(ex,201,JsonUtil.appointment(a)); return;
            }
            Integer id = pathId(path, "/api/appointments/");
            if (id != null && "PUT".equals(method)) {
                Map<String,String> b = body(ex);
                String status = b.getOrDefault("status","BOOKED").trim().toUpperCase(Locale.ROOT);
                if (!VALID_APPT_STATUSES.contains(status)) {
                    throw new IllegalArgumentException("Invalid appointment status");
                }
                Appointment a = store.updateAppointmentStatus(id, status);
                if (a==null) { sendJson(ex,404,JsonUtil.error("Appointment not found")); return; }
                sendJson(ex,200,JsonUtil.appointment(a)); return;
            }
            if (id != null && "DELETE".equals(method)) {
                if (!store.deleteAppointment(id)) { sendJson(ex,404,JsonUtil.error("Appointment not found")); return; }
                sendJson(ex,200,JsonUtil.ok("Appointment deleted")); return;
            }
            sendJson(ex,405,JsonUtil.error("Method not allowed"));
        } catch (PayloadTooLargeException ptle) { sendJson(ex,413,JsonUtil.error(ptle.getMessage())); }
        catch (IllegalArgumentException iae) { sendJson(ex,400,JsonUtil.error(iae.getMessage())); }
        catch (Exception e) { err(ex,e); }
    }

    private void handleStatic(HttpExchange ex) throws IOException {
        String method = ex.getRequestMethod();
        if (!"GET".equals(method) && !"HEAD".equals(method)) {
            sendJson(ex,405,JsonUtil.error("Method not allowed")); return;
        }
        String p = ex.getRequestURI().getPath();
        if (p == null || "/".equals(p)) p = "/index.html";
        if (p.contains("..") || p.indexOf('\0') >= 0) { sendJson(ex,400,JsonUtil.error("Bad path")); return; }
        Path rootReal = staticDir.toRealPath();
        Path candidate = rootReal.resolve(p.substring(1)).normalize();
        if (!candidate.startsWith(rootReal) || !Files.exists(candidate) || Files.isDirectory(candidate)) {
            sendJson(ex,404,JsonUtil.error("Not found")); return;
        }
        Path fileReal = candidate.toRealPath();
        if (!fileReal.startsWith(rootReal)) {
            sendJson(ex,403,JsonUtil.error("Forbidden")); return;
        }
        byte[] bytes = Files.readAllBytes(fileReal);
        setSecurityHeaders(ex);
        ex.getResponseHeaders().set("Content-Type", contentType(fileReal.toString()));
        if ("HEAD".equals(method)) {
            ex.sendResponseHeaders(200, -1);
            return;
        }
        ex.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }

    private static Integer pathId(String path, String prefix) {
        if (!path.startsWith(prefix)) return null;
        String rest = path.substring(prefix.length());
        if (rest.isEmpty() || rest.contains("/")) return null;
        try {
            int id = Integer.parseInt(rest);
            return id > 0 ? id : null;
        } catch (Exception e) { return null; }
    }
    private static Map<String,String> body(HttpExchange ex) throws IOException {
        try (InputStream is = ex.getRequestBody()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int total = 0;
            int n;
            while ((n = is.read(buf)) != -1) {
                total += n;
                if (total > MAX_BODY_BYTES) {
                    throw new PayloadTooLargeException("Request body exceeds " + MAX_BODY_BYTES + " bytes");
                }
                out.write(buf, 0, n);
            }
            return JsonUtil.parseBody(out.toString(StandardCharsets.UTF_8));
        }
    }
    private static String requireText(String val, String field, int maxLen) {
        String trimmed = optionalText(val, field, maxLen);
        if (trimmed.isEmpty()) throw new IllegalArgumentException(field + " is required");
        return trimmed;
    }
    private static String optionalText(String val, String field, int maxLen) {
        String trimmed = val == null ? "" : val.trim();
        if (trimmed.length() > maxLen) {
            throw new IllegalArgumentException(field + " exceeds maximum length of " + maxLen);
        }
        return trimmed;
    }
    private static int requireIntRange(String val, String field, int min, int max) {
        if (val == null || val.trim().isEmpty()) throw new IllegalArgumentException(field + " is required");
        try {
            int n = Integer.parseInt(val.trim());
            if (n < min || n > max) throw new IllegalArgumentException(field + " out of range");
            return n;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(field + " must be an integer");
        }
    }
    private static String requirePattern(String val, String field, String regex) {
        String trimmed = requireText(val, field, 50);
        if (!trimmed.matches(regex)) throw new IllegalArgumentException("Invalid " + field + " format");
        return trimmed;
    }
    private static void setSecurityHeaders(HttpExchange ex) {
        Headers h = ex.getResponseHeaders();
        h.set("X-Content-Type-Options", "nosniff");
        h.set("X-Frame-Options", "DENY");
        h.set("Referrer-Policy", "no-referrer");
        h.set("Content-Security-Policy", "default-src 'self'; script-src 'self'; style-src 'self'; object-src 'none'; frame-ancestors 'none'; base-uri 'self'");
    }
    private static void sendJson(HttpExchange ex, int code, String json) throws IOException {
        byte[] b = json.getBytes(StandardCharsets.UTF_8);
        setSecurityHeaders(ex);
        ex.getResponseHeaders().set("Content-Type","application/json; charset=utf-8");
        ex.getResponseHeaders().set("Cache-Control","no-store");
        ex.sendResponseHeaders(code, b.length);
        try(OutputStream os=ex.getResponseBody()){ os.write(b); }
    }
    private static void err(HttpExchange ex, Exception e) throws IOException {
        e.printStackTrace();
        if (ex.getResponseCode() == -1) sendJson(ex,500,JsonUtil.error("Internal server error"));
    }
    private static final class PayloadTooLargeException extends RuntimeException {
        PayloadTooLargeException(String msg) { super(msg); }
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
        InetAddress host = InetAddress.getLoopbackAddress();
        for (int i=0;i<args.length-1;i++) {
            if ("--port".equals(args[i])) port = Integer.parseInt(args[i+1]);
            else if ("--host".equals(args[i])) host = InetAddress.getByName(args[i+1]);
        }
        Path base = Paths.get("").toAbsolutePath();
        Path staticDir = base.resolve("src/main/resources/static");
        if (!Files.exists(staticDir)) staticDir = base.resolve("static");
        new HospitalServer(host, port, staticDir).start();
    }
}
