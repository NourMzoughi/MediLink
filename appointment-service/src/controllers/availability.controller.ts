import { Request, Response } from 'express';
import { AvailabilityService } from '../services/availability.service';
import { DayOfWeek } from '../models';

export class AvailabilityController {
  public static async setAvailability(req: Request, res: Response): Promise<void> {
    try {
      const { doctorId, dayOfWeek, startTime, endTime, isAvailable } = req.body;

      if (!doctorId || !dayOfWeek || !startTime || !endTime) {
        res.status(400).json({
          error: 'Missing required availability fields (doctorId, dayOfWeek, startTime, endTime).'
        });
        return;
      }

      const validDays: DayOfWeek[] = [
        'MONDAY',
        'TUESDAY',
        'WEDNESDAY',
        'THURSDAY',
        'FRIDAY',
        'SATURDAY',
        'SUNDAY'
      ];

      if (!validDays.includes(dayOfWeek)) {
        res.status(400).json({
          error: `Invalid dayOfWeek. Must be one of: ${validDays.join(', ')}`
        });
        return;
      }

      const slot = await AvailabilityService.setAvailability({
        doctorId: Number(doctorId),
        dayOfWeek,
        startTime,
        endTime,
        isAvailable
      });

      res.status(200).json({
        message: 'Doctor availability configured successfully.',
        data: slot
      });
    } catch (error: any) {
      console.error('Error setting availability:', error);
      res.status(500).json({ error: error.message || 'Internal server error.' });
    }
  }

  public static async getByDoctor(req: Request, res: Response): Promise<void> {
    try {
      const doctorId = Number(req.params.doctorId);
      const slots = await AvailabilityService.getByDoctorId(doctorId);
      res.json(slots);
    } catch (error: any) {
      console.error('Error fetching availability:', error);
      res.status(500).json({ error: error.message || 'Internal server error.' });
    }
  }

  public static async getAll(req: Request, res: Response): Promise<void> {
    try {
      const slots = await AvailabilityService.getAll();
      res.json(slots);
    } catch (error: any) {
      console.error('Error fetching availabilities:', error);
      res.status(500).json({ error: error.message || 'Internal server error.' });
    }
  }

  public static async delete(req: Request, res: Response): Promise<void> {
    try {
      const id = Number(req.params.id);
      const deleted = await AvailabilityService.deleteAvailability(id);
      if (!deleted) {
        res.status(404).json({ error: `Availability slot #${id} not found.` });
        return;
      }
      res.json({ message: `Availability slot #${id} deleted.` });
    } catch (error: any) {
      console.error('Error deleting availability:', error);
      res.status(500).json({ error: error.message || 'Internal server error.' });
    }
  }
}
