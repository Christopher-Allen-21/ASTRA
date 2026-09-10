import { Viewer } from "resium";
import "cesium/Build/Cesium/Widgets/widgets.css";

function App() {
  return (
    <div className="flex h-screen w-screen overflow-hidden m-0">
      {/* Left Sidebar */}
      <div className="w-[300px] bg-gray-100 p-5 z-10 shadow-md">
        <h2 className="text-xl font-semibold mb-2">My Dashboard</h2>
        <p className="text-gray-600">Sidebar controls go here.</p>
      </div>

      {/* Cesium Viewer Container */}
      <div className="flex-1 relative">
        <Viewer full />
      </div>
    </div>
  );
}

export default App;