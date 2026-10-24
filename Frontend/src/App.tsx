export default function App() {

  return (
    <main className="min-h-screen bg-slate-950 text-slate-200">
      <div className="absolute top-0 inset-x-0 h-14 z-10 bg-slate-900/80 backdrop-blur-md border-b border-slate-700 flex justify-between items-center px-6 shadow-lg">
        <div className="flex items-center gap-4 text-sm font-bold tracking-widest">
          <span className="text-blue-400">ASTRA MISSION CONTROL</span>
        </div>
      </div>

      <div className="mx-auto max-w-2xl pt-14">
        <h1>Welcome!</h1>
        <div className="flex items-center gap-4">
          <a href="/mission-control?scenario=freeplay" className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 cursor-pointer transition-colors rounded text-xs font-bold tracking-wider text-center">FREE PLAY</a>
          <a href="/mission-control?scenario=1" className="px-4 py-2 border bg-slate-800 border-slate-600 hover:bg-slate-700 cursor-pointer transition-colors rounded text-xs font-bold tracking-wider text-center">SCENARIO #1</a>
        </div>
      </div>
    </main>
  );
}
