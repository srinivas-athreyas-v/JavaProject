package com.hospital.model;

public class Doctor {
    public int id;
    public String name;
    public String specialization;
    public String email;
    public String phone;
    public String availability; // e.g. Mon-Fri 09:00-17:00
    public boolean available;

    public Doctor() {}
    public Doctor(int id, String name, String specialization, String email, String phone, String availability, boolean available) {
        this.id = id;
        this.name = name;
        this.specialization = specialization;
        this.email = email;
        this.phone = phone;
        this.availability = availability;
        this.available = available;
    }
}
