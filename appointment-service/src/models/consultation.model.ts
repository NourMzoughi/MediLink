import { DataTypes, Model, Optional } from 'sequelize';
import { sequelize } from '../config/database';

export interface ConsultationAttributes {
  id: number;
  appointmentId: number;
  diagnosis: string;
  notes: string;
  prescription?: string;
  consultationDate: Date;
  createdAt?: Date;
  updatedAt?: Date;
}

export interface ConsultationCreationAttributes
  extends Optional<ConsultationAttributes, 'id' | 'consultationDate' | 'createdAt' | 'updatedAt'> {}

export class Consultation
  extends Model<ConsultationAttributes, ConsultationCreationAttributes>
  implements ConsultationAttributes
{
  declare id: number;
  declare appointmentId: number;
  declare diagnosis: string;
  declare notes: string;
  declare prescription?: string;
  declare consultationDate: Date;

  declare readonly createdAt: Date;
  declare readonly updatedAt: Date;
}

Consultation.init(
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
    diagnosis: {
      type: DataTypes.TEXT,
      allowNull: false,
      comment: 'Doctor medical diagnosis'
    },
    notes: {
      type: DataTypes.TEXT,
      allowNull: false,
      comment: 'Consultation notes and observations'
    },
    prescription: {
      type: DataTypes.TEXT,
      allowNull: true,
      comment: 'Medicines and dosage prescribed'
    },
    consultationDate: {
      type: DataTypes.DATE,
      defaultValue: DataTypes.NOW,
      allowNull: false
    }
  },
  {
    tableName: 'consultations',
    sequelize,
    timestamps: true
  }
);
