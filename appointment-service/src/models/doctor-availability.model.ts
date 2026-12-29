import { DataTypes, Model, Optional } from 'sequelize';
import { sequelize } from '../config/database';

export type DayOfWeek =
  | 'MONDAY'
  | 'TUESDAY'
  | 'WEDNESDAY'
  | 'THURSDAY'
  | 'FRIDAY'
  | 'SATURDAY'
  | 'SUNDAY';

export interface DoctorAvailabilityAttributes {
  id: number;
  doctorId: number;
  dayOfWeek: DayOfWeek;
  startTime: string; // HH:mm:ss
  endTime: string;   // HH:mm:ss
  isAvailable: boolean;
  createdAt?: Date;
  updatedAt?: Date;
}

export interface DoctorAvailabilityCreationAttributes
  extends Optional<DoctorAvailabilityAttributes, 'id' | 'isAvailable' | 'createdAt' | 'updatedAt'> {}

export class DoctorAvailability
  extends Model<DoctorAvailabilityAttributes, DoctorAvailabilityCreationAttributes>
  implements DoctorAvailabilityAttributes
{
  declare id: number;
  declare doctorId: number;
  declare dayOfWeek: DayOfWeek;
  declare startTime: string;
  declare endTime: string;
  declare isAvailable: boolean;

  declare readonly createdAt: Date;
  declare readonly updatedAt: Date;
}

DoctorAvailability.init(
  {
    id: {
      type: DataTypes.INTEGER.UNSIGNED,
      autoIncrement: true,
      primaryKey: true
    },
    doctorId: {
      type: DataTypes.INTEGER.UNSIGNED,
      allowNull: false,
      comment: 'Referenced from User microservice'
    },
    dayOfWeek: {
      type: DataTypes.ENUM(
        'MONDAY',
        'TUESDAY',
        'WEDNESDAY',
        'THURSDAY',
        'FRIDAY',
        'SATURDAY',
        'SUNDAY'
      ),
      allowNull: false
    },
    startTime: {
      type: DataTypes.TIME,
      allowNull: false
    },
    endTime: {
      type: DataTypes.TIME,
      allowNull: false
    },
    isAvailable: {
      type: DataTypes.BOOLEAN,
      defaultValue: true,
      allowNull: false
    }
  },
  {
    tableName: 'doctor_availabilities',
    sequelize,
    timestamps: true
  }
);
