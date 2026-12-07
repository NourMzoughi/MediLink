import { sequelize } from '../config/database';
import { Appointment, AppointmentForm, Consultation, AppointmentStatus } from '../models';
import { publishEvent } from '../config/rabbitmq';
import { ExternalUserService } from './external-user.service';

export interface CreateAppointmentDTO {
  patientId: number;
  doctorId: number;
  appointmentDate: string;
  startTime: string;
  endTime: string;
  reason: string;
  formData: {
    symptoms: string;
    allergies?: string;
    currentMedications?: string;
    medicalHistory?: string;
    reasonForVisit: string;
  };
}

export interface UpdateAppointmentDTO {
  doctorId?: number;
  appointmentDate?: string;
  startTime?: string;
  endTime?: string;
  reason?: string;
  formData?: {
    symptoms?: string;
    allergies?: string;
    currentMedications?: string;
    medicalHistory?: string;
    reasonForVisit?: string;
  };
}

export class AppointmentService {
  /**
   * Creates an Appointment and its associated AppointmentForm inside a single database transaction.
   * Then publishes an asynchronous event to RabbitMQ.
   */
  public static async createAppointment(dto: CreateAppointmentDTO) {
    const transaction = await sequelize.transaction();

    try {
      // 1. Create Appointment entity
      const appointment = await Appointment.create(
        {
          patientId: dto.patientId,
          doctorId: dto.doctorId,
          appointmentDate: dto.appointmentDate,
          startTime: dto.startTime,
          endTime: dto.endTime,
          reason: dto.reason,
          status: 'PENDING'
        },
        { transaction }
      );

      // 2. Create AppointmentForm entity (pre-consultation questionnaire)
      const form = await AppointmentForm.create(
        {
          appointmentId: appointment.id,
          symptoms: dto.formData.symptoms,
          allergies: dto.formData.allergies,
          currentMedications: dto.formData.currentMedications,
          medicalHistory: dto.formData.medicalHistory,
          reasonForVisit: dto.formData.reasonForVisit
        },
        { transaction }
      );

      await transaction.commit();

      // 3. Enrich with doctor and patient data synchronously
      const [doctor, patient] = await Promise.all([
        ExternalUserService.getDoctor(appointment.doctorId),
        ExternalUserService.getPatient(appointment.patientId)
      ]);

      const result = {
        ...appointment.toJSON(),
        form: form.toJSON(),
        doctor,
        patient
      };

      // 4. Publish Asynchronous Event to RabbitMQ (for Notification and other microservices)
      await publishEvent('appointment.created', {
        appointmentId: appointment.id,
        patientId: appointment.patientId,
        doctorId: appointment.doctorId,
        appointmentDate: appointment.appointmentDate,
        startTime: appointment.startTime,
        reason: appointment.reason,
        patientName: patient.fullName,
        doctorName: doctor.fullName
      });

      return result;
    } catch (error) {
      await transaction.rollback();
      throw error;
    }
  }

  /**
   * Retrieves appointments with optional filters (doctorId, patientId, status)
   */
  public static async getAppointments(filter?: {
    doctorId?: number;
    patientId?: number;
    status?: string;
  }) {
    const whereClause: any = {};
    if (filter?.doctorId) whereClause.doctorId = filter.doctorId;
    if (filter?.patientId) whereClause.patientId = filter.patientId;
    if (filter?.status) whereClause.status = filter.status;

    const appointments = await Appointment.findAll({
      where: whereClause,
      include: [
        { model: AppointmentForm, as: 'form' },
        { model: Consultation, as: 'consultation' }
      ],
      order: [['appointmentDate', 'DESC'], ['startTime', 'ASC']]
    });

    // Synchronously attach Doctor and Patient information for frontend presentation
    const enriched = await Promise.all(
      appointments.map(async (appt) => {
        const json = appt.toJSON();
        const [doctor, patient] = await Promise.all([
          ExternalUserService.getDoctor(appt.doctorId),
          ExternalUserService.getPatient(appt.patientId)
        ]);
        return {
          ...json,
          doctor,
          patient
        };
      })
    );

    return enriched;
  }

  /**
   * Retrieves a single appointment by ID
   */
  public static async getAppointmentById(id: number) {
    const appointment = await Appointment.findByPk(id, {
      include: [
        { model: AppointmentForm, as: 'form' },
        { model: Consultation, as: 'consultation' }
      ]
    });

    if (!appointment) return null;

    const [doctor, patient] = await Promise.all([
      ExternalUserService.getDoctor(appointment.doctorId),
      ExternalUserService.getPatient(appointment.patientId)
    ]);

    return {
      ...appointment.toJSON(),
      doctor,
      patient
    };
  }

  /**
   * Updates an appointment and its pre-consultation form inside a transaction.
   * Only PENDING or CONFIRMED appointments can be edited.
   */
  public static async updateAppointment(id: number, dto: UpdateAppointmentDTO) {
    const transaction = await sequelize.transaction();

    try {
      const appointment = await Appointment.findByPk(id, {
        include: [{ model: AppointmentForm, as: 'form' }],
        transaction
      });

      if (!appointment) {
        await transaction.rollback();
        return null;
      }

      if (appointment.status === 'COMPLETED' || appointment.status === 'CANCELLED') {
        throw new Error(`Cannot edit an appointment with status '${appointment.status}'.`);
      }

      if (dto.doctorId !== undefined) appointment.doctorId = dto.doctorId;
      if (dto.appointmentDate !== undefined) appointment.appointmentDate = dto.appointmentDate;
      if (dto.startTime !== undefined) appointment.startTime = dto.startTime;
      if (dto.endTime !== undefined) appointment.endTime = dto.endTime;
      if (dto.reason !== undefined) appointment.reason = dto.reason;
      await appointment.save({ transaction });

      let form = await AppointmentForm.findOne({
        where: { appointmentId: id },
        transaction
      });

      if (dto.formData) {
        if (form) {
          if (dto.formData.symptoms !== undefined) form.symptoms = dto.formData.symptoms;
          if (dto.formData.allergies !== undefined) form.allergies = dto.formData.allergies;
          if (dto.formData.currentMedications !== undefined)
            form.currentMedications = dto.formData.currentMedications;
          if (dto.formData.medicalHistory !== undefined) form.medicalHistory = dto.formData.medicalHistory;
          if (dto.formData.reasonForVisit !== undefined) form.reasonForVisit = dto.formData.reasonForVisit;
          await form.save({ transaction });
        } else if (dto.formData.symptoms && dto.formData.reasonForVisit) {
          form = await AppointmentForm.create(
            {
              appointmentId: id,
              symptoms: dto.formData.symptoms,
              allergies: dto.formData.allergies,
              currentMedications: dto.formData.currentMedications,
              medicalHistory: dto.formData.medicalHistory,
              reasonForVisit: dto.formData.reasonForVisit
            },
            { transaction }
          );
        }
      }

      await transaction.commit();

      const [doctor, patient] = await Promise.all([
        ExternalUserService.getDoctor(appointment.doctorId),
        ExternalUserService.getPatient(appointment.patientId)
      ]);

      await publishEvent('appointment.updated', {
        appointmentId: appointment.id,
        patientId: appointment.patientId,
        doctorId: appointment.doctorId,
        appointmentDate: appointment.appointmentDate,
        startTime: appointment.startTime,
        reason: appointment.reason
      });

      return {
        ...appointment.toJSON(),
        form: form ? form.toJSON() : null,
        doctor,
        patient
      };
    } catch (error) {
      await transaction.rollback();
      throw error;
    }
  }

  /**
   * Updates status of an appointment and emits status event
   */
  public static async updateStatus(id: number, status: AppointmentStatus) {
    const appointment = await Appointment.findByPk(id);
    if (!appointment) return null;

    appointment.status = status;
    await appointment.save();

    // Asynchronous notification event
    await publishEvent('appointment.status_updated', {
      appointmentId: appointment.id,
      patientId: appointment.patientId,
      doctorId: appointment.doctorId,
      newStatus: status
    });

    return appointment;
  }

  /**
   * Deletes an appointment
   */
  public static async deleteAppointment(id: number) {
    const appointment = await Appointment.findByPk(id);
    if (!appointment) return false;

    await appointment.destroy();

    await publishEvent('appointment.cancelled', {
      appointmentId: id,
      patientId: appointment.patientId,
      doctorId: appointment.doctorId
    });

    return true;
  }
}
