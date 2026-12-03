// All calls go through the API Gateway (Spring Cloud Gateway on 8080).
// To call the service directly (without gateway), use 'http://localhost:8086'.
export const environment = {
  apiUrl: 'http://localhost:8080/api/medical-records'
};
