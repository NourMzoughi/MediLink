export type UserRole = 'PATIENT' | 'DOCTOR' | 'VOLUNTEER' | 'ADMIN';
export type UserStatus = 'ACTIVE' | 'INACTIVE' | 'SUSPENDED';

export interface UserProfile {
  id: number;
  keycloakId: string;
  firstName: string;
  lastName: string;
  email: string;
  phone?: string | null;
  city?: string | null;
  role: UserRole;
  status: UserStatus;
}

export interface UserProfileRequest {
  keycloakId: string;
  firstName: string;
  lastName: string;
  email: string;
  phone?: string;
  city?: string;
  role: UserRole;
  status: UserStatus;
}

export interface PatientProfile {
  id: number;
  userId: number;
  dateOfBirth: string;
  gender: string;
  emergencyContact?: string | null;
}

export interface PatientProfileRequest {
  userId: number;
  dateOfBirth: string;
  gender: string;
  emergencyContact?: string;
}

export interface DoctorProfile {
  id: number;
  userId: number;
  specialty: string;
  licenseNumber: string;
  workplace: string;
  consultationFee: number;
}

export interface DoctorProfileRequest {
  userId: number;
  specialty: string;
  licenseNumber: string;
  workplace: string;
  consultationFee: number;
}

export interface VolunteerProfile {
  id: number;
  userId: number;
  skills: string;
  availability: string;
  experienceLevel: string;
}

export interface VolunteerProfileRequest {
  userId: number;
  skills: string;
  availability: string;
  experienceLevel: string;
}
