declare module "cesium-graticule" {
  import type { Color, Viewer } from "cesium";

  export interface GraticuleOptions {
    color?: Color;
    meridiansColor?: Color;
    debounce?: number;
    gridCount?: number;
    meridians?: boolean;
    labelOptions?: {
      font?: string;
      fillColor?: Color;
      outlineColor?: Color;
      outlineWidth?: number;
    };
  }

  export default class Graticule {
    constructor(viewer: Viewer, options?: GraticuleOptions);
    readonly isDestroyed: boolean;
    visible: boolean;
    destory(): void;
  }
}