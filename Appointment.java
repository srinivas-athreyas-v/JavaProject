package com.hospital.model;

public class Appointment {
    public int id;
    public int doctorId;
    public int patientId;
    public String date; // YYYY-MM-DD
    public String time; // HH:MM
    public String reason;
    public String status; // BOOKED, CANCELLED

    public Appointment() {}
    public Appointment(int id, int doctorId, int patientId, String date, String time, String reason, String status) {
        this.id = id;
        this.doctorId = doctorId;
        this.patientId = patientId;
        this.date = date;
        this.time = time;
        this.reason = reason;
        this.status = status;
    }
}
