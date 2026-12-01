@echo off
echo Demarrage de l'infrastructure MediLink (Eureka, Config Server, Blood Donation, API Gateway)...

start "Eureka Server (8761)" cmd /k "cd /d %~dp0eureka-server && java -jar target\eureka-server-0.0.1-SNAPSHOT.jar"
timeout /t 8 /nobreak >nul

start "Config Server (8888)" cmd /k "cd /d %~dp0config-server && java -jar target\config-server-0.0.1-SNAPSHOT.jar"
timeout /t 6 /nobreak >nul

start "Blood Donation Service (8085)" cmd /k "cd /d %~dp0blood-donation-service && set EUREKA_ENABLED=true && java -jar target\blood-donation-service-0.0.1-SNAPSHOT.jar"
timeout /t 8 /nobreak >nul

start "API Gateway (8080)" cmd /k "cd /d %~dp0api-gateway && java -jar target\api-gateway-0.0.1-SNAPSHOT.jar"

echo Tous les services ont ete lances dans des fenetres separees.
echo - Eureka Dashboard : http://localhost:8761
echo - Config Server    : http://localhost:8888/blood-donation-service/default
echo - Swagger Direct   : http://localhost:8085/swagger-ui.html
echo - API Gateway      : http://localhost:8080/api/campagnes
pause
