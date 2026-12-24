import { FormEvent, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { useAuthActions } from "@/lib/auth";
import { cn } from "@/lib/utils";

export default function Login() {
  const navigate = useNavigate();
  const { login, signup } = useAuthActions();
  const [mode, setMode] = useState<"login" | "signup">("login");
  const [form, setForm] = useState({ name: "", email: "", password: "" });
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setError("");
    try {
      if (mode === "login") {
        await login(form.email, form.password);
      } else {
        await signup(form.name, form.email, form.password);
      }
      navigate("/");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Authentication failed.");
      setBusy(false);
    }
  };

  const field = (
    key: keyof typeof form,
    label: string,
    props: React.InputHTMLAttributes<HTMLInputElement>,
  ) => (
    <label className="block text-sm font-semibold">
      {label}
      <input
        required
        value={form[key]}
        onChange={(e) => setForm({ ...form, [key]: e.target.value })}
        className="mt-1.5 w-full rounded-xl border border-input bg-background px-4 py-3 text-base font-normal"
        {...props}
      />
    </label>
  );

  return (
    <div className="mx-auto max-w-md px-4 py-8 sm:py-14">
      <h1 className="text-4xl font-extrabold tracking-tight">
        {mode === "login" ? "Back in the stands." : "Grab your seat."}
      </h1>
      <p className="mt-2 text-muted-foreground">
        Call the next over, climb the leaderboard and chat with fans live.
      </p>

      <div className="mt-6 rounded-3xl border bg-card p-5 shadow-sm">
        <div className="grid grid-cols-2 gap-1 rounded-full bg-muted p-1">
          {(["login", "signup"] as const).map((m) => (
            <button
              key={m}
              type="button"
              aria-pressed={mode === m}
              onClick={() => {
                setMode(m);
                setError("");
              }}
              className={cn(
                "rounded-full py-2 text-sm font-semibold",
                mode === m ? "bg-card shadow-sm" : "text-muted-foreground",
              )}
            >
              {m === "login" ? "Log in" : "Sign up"}
            </button>
          ))}
        </div>
        <form onSubmit={submit} className="mt-5 space-y-4">
          {mode === "signup" &&
            field("name", "Display name", {
              autoComplete: "nickname",
              minLength: 2,
              maxLength: 100,
            })}
          {field("email", "Email", { type: "email", autoComplete: "email" })}
          {field("password", "Password", {
            type: "password",
            autoComplete: mode === "login" ? "current-password" : "new-password",
            minLength: mode === "signup" ? 6 : undefined,
          })}
          {error && (
            <p role="alert" className="text-sm font-medium text-destructive">
              {error}
            </p>
          )}
          <button
            disabled={busy}
            className="w-full rounded-full bg-primary py-3 font-bold text-primary-foreground hover:brightness-110 disabled:opacity-60"
          >
            {busy ? "One moment…" : mode === "login" ? "Log in" : "Create account"}
          </button>
        </form>
      </div>

      <div className="mt-5 text-center text-sm">
        <p className="text-muted-foreground">
          New accounts join as <b>FAN</b>. Admin controls require your server-seeded admin account.
        </p>
        <Link to="/" className="mt-4 inline-block font-semibold text-primary underline">
          Just watch the match
        </Link>
      </div>
    </div>
  );
}
