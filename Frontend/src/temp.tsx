import { useState, useEffect } from 'react';

export default function ContactCountdown({ satelliteId, groundStationId }) {
    const [status, setStatus] = useState(null);
    const [timeLeft, setTimeLeft] = useState('');
    const [isFetching, setIsFetching] = useState(false);

    // 1. Fetch the data from your Spring Boot API
    const fetchStatus = async () => {
        setIsFetching(true);
        try {
            const res = await fetch(`http://localhost:8080/api/contacts/status?satelliteId=${satelliteId}&groundStationId=${groundStationId}`);
            if (res.ok) {
                const data = await res.json();
                setStatus(data);
            }
        } catch (error) {
            console.error("Failed to fetch contact status", error);
        }
        setIsFetching(false);
    };

    // 2. Re-fetch whenever the selected satellite or ground station changes
    useEffect(() => {
        if (satelliteId && groundStationId) {
            fetchStatus();
        }
    }, [satelliteId, groundStationId]);

    // 3. The Countdown Timer Loop
    useEffect(() => {
        if (!status) return;

        // Determine which time we are counting down to
        const targetTimeStr = status.currentlyVisible ? status.nextLos : status.nextAos;
        
        if (!targetTimeStr) {
            setTimeLeft("No upcoming passes scheduled");
            return;
        }

        const targetTime = new Date(targetTimeStr).getTime();

        const calculateTimeLeft = () => {
            const now = new Date().getTime();
            const difference = targetTime - now;

            if (difference <= 0) {
                // Time's up! The pass just started or ended. 
                // Fetch the new status from the backend.
                fetchStatus(); 
                return "00:00:00";
            }

            // Math to format HH:MM:SS
            const hours = Math.floor(difference / (1000 * 60 * 60)).toString().padStart(2, '0');
            const minutes = Math.floor((difference % (1000 * 60 * 60)) / (1000 * 60)).toString().padStart(2, '0');
            const seconds = Math.floor((difference % (1000 * 60)) / 1000).toString().padStart(2, '0');

            return `${hours}:${minutes}:${seconds}`;
        };

        // Run the calculation immediately, then every 1 second
        setTimeLeft(calculateTimeLeft());
        const timer = setInterval(() => {
            setTimeLeft(calculateTimeLeft());
        }, 1000);

        // Cleanup interval when component unmounts or status changes
        return () => clearInterval(timer);
    }, [status]);

    // 4. Render the UI
    if (!satelliteId || !groundStationId) {
        return <div className="text-gray-500">Select a satellite and ground station</div>;
    }

    if (isFetching && !status) {
        return <div className="text-gray-500">Calculating orbital mechanics...</div>;
    }

    return (
        <div className={`p-4 rounded-lg border ${status?.currentlyVisible ? 'bg-green-50 border-green-200' : 'bg-slate-50 border-slate-200'}`}>
            <h3 className="text-sm font-semibold uppercase tracking-wider text-gray-500 mb-1">
                {status?.currentlyVisible ? '🟢 IN RANGE' : '🔴 OUT OF RANGE'}
            </h3>
            
            <div className="flex flex-col">
                <span className="text-xs text-gray-500 mb-1">
                    {status?.currentlyVisible ? 'Time remaining to send commands:' : 'Time until next contact window:'}
                </span>
                <span className={`text-3xl font-mono ${status?.currentlyVisible ? 'text-green-700' : 'text-slate-700'}`}>
                    {timeLeft}
                </span>
            </div>
            
            {status?.currentlyVisible && (
                <p className="text-xs text-green-600 mt-2 font-medium">
                    Link established. Ready for payload deployment.
                </p>
            )}
        </div>
    );
}