import { sequelize } from '../config/database';
import { Consultation, Appointment, AppointmentForm } from '../models';
import { publishEvent } from '../config/rabbitmq';
import { ExternalUserService } from './external-user.service';

export interface CreateConsultationDTO {
  appointmentId: number;
  diagnosis: string;
  notes: string;
  prescription?: string;
}

export interface UpdateConsultationDTO {
  diagnosis?: string;
  notes?: string;
  prescription?: string;
}

export class ConsultationService {
  /**
   * Records a consultation for an appointment, sets appointment to COMPLETED,
   * and publishes RabbitMQ event
   */
  public static async createConsultation(dto: CreateConsultationDTO) {
    const transaction = await sequelize.transaction();

    try {
      const appointment = await Appointment.findByPk(dto.appointmentId, {
        include: [{ model: AppointmentForm, as: 'form' }],
        transaction
      });

      if (!appointment) {
        throw new Error(`Appointment with ID ${dto.appointmentId} does not exist.`);
      }

      // Check if consultation already exists
      const existing = await Consultation.findOne({
        where: { appointmentId: dto.appointmentId },
        transaction
      });
      if (existing) {
        throw new Error(`Consultation already recorded for Appointment ID ${dto.appointmentId}.`);
      }

      // 1. Create Consultation
      const consultation = await Consultation.create(
        {
          appointmentId: dto.appointmentId,
          diagnosis: dto.diagnosis,
          notes: dto.notes,
          prescription: dto.prescription,
          consultationDate: new Date()
        },
        { transaction }
      );

      // 2. Mark Appointment as COMPLETED
      appointment.status = 'COMPLETED';
      await appointment.save({ transaction });

      await transaction.commit();

      // Fetch user info for enrichment & event
      const [doctor, patient] = await Promise.all([
        ExternalUserService.getDoctor(appointment.doctorId),
        ExternalUserService.getPatient(appointment.patientId)
      ]);

      // 3. Publish Asynchronous Event to RabbitMQ (Billing, Pharmacy, Notification services)
      await publishEvent('consultation.completed', {
        consultationId: consultation.id,
        appointmentId: appointment.id,
        patientId: appointment.patientId,
        doctorId: appointment.doctorId,
        patientName: patient.fullName,
        doctorName: doctor.fullName,
        diagnosis: consultation.diagnosis,
        prescription: consultation.prescription,
        consultationDate: consultation.consultationDate
      });

      return {
        ...consultation.toJSON(),
        appointment: appointment.toJSON(),
        doctor,
        patient
      };
    } catch (error) {
      await transaction.rollback();
      throw error;
    }
  }

  /**
   * Updates an existing consultation (diagnosis, notes, prescription)
   */
  public static async updateConsultation(id: number, dto: UpdateConsultationDTO) {
    const consultation = await Consultation.findByPk(id, {
      include: [{ model: Appointment, as: 'appointment' }]
    });

    if (!consultation) return null;

    if (dto.diagnosis !== undefined) consultation.diagnosis = dto.diagnosis;
    if (dto.notes !== undefined) consultation.notes = dto.notes;
    if (dto.prescription !== undefined) consultation.prescription = dto.prescription;
    await consultation.save();

    await publishEvent('consultation.updated', {
      consultationId: consultation.id,
      appointmentId: consultation.appointmentId,
      diagnosis: consultation.diagnosis,
      prescription: consultation.prescription
    });

    return consultation;
  }

  /**
   * Retrieves consultation by appointment ID
   */
  public static async getByAppointmentId(appointmentId: number) {
    return Consultation.findOne({
      where: { appointmentId },
      include: [
        {
          model: Appointment,
          as: 'appointment',
          include: [{ model: AppointmentForm, as: 'form' }]
        }
      ]
    });
  }

  /**
   * Retrieves all consultations
   */
  public static async getAll() {
    return Consultation.findAll({
      include: [
        {
          model: Appointment,
          as: 'appointment',
          include: [{ model: AppointmentForm, as: 'form' }]
        }
      ],
      order: [['consultationDate', 'DESC']]
    });
  }
}
