package com.hospital.store;

import com.hospital.model.*;
import java.io.IOException;
import java.util.List;

public interface HospitalStore {
    List<Doctor> getDoctors() throws IOException;
    List<Patient> getPatients() throws IOException;
    List<Appointment> getAppointments() throws IOException;

    Doctor addDoctor(String name, String specialization, String email, String phone, String availability, boolean available) throws IOException;
    Doctor updateDoctor(int id, String name, String specialization, String email, String phone, String availability, Boolean available) throws IOException;
    boolean deleteDoctor(int id) throws IOException;

    Patient addPatient(String name, int age, String gender, String phone, String email) throws IOException;
    Patient updatePatient(int id, String name, Integer age, String gender, String phone, String email) throws IOException;
    boolean deletePatient(int id) throws IOException;

    Appointment addAppointment(int doctorId, int patientId, String date, String time, String reason) throws IOException;
    Appointment updateAppointmentStatus(int id, String status) throws IOException;
    boolean deleteAppointment(int id) throws IOException;
}
