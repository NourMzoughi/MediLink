import { Router } from 'express';
import { ConsultationController } from '../controllers/consultation.controller';

import { Appointment, Consultation } from '../models';
import { timingSafeEqual } from 'node:crypto';

const router = Router();

// Only expose the identifier needed for MS5 reference validation.
router.get('/:id/reference', async (req, res, next) => {
  try {
    const patient = req.get('X-Billing-Patient-Id');
    if (patient !== undefined) {
      const expected = Buffer.from(process.env.MEDILINK_DIRECTORY_KEY || '');
      const supplied = Buffer.from(req.get('X-Directory-Key') || '');
      if (!expected.length || supplied.length !== expected.length || !timingSafeEqual(expected, supplied)) {
        res.status(403).json({ error: 'Forbidden' }); return;
      }
      const record = await Consultation.findByPk(req.params.id, { attributes: ['id','appointmentId'] });
      const appointment = record && await Appointment.findByPk(record.appointmentId, { attributes: ['patientId'] });
      if (!record || !appointment || String(appointment.patientId) !== patient) {
        res.status(404).json({ error: 'Consultation not found' }); return;
      }
      res.json({ id: record.id }); return;
    }
    const row = await Consultation.findByPk(req.params.id, { attributes: ['id'] });
    if (!row) { res.status(404).json({ error: 'Consultation not found' }); return; }
    res.json({ id: row.id });
  } catch (error) { next(error); }
});

// POST /api/consultations - Doctor records a consultation
router.post('/', ConsultationController.create);

// PUT /api/consultations/:id - Doctor edits an existing consultation
router.put('/:id', ConsultationController.update);

// GET /api/consultations - List all consultations
router.get('/', ConsultationController.getAll);

// GET /api/consultations/appointment/:appointmentId - Get consultation for specific appointment
router.get('/appointment/:appointmentId', ConsultationController.getByAppointmentId);

export default router;
