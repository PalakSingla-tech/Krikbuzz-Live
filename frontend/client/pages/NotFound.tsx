import { Link } from "react-router-dom";

export default function NotFound() {
  return (
    <div className="mx-auto max-w-md px-4 py-24 text-center">
      <p className="font-display text-7xl font-extrabold text-primary">404</p>
      <h1 className="mt-3 text-2xl font-bold">That one went out of the ground</h1>
      <p className="mt-2 text-muted-foreground">The page you're looking for doesn't exist.</p>
      <Link to="/" className="mt-6 inline-block rounded-full bg-primary px-5 py-3 font-bold text-primary-foreground">
        Back to the match
      </Link>
    </div>
  );
}
