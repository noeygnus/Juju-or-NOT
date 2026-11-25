import { createRoot } from "react-dom/client";
import { App } from "./app/App";
import "./app/styles.css";

const preventZoomWithKeyboard = (event: KeyboardEvent) => {
    if ((event.ctrlKey || event.metaKey) && ["+", "-", "=", "0"].includes(event.key)) {
        event.preventDefault();
    }
};

window.addEventListener("keydown", preventZoomWithKeyboard);

const root = document.getElementById("app");

if (!root) {
    throw new Error("App root was not found.");
}

createRoot(root).render(<App />);
