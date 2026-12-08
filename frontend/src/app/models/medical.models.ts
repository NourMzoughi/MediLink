export type AppointmentStatus = 'PENDING' | 'CONFIRMED' | 'CANCELLED' | 'COMPLETED';

export type DayOfWeek =
  | 'MONDAY'
  | 'TUESDAY'
  | 'WEDNESDAY'
  | 'THURSDAY'
  | 'FRIDAY'
  | 'SATURDAY'
  | 'SUNDAY';

export type DemoRole = 'ADMIN' | 'DOCTOR' | 'PATIENT';

export interface UserSummary {
  id: number;
  fullName: string;
  email: string;
  role: 'PATIENT' | 'DOCTOR' | 'ADMIN';
  speciality?: string;
  phone?: string;
}

export interface AppointmentForm {
  id?: number;
  appointmentId?: number;
  symptoms: string;
  allergies?: string;
  currentMedications?: string;
  medicalHistory?: string;
  reasonForVisit: string;
  submittedAt?: string;
}

export interface Consultation {
  id?: number;
  appointmentId: number;
  diagnosis: string;
  notes: string;
  prescription?: string;
  consultationDate?: string;
  createdAt?: string;
  updatedAt?: string;
}

export interface Appointment {
  id: number;
  patientId: number;
  doctorId: number;
  appointmentDate: string;
  startTime: string;
  endTime: string;
  reason: string;
  status: AppointmentStatus;
  createdAt?: string;
  updatedAt?: string;
  form?: AppointmentForm;
  consultation?: Consultation;
  doctor?: UserSummary;
  patient?: UserSummary;
}

export interface DoctorAvailability {
  id?: number;
  doctorId: number;
  dayOfWeek: DayOfWeek;
  startTime: string;
  endTime: string;
  isAvailable: boolean;
}

export interface CreateAppointmentPayload {
  patientId: number;
  doctorId: number;
  appointmentDate: string;
  startTime: string;
  endTime: string;
  reason: string;
  formData: {
    symptoms: string;
    allergies?: string;
    currentMedications?: string;
    medicalHistory?: string;
    reasonForVisit: string;
  };
}
