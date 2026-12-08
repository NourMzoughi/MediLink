import { Sequelize } from 'sequelize';
import dotenv from 'dotenv';
import mysql from 'mysql2/promise';

dotenv.config();

const DB_HOST = process.env.DB_HOST || 'localhost';
const DB_PORT = parseInt(process.env.DB_PORT || '3306', 10);
const DB_USER = process.env.DB_USER || 'root';
const DB_PASSWORD = process.env.DB_PASSWORD ?? 'root';
const DB_NAME = process.env.DB_NAME || 'rdv_consultation_db';

export const sequelize = new Sequelize(DB_NAME, DB_USER, DB_PASSWORD, {
  host: DB_HOST,
  port: DB_PORT,
  dialect: 'mysql',
  dialectOptions: {
    allowPublicKeyRetrieval: true
  },
  logging: process.env.NODE_ENV === 'development' ? console.log : false,
  pool: {
    max: 10,
    min: 0,
    acquire: 30000,
    idle: 10000
  }
});

/**
 * Ensures the MySQL database exists and connects with Sequelize
 */
export const initDatabase = async (): Promise<boolean> => {
  try {
    // 1. Create database if it doesn't exist
    // allowPublicKeyRetrieval: true is required for MySQL 8+ caching_sha2_password authentication
    const connection = await mysql.createConnection({
      host: DB_HOST,
      port: DB_PORT,
      user: DB_USER,
      password: DB_PASSWORD,
      allowPublicKeyRetrieval: true
    } as any);

    await connection.query(`CREATE DATABASE IF NOT EXISTS \`${DB_NAME}\`;`);
    await connection.end();

    // 2. Authenticate Sequelize
    await sequelize.authenticate();
    console.log(`[Database] MySQL connection established successfully to database '${DB_NAME}'.`);

    // 3. Sync models (alter table if needed)
    await sequelize.sync({ alter: true });
    console.log('[Database] All models synchronized with MySQL.');
    return true;
  } catch (error: any) {
    console.error('[Database] Failed to connect to MySQL database:', error.message || error);
    if (error.code === 'ER_ACCESS_DENIED_ERROR') {
      console.error(`[Database] Access denied! Please check the DB_USER and DB_PASSWORD in your Backend/.env file.`);
    }
    return false;
  }
};
