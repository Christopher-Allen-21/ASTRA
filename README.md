# Penn State University - SWENG 894 - ASTRA Capstone Project

The Penn State Masters of Software Engineering (MSE) program includes a culminating Capstone project. The goal of this Capstone project nicknamed ASTRA (Autonomous Spacecraft Telemetry & Runtime Architecture) is to create a mission control simulator to command and control satellites using real-time telemetry data.

## Repos and Kanban Board 
- **Project Management Tool**: [ASTRA Kanban](https://github.com/users/bpyle02/projects/1/views/1)
- **Original GitHub Repository**: [ASTRA Repo](https://github.com/bpyle02/ASTRA)

 
## Link to Deployed Application
- **Frontend**: https://astra.brandonpyle.com/ 
- **Backend**: https://astra-backend.brandonpyle.com/


## Key Features
- Provide a user interface that shows one or more satellites/spacecraft in Earth’s orbit 
- Provide a user interface that shows one or more ground stations on Earth 
- Provide a mission control dashboard that displays real-time telemetry, diagnostics, and alerts from the satellites/spacecraft 
- Simulate one or more orbiting satellites
- Simulate changing conditions with battery depletion, temperature changes, altitude changes, etc. 
- Simulate ground station acquisition of signal (AOS) when the spacecraft rises above the horizon and communication begins 
- Simulate ground station loss of signal (LOS) when the spacecraft drops below the horizon and the connection ends 
- Allow the ground station mission control to send commands to the spacecraft during the contact window. Commands could include deploying the payload, starting a burn to change altitude and trajectory, diverting power away from non-critical systems, etc.
- Create various scenarios that can simulate events like solar flare, battery failure, etc. 

## Architecture
<img width="1536" height="1024" alt="First Draft Architecture" src="https://github.com/user-attachments/assets/656988c6-4505-414c-b3e0-deec2d51ca69" />


## Screenshots
- Login/Register Screen
  - <img width="1705" height="871" alt="Screenshot 2026-12-08 at 9 47 37 AM" src="https://github.com/user-attachments/assets/b87809ac-aed0-4aba-b601-c94a0ede6519" />

- Mode Selection Screen
  - <img width="1707" height="875" alt="Screenshot 2026-12-08 at 9 47 48 AM" src="https://github.com/user-attachments/assets/8d37516a-73d0-41be-bb02-5ec5e3427314" />
  
- Free Play Screen
  - <img width="1706" height="874" alt="Screenshot 2026-12-08 at 9 49 29 AM" src="https://github.com/user-attachments/assets/9f42dfa9-deaa-45d1-bcee-5f20d57a3885" />

- Mission Selection Screen
  - <img width="1706" height="881" alt="Screenshot 2026-12-08 at 9 52 41 AM" src="https://github.com/user-attachments/assets/c29856c6-8bcf-4442-a9c5-def2d83098ee" />
  - <img width="1707" height="875" alt="Screenshot 2026-12-08 at 9 53 20 AM" src="https://github.com/user-attachments/assets/31609e99-95f4-43b2-a4e4-595932452805" />
  - <img width="1710" height="870" alt="Screenshot 2026-12-08 at 9 55 53 AM" src="https://github.com/user-attachments/assets/e2ca442e-0e0c-4a39-8a34-6294a674dc51" />

- Mission Success Screen
  - <img width="1709" height="880" alt="Screenshot 2026-12-08 at 9 56 01 AM" src="https://github.com/user-attachments/assets/a30cb715-6825-4900-8884-657fe939c6e3" />

- Mission Failure Screen
  - <img width="1707" height="874" alt="Screenshot 2026-12-08 at 9 53 56 AM" src="https://github.com/user-attachments/assets/0d962507-1e0c-405e-9309-9e613f7dcf3b" />

- Mission Debrief Screen
  - <img width="1702" height="881" alt="Screenshot 2026-12-08 at 9 56 44 AM" src="https://github.com/user-attachments/assets/40844186-80e2-4725-b199-1eb23ad67bca" />
  - <img width="1705" height="869" alt="Screenshot 2026-12-08 at 9 54 22 AM" src="https://github.com/user-attachments/assets/3293213d-9b4a-4294-a7e7-c655654582fd" />

- Leaderboard Screen
  - <img width="1705" height="877" alt="Screenshot 2026-12-08 at 9 54 50 AM" src="https://github.com/user-attachments/assets/00976342-0322-4cd6-86e2-f28aeb911db0" />

- Assets Management Menu
  - <img width="1703" height="874" alt="Screenshot 2026-12-08 at 9 48 05 AM" src="https://github.com/user-attachments/assets/d78f52d7-d15e-4aa6-86a7-57f05c826859" />

- Create/Delete Satellite Screen
  - <img width="1700" height="877" alt="Screenshot 2026-12-08 at 9 49 05 AM" src="https://github.com/user-attachments/assets/90c68ff6-9c3e-42da-9ced-3c6ff237e11c" />
  - <img width="1704" height="875" alt="Screenshot 2026-12-08 at 9 51 18 AM" src="https://github.com/user-attachments/assets/99b1966b-03e3-488e-8410-474a5ba5bde7" />

- Create/Delete Ground Station Screen
  - <img width="1701" height="876" alt="Screenshot 2026-12-08 at 9 48 36 AM" src="https://github.com/user-attachments/assets/8ba912fa-d39b-492b-95e2-76066ad18932" />
  - <img width="1706" height="876" alt="Screenshot 2026-12-08 at 9 51 31 AM" src="https://github.com/user-attachments/assets/71705cdf-ad28-4017-993c-9e2440062cbc" />

- Mobile View - Login/Register Screen
  - <img width="590" height="1278" alt="IMG_1596" src="https://github.com/user-attachments/assets/a05ce342-e26d-464c-9265-adc2f44d7480" />

- Mobile View - Free Play
  - <img width="590" height="1278" alt="IMG_1598" src="https://github.com/user-attachments/assets/b772342b-917b-429a-8454-05e74e0dff2b" />
  - <img width="590" height="1278" alt="IMG_1601" src="https://github.com/user-attachments/assets/606dbe6b-7c1a-47a4-afb4-087026b1a018" />

- Mobile View - Mission Scenario
  - <img width="590" height="1278" alt="IMG_1600" src="https://github.com/user-attachments/assets/7653d6f9-76ed-4ebe-b574-1283f6f11580" />
  - <img width="590" height="1278" alt="IMG_1599" src="https://github.com/user-attachments/assets/03074ce5-379e-446c-8c78-f75bbd8b112c" />

    
## Run Locally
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
