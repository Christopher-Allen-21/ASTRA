import React, { useState } from "react";
import { useAuth } from "../context/AuthContext";
import { API_URL } from "../config/api";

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
        window.history.replaceState(null, "", "/");
      }
    } catch {
      setError("Unable to reach the ASTRA server.");
    }
  };

  return (
    <main className="flex min-h-screen items-start justify-center bg-slate-950 px-5 pb-12 pt-16 text-slate-100 sm:pt-24 md:pt-32 sm:px-8">
      <div className="w-full max-w-md text-center">
        <h1 className="m-0! text-3xl! font-extrabold! tracking-[0.12em]! text-blue-300! drop-shadow-[0_0_24px_rgba(96,165,250,0.2)] sm:text-4xl!">ASTRA MISSION CONTROL</h1>

        <div className="mt-10 rounded border border-slate-700 bg-slate-900 p-6 text-left shadow-lg sm:p-8">
          <h2 className="mb-6! text-center text-sm! font-bold! tracking-widest! text-slate-300! uppercase">{isRegistering ? "Create ASTRA Account" : "Sign In to ASTRA"}</h2>
          {error && <div className="mb-4 rounded border border-red-500/40 bg-red-500/10 px-3 py-2 text-sm text-red-400">{error}</div>}
          {statusMsg && <div className="mb-4 rounded border border-green-500/40 bg-green-500/10 px-3 py-2 text-sm text-green-400">{statusMsg}</div>}

          <form onSubmit={handleSubmit} className="flex flex-col gap-3">
            <input
              type="text"
              placeholder="Username"
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              required
              className="w-full rounded border border-slate-600 bg-slate-800 px-3 py-2 text-slate-100 placeholder:text-slate-500 focus:border-blue-400 focus:outline-none focus:ring-1 focus:ring-blue-400"
            />
            <input
              type="password"
              placeholder="Password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              required
              className="w-full rounded border border-slate-600 bg-slate-800 px-3 py-2 text-slate-100 placeholder:text-slate-500 focus:border-blue-400 focus:outline-none focus:ring-1 focus:ring-blue-400"
            />
            <button type="submit" className="mt-2 w-full cursor-pointer rounded bg-blue-500 px-4 py-2 text-sm font-bold tracking-widest text-white transition-colors hover:bg-blue-600 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-300">{isRegistering ? "Register" : "Sign In"}</button>
          </form>

          <div className="mt-4 cursor-default text-center text-sm text-slate-400">
            {isRegistering ? "Already have an account? " : "Need an account? "}
            <button
              type="button"
              onClick={() => {
                setIsRegistering(!isRegistering);
                setError(null);
              }}
              className="cursor-pointer transition-colors hover:text-blue-300"
            >
              {isRegistering ? "Sign In" : "Register"}
            </button>
          </div>
        </div>
      </div>
    </main>
  );
};