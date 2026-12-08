import { DataTypes, Model, Optional } from 'sequelize';
import { sequelize } from '../config/database';

export interface AppointmentFormAttributes {
  id: number;
  appointmentId: number;
  symptoms: string;
  allergies?: string;
  currentMedications?: string;
  medicalHistory?: string;
  reasonForVisit: string;
  submittedAt?: Date;
}

export interface AppointmentFormCreationAttributes
  extends Optional<AppointmentFormAttributes, 'id' | 'submittedAt'> {}

export class AppointmentForm
  extends Model<AppointmentFormAttributes, AppointmentFormCreationAttributes>
  implements AppointmentFormAttributes
{
  declare id: number;
  declare appointmentId: number;
  declare symptoms: string;
  declare allergies?: string;
  declare currentMedications?: string;
  declare medicalHistory?: string;
  declare reasonForVisit: string;
  declare readonly submittedAt: Date;
}

AppointmentForm.init(
  {
    id: {
      type: DataTypes.INTEGER.UNSIGNED,
      autoIncrement: true,
      primaryKey: true
    },
    appointmentId: {
      type: DataTypes.INTEGER.UNSIGNED,
      allowNull: false,
      unique: true,
      references: {
        model: 'appointments',
        key: 'id'
      },
      onDelete: 'CASCADE',
      onUpdate: 'CASCADE'
    },
    symptoms: {
      type: DataTypes.TEXT,
      allowNull: false,
      comment: 'Reported symptoms by the patient'
    },
    allergies: {
      type: DataTypes.TEXT,
      allowNull: true,
      comment: 'Known allergies'
    },
    currentMedications: {
      type: DataTypes.TEXT,
      allowNull: true,
      comment: 'Currently taken medications'
    },
    medicalHistory: {
      type: DataTypes.TEXT,
      allowNull: true,
      comment: 'Relevant past medical conditions / surgeries'
    },
    reasonForVisit: {
      type: DataTypes.TEXT,
      allowNull: false,
      comment: 'Detailed reason for the appointment'
    },
    submittedAt: {
      type: DataTypes.DATE,
      defaultValue: DataTypes.NOW,
      allowNull: false
    }
  },
  {
    tableName: 'appointment_forms',
    sequelize,
    timestamps: false
  }
);
