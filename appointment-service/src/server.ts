import express, { Application, Request, Response } from 'express';
import cors from 'cors';
import dotenv from 'dotenv';
import swaggerUi from 'swagger-ui-express';
import { initDatabase } from './config/database';
import { initRabbitMQ } from './config/rabbitmq';
import { registerWithEureka, eurekaClient } from './config/eureka';
import { swaggerDocument } from './config/swagger';

// Route imports
import appointmentRoutes from './routes/appointment.routes';
import consultationRoutes from './routes/consultation.routes';
import availabilityRoutes from './routes/availability.routes';

dotenv.config();

const app: Application = express();
const PORT = process.env.PORT || 8090;

// Global Middleware
app.use(cors({ origin: '*' }));
app.use(express.json());

// Microservice Health Check Endpoint (Required by Eureka & API Gateway)
app.get('/health', (req: Request, res: Response) => {
  res.status(200).json({
    status: 'UP',
    service: 'RDV-CONSULTATION-SERVICE',
    timestamp: new Date().toISOString()
  });
});

// Swagger Interactive API Docs
app.use('/api-docs', swaggerUi.serve, swaggerUi.setup(swaggerDocument));
app.get('/api-docs.json', (req: Request, res: Response) => {
  res.json(swaggerDocument);
});

// API Routes
app.use('/api/appointments', appointmentRoutes);
app.use('/api/consultations', consultationRoutes);
app.use('/api/availabilities', availabilityRoutes);

// Root summary endpoint
app.get('/', (req: Request, res: Response) => {
  res.json({
    name: 'RDV & Consultation Microservice',
    status: 'Running',
    version: '1.0.0',
    documentation: {
      swagger: 'GET /api-docs',
      health: 'GET /health',
      appointments: 'GET/POST /api/appointments',
      consultations: 'GET/POST /api/consultations',
      availabilities: 'GET/POST /api/availabilities'
    }
  });
});

// Start Server and Distributed Services
const startServer = async () => {
  // 1. Initialize Database (MySQL + Sequelize)
  await initDatabase();

  // 2. Initialize RabbitMQ Asynchronous messaging
  await initRabbitMQ();

  // 3. Start Express HTTP Server
  const server = app.listen(PORT, () => {
    console.log(`=======================================================`);
    console.log(` 🏥 RDV & Consultation Microservice running on port ${PORT}`);
    console.log(` 🚀 URL:     http://localhost:${PORT}`);
    console.log(` 📚 Swagger: http://localhost:${PORT}/api-docs`);
    console.log(` 🩺 Health:  http://localhost:${PORT}/health`);
    console.log(`=======================================================`);

    // 4. Register with Eureka Service Discovery
    registerWithEureka();
  });

  // Graceful shutdown handling
  const shutdown = () => {
    console.log('\n[Server] Shutting down gracefully...');
    eurekaClient.stop((err: any) => {
      if (err) console.error('[Eureka] Error during deregistration:', err);
      else console.log('[Eureka] Successfully deregistered from Eureka.');
      server.close(() => {
        console.log('[Server] HTTP server closed.');
        process.exit(0);
      });
    });
  };

  process.on('SIGINT', shutdown);
  process.on('SIGTERM', shutdown);
};

startServer();
