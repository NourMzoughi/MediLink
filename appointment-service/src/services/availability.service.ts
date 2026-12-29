import { DoctorAvailability, DayOfWeek } from '../models';

export interface SetAvailabilityDTO {
  doctorId: number;
  dayOfWeek: DayOfWeek;
  startTime: string;
  endTime: string;
  isAvailable?: boolean;
}

export class AvailabilityService {
  /**
   * Sets or updates availability slot for a doctor on a specific day
   */
  public static async setAvailability(dto: SetAvailabilityDTO) {
    // Check if slot already exists for doctor and day
    const [availability, created] = await DoctorAvailability.findOrCreate({
      where: {
        doctorId: dto.doctorId,
        dayOfWeek: dto.dayOfWeek
      },
      defaults: {
        doctorId: dto.doctorId,
        dayOfWeek: dto.dayOfWeek,
        startTime: dto.startTime,
        endTime: dto.endTime,
        isAvailable: dto.isAvailable !== undefined ? dto.isAvailable : true
      }
    });

    if (!created) {
      availability.startTime = dto.startTime;
      availability.endTime = dto.endTime;
      if (dto.isAvailable !== undefined) {
        availability.isAvailable = dto.isAvailable;
      }
      await availability.save();
    }

    return availability;
  }

  /**
   * Retrieves all availability slots for a doctor
   */
  public static async getByDoctorId(doctorId: number) {
    return DoctorAvailability.findAll({
      where: { doctorId },
      order: [['dayOfWeek', 'ASC'], ['startTime', 'ASC']]
    });
  }

  /**
   * Retrieves all availabilities
   */
  public static async getAll() {
    return DoctorAvailability.findAll({
      order: [['doctorId', 'ASC'], ['dayOfWeek', 'ASC']]
    });
  }

  /**
   * Deletes an availability slot
   */
  public static async deleteAvailability(id: number) {
    const slot = await DoctorAvailability.findByPk(id);
    if (!slot) return false;
    await slot.destroy();
    return true;
  }
}
