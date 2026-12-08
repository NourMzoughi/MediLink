import { Request, Response } from 'express';
import { ConsultationService } from '../services/consultation.service';

export class ConsultationController {
  public static async create(req: Request, res: Response): Promise<void> {
    try {
      const { appointmentId, diagnosis, notes, prescription } = req.body;

      if (!appointmentId || !diagnosis || !notes) {
        res.status(400).json({
          error: 'Missing required consultation fields (appointmentId, diagnosis, notes).'
        });
        return;
      }

      const consultation = await ConsultationService.createConsultation({
        appointmentId: Number(appointmentId),
        diagnosis,
        notes,
        prescription
      });

      res.status(201).json({
        message: 'Consultation recorded and appointment completed successfully.',
        data: consultation
      });
    } catch (error: any) {
      console.error('Error recording consultation:', error);
      res.status(500).json({ error: error.message || 'Internal server error.' });
    }
  }

  public static async update(req: Request, res: Response): Promise<void> {
    try {
      const id = Number(req.params.id);
      const { diagnosis, notes, prescription } = req.body;

      if (!diagnosis || !notes) {
        res.status(400).json({ error: 'Diagnosis and notes are required.' });
        return;
      }

      const updated = await ConsultationService.updateConsultation(id, {
        diagnosis,
        notes,
        prescription
      });

      if (!updated) {
        res.status(404).json({ error: `Consultation #${id} not found.` });
        return;
      }

      res.json({ message: 'Consultation updated successfully.', data: updated });
    } catch (error: any) {
      console.error('Error updating consultation:', error);
      res.status(500).json({ error: error.message || 'Internal server error.' });
    }
  }

  public static async getByAppointmentId(req: Request, res: Response): Promise<void> {
    try {
      const appointmentId = Number(req.params.appointmentId);
      const consultation = await ConsultationService.getByAppointmentId(appointmentId);

      if (!consultation) {
        res.status(404).json({
          error: `No consultation found for appointment #${appointmentId}.`
        });
        return;
      }

      res.json(consultation);
    } catch (error: any) {
      console.error('Error fetching consultation:', error);
      res.status(500).json({ error: error.message || 'Internal server error.' });
    }
  }

  public static async getAll(req: Request, res: Response): Promise<void> {
    try {
      const consultations = await ConsultationService.getAll();
      res.json(consultations);
    } catch (error: any) {
      console.error('Error fetching consultations:', error);
      res.status(500).json({ error: error.message || 'Internal server error.' });
    }
  }
}
