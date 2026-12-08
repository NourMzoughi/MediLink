import { Appointment, AppointmentStatus } from './appointment.model';
import { AppointmentForm } from './appointment-form.model';
import { Consultation } from './consultation.model';
import { DoctorAvailability, DayOfWeek } from './doctor-availability.model';

// Associations:
// 1. Appointment <-> AppointmentForm (1-to-1)
Appointment.hasOne(AppointmentForm, {
  foreignKey: 'appointmentId',
  as: 'form',
  onDelete: 'CASCADE'
});
AppointmentForm.belongsTo(Appointment, {
  foreignKey: 'appointmentId',
  as: 'appointment'
});

// 2. Appointment <-> Consultation (1-to-1)
Appointment.hasOne(Consultation, {
  foreignKey: 'appointmentId',
  as: 'consultation',
  onDelete: 'CASCADE'
});
Consultation.belongsTo(Appointment, {
  foreignKey: 'appointmentId',
  as: 'appointment'
});

export {
  Appointment,
  AppointmentStatus,
  AppointmentForm,
  Consultation,
  DoctorAvailability,
  DayOfWeek
};
