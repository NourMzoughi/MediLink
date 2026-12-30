import axios from 'axios';
import dotenv from 'dotenv';

dotenv.config();

const USER_SERVICE_URL = process.env.USER_SERVICE_URL || 'http://localhost:5000/api/users';

export interface UserSummary {
  id: number;
  fullName: string;
  email: string;
  role: 'PATIENT' | 'DOCTOR' | 'ADMIN';
  speciality?: string;
  phone?: string;
}

/**
 * Synchronous REST communication:
 * Queries the User microservice to fetch doctor and patient profiles.
 * Includes a fallback/mock so testing is seamless when User microservice isn't running yet.
 */
export class ExternalUserService {
  /**
   * Synchronous call to get Patient details
   */
  public static async getPatient(patientId: number): Promise<UserSummary> {
    try {
      const response = await axios.get<UserSummary>(`${USER_SERVICE_URL}/${patientId}`, {
        timeout: 2500, maxRedirects: 0,
        headers: { 'X-Directory-Key': process.env.MEDILINK_DIRECTORY_KEY }
      });
      return response.data;
    } catch (err: any) {
      if (process.env.MEDILINK_DIRECTORY_KEY) throw err;
      // Fallback mock for testing in standalone mode
      return {
        id: patientId,
        fullName: `Patient #${patientId}`,
        email: `patient${patientId}@example.com`,
        role: 'PATIENT',
        phone: '+216 20 123 456'
      };
    }
  }

  /**
   * Synchronous call to get Doctor details
   */
  public static async getDoctor(doctorId: number): Promise<UserSummary> {
    try {
      const response = await axios.get<UserSummary>(`${USER_SERVICE_URL}/${doctorId}`, {
        timeout: 2500, maxRedirects: 0,
        headers: { 'X-Directory-Key': process.env.MEDILINK_DIRECTORY_KEY }
      });
      return response.data;
    } catch (err: any) {
      if (process.env.MEDILINK_DIRECTORY_KEY) throw err;
      // Fallback mock for testing in standalone mode
      const specialties = ['Cardiologist', 'General Practitioner', 'Dermatologist', 'Pediatrician'];
      return {
        id: doctorId,
        fullName: `Dr. Specialist #${doctorId}`,
        email: `doctor${doctorId}@hospital.com`,
        role: 'DOCTOR',
        speciality: specialties[doctorId % specialties.length],
        phone: '+216 71 987 654'
      };
    }
  }
}
