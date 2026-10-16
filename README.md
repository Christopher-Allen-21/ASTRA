# Penn State University - SWENG 894 - ASTRA Capstone Project

The Penn State Masters of Software Engineering (MSE) program includes a culminating Capstone project. The goal of this Capstone project nicknamed ASTRA (Autonomous Spacecraft Telemetry & Runtime Architecture) will be to create a mission control simulator to direct satellites based on real-time telemetry data.

## Key Features ##
- Provide a user interface that shows one or more satellites/spacecraft in Earth’s orbit 
- Provide a user interface that shows one or more ground stations on Earth 
- Provide a mission control dashboard that displays real-time telemetry, diagnostics, and alerts from the satellites/spacecraft 
- Simulate one or more orbiting satellites
- Simulate changing conditions with battery depletion, temperature changes, altitude changes, etc. 
- Simulate ground station acquisition of signal (AOS) when the spacecraft rises above the horizon and communication begins 
- Simulate ground station loss of signal (LOS) when the spacecraft drops below the horizon and the connection ends 
- Allow the ground station mission control to send commands to the spacecraft during the contact window. Commands could include deploying the payload, starting a burn to change altitude and trajectory, diverting power away from non-critical systems, etc.
- Create various scenarios that can simulate events like solar flare, battery failure, etc. 

## Architecture ##
<img width="1536" height="1024" alt="First Draft Architecture" src="https://github.com/user-attachments/assets/656988c6-4505-414c-b3e0-deec2d51ca69" />

## Run Locally ##
- From root:
```bash
set -a
source Backend/.env.example.local
set +a
docker compose up -d db
```

- From /Backend
```bash
set -a
source .env.example.local
set +a
export DB_URL=jdbc:postgresql://localhost:4003/appdb
./mvnw spring-boot:run
```

- From /Frontend
```bash
npm run dev
```