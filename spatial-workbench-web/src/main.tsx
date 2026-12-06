import { createRoot } from "react-dom/client";
import "./index.css";
import { App } from "./App";
import { applyTokenCssVars } from "./theme";

applyTokenCssVars();
createRoot(document.getElementById("root") as HTMLElement).render(
  <App />,
);
