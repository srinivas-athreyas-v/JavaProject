package com.hospital.web;

import com.hospital.model.*;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class JsonUtil {
    static String esc(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' || c == '"') b.append('\\').append(c);
            else if (c == '\b') b.append("\\b");
            else if (c == '\f') b.append("\\f");
            else if (c == '\n') b.append("\\n");
            else if (c == '\r') b.append("\\r");
            else if (c == '\t') b.append("\\t");
            else if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.toString();
    }
    static String q(String s) { return "\"" + esc(s) + "\""; }

    public static String doctor(Doctor d) {
        return "{\"id\":" + d.id + ",\"name\":" + q(d.name) + ",\"specialization\":" + q(d.specialization)
                + ",\"email\":" + q(d.email) + ",\"phone\":" + q(d.phone) + ",\"availability\":" + q(d.availability)
                + ",\"available\":" + d.available + "}";
    }
    public static String patient(Patient p) {
        return "{\"id\":" + p.id + ",\"name\":" + q(p.name) + ",\"age\":" + p.age + ",\"gender\":" + q(p.gender)
                + ",\"phone\":" + q(p.phone) + ",\"email\":" + q(p.email) + "}";
    }
    public static String appointment(Appointment a) {
        return "{\"id\":" + a.id + ",\"doctorId\":" + a.doctorId + ",\"patientId\":" + a.patientId
                + ",\"date\":" + q(a.date) + ",\"time\":" + q(a.time) + ",\"reason\":" + q(a.reason)
                + ",\"status\":" + q(a.status) + "}";
    }
    public static String doctors(List<Doctor> list) {
        StringBuilder sb = new StringBuilder("[");
        for (int i=0;i<list.size();i++){ sb.append(doctor(list.get(i))); if(i<list.size()-1) sb.append(","); }
        return sb.append("]").toString();
    }
    public static String patients(List<Patient> list) {
        StringBuilder sb = new StringBuilder("[");
        for (int i=0;i<list.size();i++){ sb.append(patient(list.get(i))); if(i<list.size()-1) sb.append(","); }
        return sb.append("]").toString();
    }
    public static String appointments(List<Appointment> list) {
        StringBuilder sb = new StringBuilder("[");
        for (int i=0;i<list.size();i++){ sb.append(appointment(list.get(i))); if(i<list.size()-1) sb.append(","); }
        return sb.append("]").toString();
    }
    public static String error(String msg) { return "{\"error\":" + q(msg) + "}"; }
    public static String ok(String msg) { return "{\"ok\":true,\"message\":" + q(msg) + "}"; }

    public static Map<String,String> parseBody(String body) {
        Map<String,String> map = new HashMap<>();
        if (body == null || body.isEmpty()) return map;
        body = body.trim();
        if (body.startsWith("{")) return parseJsonObject(body);
        for (String pair : body.split("&")) {
            int idx = pair.indexOf('=');
            if (idx < 0) continue;
            String k = dec(pair.substring(0, idx));
            String v = dec(pair.substring(idx+1));
            map.put(k,v);
        }
        return map;
    }
    static String dec(String s){ try { return URLDecoder.decode(s, StandardCharsets.UTF_8); } catch(Exception e){ return s; } }

    // minimal flat JSON object parser
    static Map<String,String> parseJsonObject(String json) {
        Map<String,String> m = new HashMap<>();
        int i=0,n=json.length();
        while(i<n && json.charAt(i)!='{') i++; if(i<n) i++;
        while(i<n){
            while(i<n && Character.isWhitespace(json.charAt(i))) i++;
            if(i>=n || json.charAt(i)=='}') break;
            String key = readString(json,i); i = endString(json,i);
            while(i<n && json.charAt(i)!=':') i++; i++;
            while(i<n && Character.isWhitespace(json.charAt(i))) i++;
            String val;
            if(i<n && json.charAt(i)=='"'){ val = readString(json,i); i=endString(json,i); }
            else { int st=i; while(i<n && ",}\n\r".indexOf(json.charAt(i))==-1) i++; val=json.substring(st,i).trim(); }
            m.put(key,val);
            while(i<n && Character.isWhitespace(json.charAt(i))) i++;
            if(i<n && json.charAt(i)==',') i++;
        }
        return m;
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
