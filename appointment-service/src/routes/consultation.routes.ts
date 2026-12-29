import { Router } from 'express';
import { ConsultationController } from '../controllers/consultation.controller';

const router = Router();

// POST /api/consultations - Doctor records a consultation
router.post('/', ConsultationController.create);

// PUT /api/consultations/:id - Doctor edits an existing consultation
router.put('/:id', ConsultationController.update);

// GET /api/consultations - List all consultations
router.get('/', ConsultationController.getAll);

// GET /api/consultations/appointment/:appointmentId - Get consultation for specific appointment
router.get('/appointment/:appointmentId', ConsultationController.getByAppointmentId);

export default router;
