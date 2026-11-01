import React, { useState } from "react";
import { useAuth } from "../context/AuthContext";
import { API_URL } from "../config/Api";

export const Authenticate: React.FC = () => {
  const { setAuthData } = useAuth();
  const [isRegistering, setIsRegistering] = useState(false);
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [statusMsg, setStatusMsg] = useState<string | null>(null);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setStatusMsg(null);

    const endpoint = isRegistering ? "/api/auth/register" : "/api/auth/login";

    try {
      const response = await fetch(`${API_URL}${endpoint}`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ username, password }),
      });

      const data = await response.json();

      if (!response.ok) {
        setError(data.message || "Authentication failed");
        return;
      }

      if (isRegistering) {
        setIsRegistering(false);
        setStatusMsg("Account created! Please sign in.");
        setPassword("");
      } else {
        setAuthData(data.token);
        window.history.replaceState(null, "", "/mode-selection");
      }
    } catch {
      setError("Unable to reach the ASTRA server.");
    }
  };

  return (
    <div className="auth-container">
      <h2>{isRegistering ? "Create ASTRA Account" : "Sign In to ASTRA"}</h2>
      {error && <div className="error-banner">{error}</div>}
      {statusMsg && <div className="success-banner">{statusMsg}</div>}

      <form onSubmit={handleSubmit}>
        <input
          type="text"
          placeholder="Username"
          value={username}
          onChange={(e) => setUsername(e.target.value)}
          required
        />
        <input
          type="password"
          placeholder="Password"
          value={password}
          onChange={(e) => setPassword(e.target.value)}
          required
        />
        <button type="submit">{isRegistering ? "Register" : "Sign In"}</button>
      </form>

      <button
        type="button"
        onClick={() => {
          setIsRegistering(!isRegistering);
          setError(null);
        }}
      >
        {isRegistering ? "Already have an account? Sign In" : "Need an account? Register"}
      </button>
    </div>
  );
};