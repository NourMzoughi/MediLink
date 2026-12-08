import { Router } from 'express';
import { AppointmentController } from '../controllers/appointment.controller';

const router = Router();

// POST /api/appointments - Book appointment + pre-consultation form
router.post('/', AppointmentController.create);

// GET /api/appointments - List appointments (optional filters ?doctorId=...&patientId=...&status=...)
router.get('/', AppointmentController.getAll);

// GET /api/appointments/:id - Get specific appointment with form and consultation
router.get('/:id', AppointmentController.getById);

// PUT /api/appointments/:id - Edit appointment and pre-consultation form
router.put('/:id', AppointmentController.update);

// PATCH /api/appointments/:id/status - Update status (PENDING, CONFIRMED, CANCELLED, COMPLETED)
router.patch('/:id/status', AppointmentController.updateStatus);

// DELETE /api/appointments/:id - Cancel/Delete appointment
router.delete('/:id', AppointmentController.delete);

export default router;
