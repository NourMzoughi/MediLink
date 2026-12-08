import { Request, Response } from 'express';
import { AppointmentService } from '../services/appointment.service';
import { AppointmentStatus } from '../models';

export class AppointmentController {
  public static async create(req: Request, res: Response): Promise<void> {
    try {
      const {
        patientId,
        doctorId,
        appointmentDate,
        startTime,
        endTime,
        reason,
        formData
      } = req.body;

      // Validation
      if (!patientId || !doctorId || !appointmentDate || !startTime || !endTime || !reason) {
        res.status(400).json({ error: 'Missing required appointment fields.' });
        return;
      }

      if (!formData || !formData.symptoms || !formData.reasonForVisit) {
        res.status(400).json({
          error: 'Missing required pre-consultation medical form data (symptoms, reasonForVisit).'
        });
        return;
      }

      const created = await AppointmentService.createAppointment({
        patientId: Number(patientId),
        doctorId: Number(doctorId),
        appointmentDate,
        startTime,
        endTime,
        reason,
        formData
      });

      res.status(201).json({
        message: 'Appointment and pre-consultation form submitted successfully.',
        data: created
      });
    } catch (error: any) {
      console.error('Error creating appointment:', error);
      res.status(500).json({ error: error.message || 'Internal server error.' });
    }
  }

  public static async getAll(req: Request, res: Response): Promise<void> {
    try {
      const { doctorId, patientId, status } = req.query;
      const appointments = await AppointmentService.getAppointments({
        doctorId: doctorId ? Number(doctorId) : undefined,
        patientId: patientId ? Number(patientId) : undefined,
        status: status ? (status as string) : undefined
      });
      res.json(appointments);
    } catch (error: any) {
      console.error('Error fetching appointments:', error);
      res.status(500).json({ error: error.message || 'Internal server error.' });
    }
  }

  public static async getById(req: Request, res: Response): Promise<void> {
    try {
      const id = Number(req.params.id);
      const appointment = await AppointmentService.getAppointmentById(id);
      if (!appointment) {
        res.status(404).json({ error: `Appointment #${id} not found.` });
        return;
      }
      res.json(appointment);
    } catch (error: any) {
      console.error('Error fetching appointment:', error);
      res.status(500).json({ error: error.message || 'Internal server error.' });
    }
  }

  public static async update(req: Request, res: Response): Promise<void> {
    try {
      const id = Number(req.params.id);
      const { doctorId, appointmentDate, startTime, endTime, reason, formData } = req.body;

      const updated = await AppointmentService.updateAppointment(id, {
        doctorId: doctorId !== undefined ? Number(doctorId) : undefined,
        appointmentDate,
        startTime,
        endTime,
        reason,
        formData
      });

      if (!updated) {
        res.status(404).json({ error: `Appointment #${id} not found.` });
        return;
      }

      res.json({ message: 'Appointment updated successfully.', data: updated });
    } catch (error: any) {
      console.error('Error updating appointment:', error);
      res.status(400).json({ error: error.message || 'Unable to update appointment.' });
    }
  }

  public static async updateStatus(req: Request, res: Response): Promise<void> {
    try {
      const id = Number(req.params.id);
      const { status } = req.body;

      const validStatuses: AppointmentStatus[] = ['PENDING', 'CONFIRMED', 'CANCELLED', 'COMPLETED'];
      if (!validStatuses.includes(status)) {
        res.status(400).json({ error: `Invalid status. Must be one of: ${validStatuses.join(', ')}` });
        return;
      }

      const updated = await AppointmentService.updateStatus(id, status);
      if (!updated) {
        res.status(404).json({ error: `Appointment #${id} not found.` });
        return;
      }

      res.json({ message: 'Appointment status updated successfully.', data: updated });
    } catch (error: any) {
      console.error('Error updating status:', error);
      res.status(500).json({ error: error.message || 'Internal server error.' });
    }
  }

  public static async delete(req: Request, res: Response): Promise<void> {
    try {
      const id = Number(req.params.id);
      const deleted = await AppointmentService.deleteAppointment(id);
      if (!deleted) {
        res.status(404).json({ error: `Appointment #${id} not found.` });
        return;
      }
      res.json({ message: `Appointment #${id} deleted successfully.` });
    } catch (error: any) {
      console.error('Error deleting appointment:', error);
      res.status(500).json({ error: error.message || 'Internal server error.' });
    }
  }
}
