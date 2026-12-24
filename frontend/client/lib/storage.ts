import { useEffect, useState } from "react";

const PREFIX = "krikbuzz:";
const CHANGE = "krikbuzz-change";

export function load<T>(key: string, fallback: T): T {
  try {
    const raw = localStorage.getItem(PREFIX + key);
    return raw ? (JSON.parse(raw) as T) : fallback;
  } catch {
    return fallback;
  }
}

export function save(key: string, value: unknown) {
  localStorage.setItem(PREFIX + key, JSON.stringify(value));
  window.dispatchEvent(new Event(CHANGE));
}

/** Re-renders when stored data changes in this tab or another one. */
export function useStorageVersion() {
  const [version, setVersion] = useState(0);
  useEffect(() => {
    const bump = () => setVersion((v) => v + 1);
    window.addEventListener(CHANGE, bump);
    window.addEventListener("storage", bump);
    return () => {
      window.removeEventListener(CHANGE, bump);
      window.removeEventListener("storage", bump);
    };
  }, []);
  return version;
}
