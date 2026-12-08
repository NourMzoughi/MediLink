import { DataTypes, Model, Optional } from 'sequelize';
import { sequelize } from '../config/database';

export type AppointmentStatus = 'PENDING' | 'CONFIRMED' | 'CANCELLED' | 'COMPLETED';

export interface AppointmentAttributes {
  id: number;
  patientId: number;
  doctorId: number;
  appointmentDate: string; // YYYY-MM-DD
  startTime: string;      // HH:mm:ss
  endTime: string;        // HH:mm:ss
  reason: string;
  status: AppointmentStatus;
  createdAt?: Date;
  updatedAt?: Date;
}

export interface AppointmentCreationAttributes
  extends Optional<AppointmentAttributes, 'id' | 'status' | 'createdAt' | 'updatedAt'> {}

export class Appointment
  extends Model<AppointmentAttributes, AppointmentCreationAttributes>
  implements AppointmentAttributes
{
  declare id: number;
  declare patientId: number;
  declare doctorId: number;
  declare appointmentDate: string;
  declare startTime: string;
  declare endTime: string;
  declare reason: string;
  declare status: AppointmentStatus;

  declare readonly createdAt: Date;
  declare readonly updatedAt: Date;
}

Appointment.init(
  {
    id: {
      type: DataTypes.INTEGER.UNSIGNED,
      autoIncrement: true,
      primaryKey: true
    },
    patientId: {
      type: DataTypes.INTEGER.UNSIGNED,
      allowNull: false,
      comment: 'Referenced from User microservice'
    },
    doctorId: {
      type: DataTypes.INTEGER.UNSIGNED,
      allowNull: false,
      comment: 'Referenced from User microservice'
    },
    appointmentDate: {
      type: DataTypes.DATEONLY,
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
    reason: {
      type: DataTypes.STRING(255),
      allowNull: false
    },
    status: {
      type: DataTypes.ENUM('PENDING', 'CONFIRMED', 'CANCELLED', 'COMPLETED'),
      defaultValue: 'PENDING',
      allowNull: false
    }
  },
  {
    tableName: 'appointments',
    sequelize,
    timestamps: true
  }
);
