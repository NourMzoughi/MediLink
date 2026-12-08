import { Eureka } from 'eureka-js-client';
import dotenv from 'dotenv';

dotenv.config();

const PORT = parseInt(process.env.PORT || '8090', 10);
const EUREKA_HOST = process.env.EUREKA_SERVER_HOST || 'localhost';
const EUREKA_PORT = parseInt(process.env.EUREKA_SERVER_PORT || '8761', 10);
const EUREKA_PATH = process.env.EUREKA_SERVICE_PATH || '/eureka/apps/';

const quietLogger = {
  info: (msg: string) => console.log(`[Eureka] ${msg}`),
  warn: (msg: string) => console.warn(`[Eureka] ${msg}`),
  error: (msg: string) => console.warn(`[Eureka] ${String(msg).split('\n')[0]}`),
  debug: () => {}
};

export const eurekaClient = new Eureka({
  instance: {
    app: 'RDV-CONSULTATION-SERVICE',
    instanceId: `localhost:rdv-consultation-service:${PORT}`,
    hostName: 'localhost',
    ipAddr: '127.0.0.1',
    port: {
      '$': PORT,
      '@enabled': true
    },
    vipAddress: 'rdv-consultation-service',
    dataCenterInfo: {
      '@class': 'com.netflix.appinfo.InstanceInfo$DefaultDataCenterInfo',
      name: 'MyOwn'
    },
    homePageUrl: `http://localhost:${PORT}/`,
    statusPageUrl: `http://localhost:${PORT}/health`,
    healthCheckUrl: `http://localhost:${PORT}/health`
  },
  eureka: {
    host: EUREKA_HOST,
    port: EUREKA_PORT,
    servicePath: EUREKA_PATH,
    maxRetries: 2,
    requestRetryDelay: 1500
  },
  logger: quietLogger
});

export const registerWithEureka = () => {
  eurekaClient.start((error: any) => {
    if (error) {
      console.warn(`[Eureka] Warning: Eureka Server not reachable at ${EUREKA_HOST}:${EUREKA_PORT}. Running in standalone mode.`);
    } else {
      console.log(`[Eureka] Successfully registered 'RDV-CONSULTATION-SERVICE' with Eureka server (${EUREKA_HOST}:${EUREKA_PORT}).`);
    }
  });
};
