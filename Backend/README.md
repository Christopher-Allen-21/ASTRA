# SpringBoot Backend

## To Run
- Load .env values
  - Mac:
    ```bash
    set -a
    source .env.example.local
    set +a
    ```
  - Windows:
    ```powershell
    Get-Content .env | Where-Object { $_ -match '^([^#=]+)=(.*)$' } | ForEach-Object { [System.Environment]::SetEnvironmentVariable($matches[1].Trim(), $matches[2].Trim(), 'Process') }
    ```

- Compile new changes
```bash
./mvnw clean compile  
```

- Navigate to ./ASTRA/Backend

    - Mac: 
        ```bash 
        ./mvnw clean spring-boot:run
        ```
    - Windows: 
        ```powershell 
        ./mvnw.cmd clean spring-boot:run
        ```


## To Connect to AWS Aurora PostgreSQL DB
- Our username (-U) is "postgres" in this case
```bash
psql -h astra-database-1.cluster-cte9ybe73j5t.us-east-1.rds.amazonaws.com -p 5432 -U postgres -d postgres
```

- When prompted for password use one found in application.properties (spring.datasource.password)
- Once logged in can run SQL commands normally

- To see all databases in the Aurora cluster:
```bash
\l
```

- To exit out of postgres:
```bash
\q
```

## Automated tests

From `Backend`, run the service and REST regression tests without PostgreSQL or loading `.env`:
- Linux/Mac:
  ```bash
  bash mvnw test
  ```
- Windows:
  ```bash
  ./mvnw.cmd test
  ```

## Live orbital telemetry over WebSocket

Connect to `ws://localhost:8080/ws/telemetry` (use `wss://` behind HTTPS).
Every connected client receives a frame after each one-second simulation tick.

## Simulation speed

Use the frontend's **Simulation Speed** buttons (1×, 2×, 10×), or send:

```http
PUT /api/simulation/speed
Content-Type: application/json

{"speedMultiplier": 10}
```

## Orbital force model and spacecraft actions

Satellites are propagated with Orekit's numerical Dormand-Prince integrator using central Earth gravity, the Harris-Priester atmospheric drag model, and solar radiation pressure. The spacecraft uses a fixed isotropic effective-area approximation; deployed panels add 10 m² to the 4 m² bus area for drag and radiation pressure. Drag and radiation coefficients are 2.2 and 1.3, respectively.

New satellites assign 10% of their configured mass to the payload (50 kg for the 500 kg scenario satellite). Releasing it reduces the spacecraft mass and gives the detached payload a modeled 0.1 m/s separation speed along the current velocity direction. The spacecraft receives the opposite, momentum-conserving recoil; the payload itself is not separately propagated or displayed.

Force-driven osculating orbital elements and the current simulation timestamp are persisted each tick and used to rebuild the force model after a restart or pause. Panel deployment/retraction changes the effective area from the next propagation step. These are baseline spacecraft assumptions; the UI's velocity and trajectory changes are physically scaled and may be gradual.
