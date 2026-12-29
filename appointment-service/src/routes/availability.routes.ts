import { Router } from 'express';
import { AvailabilityController } from '../controllers/availability.controller';

const router = Router();

// POST /api/availabilities - Set doctor availability slot
router.post('/', AvailabilityController.setAvailability);

// GET /api/availabilities - List all availabilities
router.get('/', AvailabilityController.getAll);

// GET /api/availabilities/doctor/:doctorId - List slots for a specific doctor
router.get('/doctor/:doctorId', AvailabilityController.getByDoctor);

// DELETE /api/availabilities/:id - Delete slot
router.delete('/:id', AvailabilityController.delete);

export default router;
