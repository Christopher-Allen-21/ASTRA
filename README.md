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

The root `.env` is used by Docker Compose. If it does not already exist, create it from the local template and set `DB_PASSWORD` and `JWT_SECRET`. Keep the existing `.env` if you have already configured one; add missing settings there instead of replacing it. It contains local credentials and should not be committed. The `.env.example.local` and `.env.example.prod` files are setup templates; editing them does not change a running application's configuration.

To run the backend and frontend outside Docker, use the service-specific local templates:

```bash
# Terminal 1: from Repository Root (to start only the local database)
test -f .env || cp .env.example.local .env
docker compose up -d db

# Terminal 2: from /Backend
test -f .env || cp .env.example.local .env
set -a
. ./.env
set +a
./mvnw clean spring-boot:run

# Terminal 3: from /Frontend
test -f .env || cp .env.example.local .env
npm run dev
```

When code is pushed to `main`, the GitHub Actions deploy job explicitly builds the frontend with the production API and WebSocket URLs. The production database password and JWT secret are provided through the `DB_PASSWORD` and `JWT_SECRET` GitHub Actions secrets.
