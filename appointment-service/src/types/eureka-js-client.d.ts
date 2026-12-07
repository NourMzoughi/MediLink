declare module 'eureka-js-client' {
  export class Eureka {
    constructor(options: any);
    start(callback?: (error: any, restClients?: any) => void): void;
    stop(callback?: (error: any, restClients?: any) => void): void;
    getInstancesByAppId(appId: string): any[];
  }
}
