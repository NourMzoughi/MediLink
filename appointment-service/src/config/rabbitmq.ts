import amqp from 'amqplib';
import dotenv from 'dotenv';

dotenv.config();

const RABBITMQ_URL = process.env.RABBITMQ_URL || 'amqp://guest:guest@localhost:5672';
const EXCHANGE_NAME = process.env.RABBITMQ_EXCHANGE || 'medical_events_exchange';

let connection: any = null;
let channel: any = null;

/**
 * Initializes RabbitMQ connection and exchange
 */
export const initRabbitMQ = async (): Promise<boolean> => {
  try {
    connection = await amqp.connect(RABBITMQ_URL);
    channel = await connection.createChannel();

    // Assert a topic exchange for flexible event routing
    await channel.assertExchange(EXCHANGE_NAME, 'topic', { durable: true });

    // Assert durable queues & bind routing patterns so events persist until consumed by other microservices
    await channel.assertQueue('notifications_queue', { durable: true });
    await channel.bindQueue('notifications_queue', EXCHANGE_NAME, 'appointment.*');
    await channel.bindQueue('notifications_queue', EXCHANGE_NAME, 'consultation.*');

    await channel.assertQueue('billing_pharmacy_queue', { durable: true });
    await channel.bindQueue('billing_pharmacy_queue', EXCHANGE_NAME, 'consultation.completed');

    console.log(`[RabbitMQ] Connected successfully. Exchange '${EXCHANGE_NAME}' and durable queues ready.`);

    connection.on('error', (err: any) => {
      console.error('[RabbitMQ] Connection error:', err.message);
      channel = null;
      connection = null;
    });

    connection.on('close', () => {
      console.warn('[RabbitMQ] Connection closed.');
      channel = null;
      connection = null;
    });

    return true;
  } catch (error: any) {
    console.warn(`[RabbitMQ] Warning: Unable to connect to RabbitMQ on configured broker (${error.code || error.name})`);
    console.warn('[RabbitMQ] The microservice will run, but asynchronous event publishing will be queued or logged.');
    channel = null;
    connection = null;
    return false;
  }
};

/**
 * Publishes an asynchronous event to the RabbitMQ exchange
 * Example routingKeys: 'appointment.created', 'appointment.cancelled', 'consultation.completed'
 */
export const publishEvent = async (routingKey: string, message: any): Promise<boolean> => {
  try {
    const payload = {
      event: routingKey,
      timestamp: new Date().toISOString(),
      service: 'rdv-consultation-service',
      data: message
    };

    if (!channel) {
      console.log(`[RabbitMQ - Mock Publish (Broker Offline)] [${routingKey}]:`, JSON.stringify(payload));
      return false;
    }

    const buffer = Buffer.from(JSON.stringify(payload));
    channel.publish(EXCHANGE_NAME, routingKey, buffer, { persistent: true });
    console.log(`[RabbitMQ - Event Published] RoutingKey: '${routingKey}'`);
    return true;
  } catch (error: any) {
    console.error(`[RabbitMQ] Failed to publish event '${routingKey}':`, error.message);
    return false;
  }
};

/**
 * Helper to subscribe/consume events (used by other microservices or for internal listeners)
 */
export const subscribeToQueue = async (
  queueName: string,
  routingPattern: string,
  onMessage: (msg: any) => void
) => {
  if (!channel) {
    console.warn('[RabbitMQ] Channel not ready to subscribe.');
    return;
  }

  const q = await channel.assertQueue(queueName, { durable: true });
  await channel.bindQueue(q.queue, EXCHANGE_NAME, routingPattern);

  channel.consume(q.queue, (msg: any) => {
    if (msg) {
      try {
        const content = JSON.parse(msg.content.toString());
        onMessage(content);
        channel?.ack(msg);
      } catch (e) {
        console.error('[RabbitMQ] Error processing message:', e);
        channel?.nack(msg, false, false);
      }
    }
  });
};
